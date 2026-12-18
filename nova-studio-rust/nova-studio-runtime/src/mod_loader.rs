//! Mod loader for NOVA Studio

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use parking_lot::RwLock;
use serde::{Deserialize, Serialize};
use tracing::{debug, error, info};
use anyhow::Result;
use nova_studio_core::NovaMod;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ModLoaderConfig {
    pub mods_directory: PathBuf,
    pub auto_load: bool,
    pub validate_on_load: bool,
    pub hot_reload: bool,
    pub dependency_resolution: bool,
}

impl Default for ModLoaderConfig {
    fn default() -> Self {
        Self {
            mods_directory: PathBuf::from("mods"),
            auto_load: true,
            validate_on_load: true,
            hot_reload: true,
            dependency_resolution: true,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LoadedMod {
    pub manifest: NovaMod,
    pub path: PathBuf,
    pub state: ModState,
    pub load_time: std::time::SystemTime,
    pub dependencies: Vec<String>,
    pub dependents: Vec<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ModState {
    Unloaded,
    Loading,
    Loaded,
    Enabled,
    Disabled,
    Error,
    Unloading,
}

pub struct ModLoader {
    config: ModLoaderConfig,
    loaded_mods: Arc<RwLock<HashMap<String, LoadedMod>>>,
    load_order: Arc<RwLock<Vec<String>>>,
}

impl ModLoader {
    pub fn new(config: ModLoaderConfig) -> Self {
        Self {
            config,
            loaded_mods: Arc::new(RwLock::new(HashMap::new())),
            load_order: Arc::new(RwLock::new(Vec::new())),
        }
    }

    pub async fn load_mod(&self, mod_path: &Path) -> Result<LoadedMod> {
        info!("Loading mod from: {}", mod_path.display());

        // Read mod manifest
        let manifest = self.read_manifest(mod_path).await?;
        let mod_id = manifest.id.clone();

        // Check if already loaded
        {
            let mods = self.loaded_mods.read();
            if let Some(existing) = mods.get(&mod_id) {
                if existing.state == ModState::Loaded || existing.state == ModState::Enabled {
                    return Ok(existing.clone());
                }
            }
        }

        // Update state to loading
        let mut loaded_mod = LoadedMod {
            manifest: manifest.clone(),
            path: mod_path.to_path_buf(),
            state: ModState::Loading,
            load_time: std::time::SystemTime::now(),
            dependencies: manifest.dependencies.clone(),
            dependents: Vec::new(),
        };

        {
            let mut mods = self.loaded_mods.write();
            mods.insert(mod_id.clone(), loaded_mod.clone());
        }

        // Validate if enabled
        if self.config.validate_on_load {
            self.validate_mod(&loaded_mod).await?;
        }

        // Resolve dependencies
        if self.config.dependency_resolution {
            self.resolve_dependencies(&mut loaded_mod).await?;
        }

        // Load mod classes/resources
        self.load_mod_resources(&loaded_mod).await?;

        // Update state to loaded
        loaded_mod.state = ModState::Loaded;
        {
            let mut mods = self.loaded_mods.write();
            mods.insert(mod_id.clone(), loaded_mod.clone());

            // Update load order
            let mut order = self.load_order.write();
            if !order.contains(&mod_id) {
                order.push(mod_id.clone());
            }
        }

        info!("Successfully loaded mod: {}", mod_id);
        Ok(loaded_mod)
    }

    pub async fn unload_mod(&self, mod_id: &str) -> Result<()> {
        info!("Unloading mod: {}", mod_id);

        let mut mods = self.loaded_mods.write();
        if let Some(mut loaded_mod) = mods.remove(mod_id) {
            loaded_mod.state = ModState::Unloading;

            // Unload resources
            self.unload_mod_resources(&loaded_mod).await?;

            loaded_mod.state = ModState::Unloaded;
            mods.insert(mod_id.to_string(), loaded_mod);

            // Update load order
            let mut order = self.load_order.write();
            order.retain(|id| id != mod_id);

            info!("Successfully unloaded mod: {}", mod_id);
        }

        Ok(())
    }

    pub async fn enable_mod(&self, mod_id: &str) -> Result<()> {
        let mut mods = self.loaded_mods.write();
        if let Some(loaded_mod) = mods.get_mut(mod_id) {
            loaded_mod.state = ModState::Enabled;
            info!("Enabled mod: {}", mod_id);
        }
        Ok(())
    }

    pub async fn disable_mod(&self, mod_id: &str) -> Result<()> {
        let mut mods = self.loaded_mods.write();
        if let Some(loaded_mod) = mods.get_mut(mod_id) {
            loaded_mod.state = ModState::Disabled;
            info!("Disabled mod: {}", mod_id);
        }
        Ok(())
    }

    pub async fn reload_mod(&self, mod_id: &str) -> Result<LoadedMod> {
        info!("Reloading mod: {}", mod_id);

        let path = {
            let mods = self.loaded_mods.read();
            mods.get(mod_id).map(|m| m.path.clone())
        };

        if let Some(path) = path {
            self.unload_mod(mod_id).await?;
            self.load_mod(&path).await
        } else {
            Err(anyhow::anyhow!("Mod not found: {}", mod_id))
        }
    }

    pub fn get_loaded_mod(&self, mod_id: &str) -> Option<LoadedMod> {
        self.loaded_mods.read().get(mod_id).cloned()
    }

    pub fn get_all_loaded_mods(&self) -> Vec<LoadedMod> {
        self.loaded_mods.read().values().cloned().collect()
    }

    pub fn get_enabled_mods(&self) -> Vec<LoadedMod> {
        self.loaded_mods.read()
            .values()
            .filter(|m| m.state == ModState::Enabled)
            .cloned()
            .collect()
    }

    pub fn get_load_order(&self) -> Vec<String> {
        self.load_order.read().clone()
    }

    pub async fn discover_mods(&self) -> Result<Vec<PathBuf>> {
        let mut mods = Vec::new();

        if self.config.mods_directory.exists() {
            for entry in std::fs::read_dir(&self.config.mods_directory)? {
                let entry = entry?;
                let path = entry.path();

                if path.is_dir() {
                    // Check for mod manifest
                    let manifest_path = path.join("mod.nova");
                    if manifest_path.exists() {
                        mods.push(path);
                    }
                } else if path.extension().map(|e| e == "jar").unwrap_or(false) {
                    // JAR mod
                    mods.push(path);
                }
            }
        }

        Ok(mods)
    }

    pub async fn load_all_mods(&self) -> Result<Vec<LoadedMod>> {
        let mod_paths = self.discover_mods().await?;
        let mut loaded = Vec::new();

        for path in mod_paths {
            match self.load_mod(&path).await {
                Ok(mod_info) => loaded.push(mod_info),
                Err(e) => {
                    error!("Failed to load mod from {}: {}", path.display(), e);
                    // Continue loading other mods
                }
            }
        }

        Ok(loaded)
    }

    async fn read_manifest(&self, mod_path: &Path) -> Result<NovaMod> {
        let manifest_path = if mod_path.is_dir() {
            mod_path.join("mod.nova")
        } else {
            // For JAR files, would need to read from archive
            mod_path.with_extension("nova")
        };

        if !manifest_path.exists() {
            return Err(anyhow::anyhow!("Mod manifest not found: {}", manifest_path.display()));
        }

        let content = tokio::fs::read_to_string(&manifest_path).await?;
        let manifest: NovaMod = serde_json::from_str(&content)?;

        Ok(manifest)
    }

    async fn validate_mod(&self, loaded_mod: &LoadedMod) -> Result<()> {
        // Validate mod manifest
        if loaded_mod.manifest.id.is_empty() {
            return Err(anyhow::anyhow!("Mod ID is empty"));
        }

        if loaded_mod.manifest.version.is_empty() {
            return Err(anyhow::anyhow!("Mod version is empty"));
        }

        // Check dependencies exist
        for _dep in &loaded_mod.manifest.dependencies {
            // Would check if dependency is available
        }

        Ok(())
    }

    async fn resolve_dependencies(&self, loaded_mod: &mut LoadedMod) -> Result<()> {
        // In a real implementation, this would:
        // 1. Build dependency graph
        // 2. Check for circular dependencies
        // 3. Determine load order
        // 4. Load dependencies first

        // For now, just log dependencies
        for dep in &loaded_mod.dependencies {
            debug!("Mod {} depends on: {}", loaded_mod.manifest.id, dep);
        }

        Ok(())
    }

    async fn load_mod_resources(&self, loaded_mod: &LoadedMod) -> Result<()> {
        // Load classes, resources, config files, etc.
        // This would integrate with the actual NOVA mod loader

        debug!("Loading resources for mod: {}", loaded_mod.manifest.id);
        Ok(())
    }

    async fn unload_mod_resources(&self, loaded_mod: &LoadedMod) -> Result<()> {
        // Unload classes, resources, etc.

        debug!("Unloading resources for mod: {}", loaded_mod.manifest.id);
        Ok(())
    }

    pub fn config(&self) -> &ModLoaderConfig {
        &self.config
    }

    pub fn config_mut(&mut self) -> &mut ModLoaderConfig {
        &mut self.config
    }
}

impl Default for ModLoader {
    fn default() -> Self {
        Self::new(ModLoaderConfig::default())
    }
}