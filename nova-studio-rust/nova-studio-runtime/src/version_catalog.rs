//! Version catalog for NOVA Studio

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::Arc;
use parking_lot::RwLock;
use serde::{Deserialize, Serialize};
use tracing::info;
use anyhow::{Result, Context};
use chrono::{DateTime, Utc};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VersionCatalog {
    pub entries: HashMap<String, Vec<VersionEntry>>,
    pub last_updated: DateTime<Utc>,
    pub source: CatalogSource,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VersionEntry {
    pub id: String,
    pub name: String,
    pub version: String,
    pub release_type: ReleaseType,
    pub release_date: DateTime<Utc>,
    pub download_url: String,
    pub checksum: Option<String>,
    pub size: Option<u64>,
    pub changelog: Option<String>,
    pub dependencies: Vec<DependencySpec>,
    pub supported_mc_versions: Vec<String>,
    pub nova_version: String,
    pub description: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ReleaseType {
    Release,
    Beta,
    Alpha,
    Snapshot,
    Nightly,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DependencySpec {
    pub id: String,
    pub version_range: String,
    pub optional: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum CatalogSource {
    Local,
    Remote,
    Builtin,
}

pub struct VersionCatalogManager {
    catalog: Arc<RwLock<VersionCatalog>>,
    cache_dir: PathBuf,
    remote_url: Option<String>,
}

impl VersionCatalogManager {
    pub fn new(cache_dir: PathBuf, remote_url: Option<String>) -> Self {
        let catalog = VersionCatalog {
            entries: HashMap::new(),
            last_updated: Utc::now(),
            source: CatalogSource::Builtin,
        };

        Self {
            catalog: Arc::new(RwLock::new(catalog)),
            cache_dir,
            remote_url,
        }
    }

    pub fn add_entry(&self, entry: VersionEntry) {
        let mut catalog = self.catalog.write();
        catalog.entries
            .entry(entry.id.clone())
            .or_default()
            .push(entry);
    }

    pub fn add_entries(&self, entries: Vec<VersionEntry>) {
        let mut catalog = self.catalog.write();
        for entry in entries {
            catalog.entries
                .entry(entry.id.clone())
                .or_default()
                .push(entry);
        }
    }

    pub fn get_versions(&self, mod_id: &str) -> Vec<VersionEntry> {
        self.catalog.read()
            .entries
            .get(mod_id)
            .cloned()
            .unwrap_or_default()
    }

    pub fn get_latest_version(&self, mod_id: &str, release_type: Option<ReleaseType>) -> Option<VersionEntry> {
        let versions = self.get_versions(mod_id);

        versions.into_iter()
            .filter(|v| release_type.map_or(true, |rt| v.release_type == rt))
            .max_by_key(|v| v.release_date)
    }

    pub fn get_version(&self, mod_id: &str, version: &str) -> Option<VersionEntry> {
        self.get_versions(mod_id)
            .into_iter()
            .find(|v| v.version == version)
    }

    pub fn search(&self, query: &str) -> Vec<VersionEntry> {
        let catalog = self.catalog.read();
        let query_lower = query.to_lowercase();

        catalog.entries.values()
            .flat_map(|versions| versions.iter())
            .filter(|entry| {
                entry.id.to_lowercase().contains(&query_lower) ||
                entry.name.to_lowercase().contains(&query_lower) ||
                entry.description.to_lowercase().contains(&query_lower)
            })
            .cloned()
            .collect()
    }

    pub fn get_all_mods(&self) -> Vec<String> {
        self.catalog.read().entries.keys().cloned().collect()
    }

    pub async fn load_from_cache(&self) -> Result<()> {
        let cache_file = self.cache_dir.join("version_catalog.json");
        if cache_file.exists() {
            let content = tokio::fs::read_to_string(&cache_file).await?;
            let catalog: VersionCatalog = serde_json::from_str(&content)?;
            let entry_count = catalog.entries.len();
            *self.catalog.write() = catalog;
            info!("Loaded version catalog with {} mods", entry_count);
        }
        Ok(())
    }

    pub async fn save_to_cache(&self) -> Result<()> {
        let cache_file = self.cache_dir.join("version_catalog.json");
        let catalog = self.catalog.read().clone();
        let content = serde_json::to_string_pretty(&catalog)?;
        tokio::fs::write(&cache_file, content).await?;
        info!("Saved version catalog");
        Ok(())
    }

    pub async fn fetch_from_remote(&self) -> Result<()> {
        if let Some(url) = &self.remote_url {
            info!("Fetching version catalog from {}", url);

            let client = reqwest::Client::new();
            let response = client.get(url)
                .send()
                .await
                .context("Failed to fetch remote catalog")?;

            if response.status().is_success() {
                let content = response.text().await?;
                let catalog: VersionCatalog = serde_json::from_str(&content)?;

                *self.catalog.write() = catalog;
                self.save_to_cache().await?;

                info!("Updated version catalog from remote");
            } else {
                return Err(anyhow::anyhow!("Remote catalog fetch failed: {}", response.status()));
            }
        }
        Ok(())
    }

    pub fn get_catalog_info(&self) -> (usize, DateTime<Utc>, CatalogSource) {
        let catalog = self.catalog.read();
        (catalog.entries.len(), catalog.last_updated, catalog.source)
    }

    pub fn clear(&self) {
        self.catalog.write().entries.clear();
    }
}

impl Default for VersionCatalogManager {
    fn default() -> Self {
        Self::new(PathBuf::from(".nova-cache"), None)
    }
}

/// Built-in version catalog with known NOVA versions
pub fn builtin_catalog() -> VersionCatalog {
    let mut entries = HashMap::new();

    // NOVA Core
    entries.insert("nova-core".to_string(), vec![
        VersionEntry {
            id: "nova-core".to_string(),
            name: "NOVA Core".to_string(),
            version: "0.1.0".to_string(),
            release_type: ReleaseType::Release,
            release_date: Utc::now(),
            download_url: "https://github.com/nova-lang/nova/releases/download/v0.1.0/nova-core-0.1.0.jar".to_string(),
            checksum: None,
            size: None,
            changelog: Some("Initial release".to_string()),
            dependencies: vec![],
            supported_mc_versions: vec!["1.20.1".to_string()],
            nova_version: "0.1.0".to_string(),
            description: "NOVA Core modding platform".to_string(),
        }
    ]);

    // NOVA Compiler
    entries.insert("nova-compiler".to_string(), vec![
        VersionEntry {
            id: "nova-compiler".to_string(),
            name: "NOVA Compiler".to_string(),
            version: "0.1.0".to_string(),
            release_type: ReleaseType::Release,
            release_date: Utc::now(),
            download_url: "https://github.com/nova-lang/nova/releases/download/v0.1.0/nova-compiler-0.1.0.jar".to_string(),
            checksum: None,
            size: None,
            changelog: Some("Initial release".to_string()),
            dependencies: vec![
                DependencySpec {
                    id: "nova-core".to_string(),
                    version_range: "^0.1.0".to_string(),
                    optional: false,
                }
            ],
            supported_mc_versions: vec!["1.20.1".to_string()],
            nova_version: "0.1.0".to_string(),
            description: "NOVA Compiler for NOVA language".to_string(),
        }
    ]);

    // NOVA Language Server
    entries.insert("nova-language-server".to_string(), vec![
        VersionEntry {
            id: "nova-language-server".to_string(),
            name: "NOVA Language Server".to_string(),
            version: "0.1.0".to_string(),
            release_type: ReleaseType::Release,
            release_date: Utc::now(),
            download_url: "https://github.com/nova-lang/nova/releases/download/v0.1.0/nova-language-server-0.1.0.jar".to_string(),
            checksum: None,
            size: None,
            changelog: Some("Initial release".to_string()),
            dependencies: vec![
                DependencySpec {
                    id: "nova-core".to_string(),
                    version_range: "^0.1.0".to_string(),
                    optional: false,
                }
            ],
            supported_mc_versions: vec!["1.20.1".to_string()],
            nova_version: "0.1.0".to_string(),
            description: "NOVA Language Server Protocol implementation".to_string(),
        }
    ]);

    // NOVA Debug Adapter
    entries.insert("nova-debug-adapter".to_string(), vec![
        VersionEntry {
            id: "nova-debug-adapter".to_string(),
            name: "NOVA Debug Adapter".to_string(),
            version: "0.1.0".to_string(),
            release_type: ReleaseType::Release,
            release_date: Utc::now(),
            download_url: "https://github.com/nova-lang/nova/releases/download/v0.1.0/nova-debug-adapter-0.1.0.jar".to_string(),
            checksum: None,
            size: None,
            changelog: Some("Initial release".to_string()),
            dependencies: vec![
                DependencySpec {
                    id: "nova-core".to_string(),
                    version_range: "^0.1.0".to_string(),
                    optional: false,
                }
            ],
            supported_mc_versions: vec!["1.20.1".to_string()],
            nova_version: "0.1.0".to_string(),
            description: "NOVA Debug Adapter for debugging NOVA mods".to_string(),
        }
    ]);

    VersionCatalog {
        entries,
        last_updated: Utc::now(),
        source: CatalogSource::Builtin,
    }
}