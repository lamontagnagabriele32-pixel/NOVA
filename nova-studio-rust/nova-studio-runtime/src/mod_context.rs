//! Mod context for NOVA Studio

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::Arc;
use parking_lot::RwLock;
use serde::{Deserialize, Serialize};
use anyhow::Result;
use nova_studio_core::NovaMod;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ModContextConfig {
    pub project_root: PathBuf,
    pub mods_directory: PathBuf,
    pub config_directory: PathBuf,
    pub data_directory: PathBuf,
    pub logs_directory: PathBuf,
}

impl Default for ModContextConfig {
    fn default() -> Self {
        Self {
            project_root: PathBuf::from("."),
            mods_directory: PathBuf::from("mods"),
            config_directory: PathBuf::from("config"),
            data_directory: PathBuf::from("data"),
            logs_directory: PathBuf::from("logs"),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ModContext {
    pub mod_id: String,
    pub config: ModContextConfig,
    pub settings: HashMap<String, serde_json::Value>,
    pub state: ModContextState,
    pub metadata: ModMetadata,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ModContextState {
    Uninitialized,
    Initializing,
    Ready,
    Running,
    Stopping,
    Stopped,
    Error,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ModMetadata {
    pub name: String,
    pub version: String,
    pub description: String,
    pub authors: Vec<String>,
    pub dependencies: Vec<String>,
    pub supported_mc_versions: Vec<String>,
    pub nova_version: String,
}

pub struct ModContextManager {
    config: ModContextConfig,
    contexts: Arc<RwLock<HashMap<String, ModContext>>>,
    global_settings: Arc<RwLock<HashMap<String, serde_json::Value>>>,
}

impl ModContextManager {
    pub fn new(config: ModContextConfig) -> Self {
        Self {
            config,
            contexts: Arc::new(RwLock::new(HashMap::new())),
            global_settings: Arc::new(RwLock::new(HashMap::new())),
        }
    }

    pub fn create_context(&self, mod_info: &NovaMod) -> Result<ModContext> {
        let metadata = ModMetadata {
            name: mod_info.name.clone(),
            version: mod_info.version.clone(),
            description: String::new(), // Not available in NovaMod
            authors: Vec::new(), // Not available in NovaMod
            dependencies: mod_info.dependencies.clone(),
            supported_mc_versions: vec![mod_info.minecraft_version.clone()],
            nova_version: String::new(), // Not available in NovaMod
        };

        let context = ModContext {
            mod_id: mod_info.id.clone(),
            config: self.config.clone(),
            settings: HashMap::new(),
            state: ModContextState::Uninitialized,
            metadata,
        };

        Ok(context)
    }

    pub fn register_context(&self, context: ModContext) {
        let mod_id = context.mod_id.clone();
        self.contexts.write().insert(mod_id, context);
    }

    pub fn get_context(&self, mod_id: &str) -> Option<ModContext> {
        self.contexts.read().get(mod_id).cloned()
    }

    pub fn get_all_contexts(&self) -> Vec<ModContext> {
        self.contexts.read().values().cloned().collect()
    }

    pub fn remove_context(&self, mod_id: &str) -> Option<ModContext> {
        self.contexts.write().remove(mod_id)
    }

    pub fn update_context_state(&self, mod_id: &str, state: ModContextState) {
        if let Some(context) = self.contexts.write().get_mut(mod_id) {
            context.state = state;
        }
    }

    pub fn get_context_setting(&self, mod_id: &str, key: &str) -> Option<serde_json::Value> {
        self.contexts.read()
            .get(mod_id)
            .and_then(|c| c.settings.get(key).cloned())
    }

    pub fn set_context_setting(&self, mod_id: &str, key: String, value: serde_json::Value) {
        if let Some(context) = self.contexts.write().get_mut(mod_id) {
            context.settings.insert(key, value);
        }
    }

    pub fn get_global_setting(&self, key: &str) -> Option<serde_json::Value> {
        self.global_settings.read().get(key).cloned()
    }

    pub fn set_global_setting(&self, key: String, value: serde_json::Value) {
        self.global_settings.write().insert(key, value);
    }

    pub fn get_mod_config_path(&self, mod_id: &str, file_name: &str) -> PathBuf {
        self.config.config_directory.join(mod_id).join(file_name)
    }

    pub fn get_mod_data_path(&self, mod_id: &str, file_name: &str) -> PathBuf {
        self.config.data_directory.join(mod_id).join(file_name)
    }

    pub fn get_mod_log_path(&self, mod_id: &str) -> PathBuf {
        self.config.logs_directory.join(format!("{}.log", mod_id))
    }

    pub fn ensure_directories(&self) -> Result<()> {
        std::fs::create_dir_all(&self.config.mods_directory)?;
        std::fs::create_dir_all(&self.config.config_directory)?;
        std::fs::create_dir_all(&self.config.data_directory)?;
        std::fs::create_dir_all(&self.config.logs_directory)?;
        Ok(())
    }

    pub fn config(&self) -> &ModContextConfig {
        &self.config
    }
}

impl Default for ModContextManager {
    fn default() -> Self {
        Self::new(ModContextConfig::default())
    }
}