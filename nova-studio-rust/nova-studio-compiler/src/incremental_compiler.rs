//! Incremental compiler for NOVA Studio

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::{Duration, SystemTime};
use parking_lot::RwLock;
use serde::{Deserialize, Serialize};
use tracing::info;
use anyhow::Result;
use sha2::{Digest, Sha256};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct IncrementalConfig {
    pub enabled: bool,
    pub cache_dir: PathBuf,
    pub max_cache_size: usize,
    pub file_watch_debounce: Duration,
}

impl Default for IncrementalConfig {
    fn default() -> Self {
        Self {
            enabled: true,
            cache_dir: PathBuf::from(".nova-cache"),
            max_cache_size: 100 * 1024 * 1024, // 100 MB
            file_watch_debounce: Duration::from_millis(500),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FileCacheEntry {
    pub path: PathBuf,
    pub hash: String,
    pub last_modified: SystemTime,
    pub size: u64,
    pub dependencies: Vec<PathBuf>,
    pub compilation_result: Option<CachedCompilationResult>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CachedCompilationResult {
    pub success: bool,
    pub errors: Vec<CachedError>,
    pub warnings: Vec<CachedWarning>,
    pub generated_files: Vec<PathBuf>,
    pub timestamp: SystemTime,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CachedError {
    pub file: PathBuf,
    pub line: usize,
    pub column: usize,
    pub message: String,
    pub code: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CachedWarning {
    pub file: PathBuf,
    pub line: usize,
    pub column: usize,
    pub message: String,
    pub code: Option<String>,
}

pub struct IncrementalCompiler {
    config: IncrementalConfig,
    cache: Arc<RwLock<HashMap<PathBuf, FileCacheEntry>>>,
    dirty_files: Arc<RwLock<Vec<PathBuf>>>,
}

impl IncrementalCompiler {
    pub fn new(config: IncrementalConfig) -> Self {
        // Create cache directory
        let _ = std::fs::create_dir_all(&config.cache_dir);

        Self {
            config,
            cache: Arc::new(RwLock::new(HashMap::new())),
            dirty_files: Arc::new(RwLock::new(Vec::new())),
        }
    }

    pub async fn load_cache(&self) -> Result<()> {
        let cache_file = self.config.cache_dir.join("incremental_cache.json");
        if cache_file.exists() {
            let content = tokio::fs::read_to_string(&cache_file).await?;
            let cache: HashMap<PathBuf, FileCacheEntry> = serde_json::from_str(&content)?;
            let len = cache.len();
            *self.cache.write() = cache;
            info!("Loaded incremental cache with {} entries", len);
        }
        Ok(())
    }

    pub async fn save_cache(&self) -> Result<()> {
        let cache_file = self.config.cache_dir.join("incremental_cache.json");
        let cache = self.cache.read().clone();
        let content = serde_json::to_string_pretty(&cache)?;
        tokio::fs::write(&cache_file, content).await?;
        info!("Saved incremental cache with {} entries", cache.len());
        Ok(())
    }

    pub fn mark_dirty(&self, path: &Path) {
        let mut dirty = self.dirty_files.write();
        let path_buf = path.to_path_buf();
        if !dirty.contains(&path_buf) {
            dirty.push(path_buf);
        }
    }

    pub fn get_dirty_files(&self) -> Vec<PathBuf> {
        let mut dirty = self.dirty_files.write();
        let files = dirty.drain(..).collect();
        files
    }

    pub fn is_cached(&self, path: &Path) -> bool {
        let cache = self.cache.read();
        if let Some(entry) = cache.get(path) {
            // Check if file has been modified
            if let Ok(metadata) = std::fs::metadata(path) {
                if let Ok(modified) = metadata.modified() {
                    return entry.last_modified == modified && entry.hash == self.file_hash(path).unwrap_or_default();
                }
            }
        }
        false
    }

    pub fn get_cached_result(&self, path: &Path) -> Option<CachedCompilationResult> {
        let cache = self.cache.read();
        cache.get(path).and_then(|e| e.compilation_result.clone())
    }

    pub fn update_cache(&self, path: &Path, result: CachedCompilationResult) -> Result<()> {
        let hash = self.file_hash(path)?;
        let metadata = std::fs::metadata(path)?;
        let modified = metadata.modified()?;
        let size = metadata.len();

        let entry = FileCacheEntry {
            path: path.to_path_buf(),
            hash,
            last_modified: modified,
            size,
            dependencies: self.extract_dependencies(path)?,
            compilation_result: Some(result),
        };

        self.cache.write().insert(path.to_path_buf(), entry);
        Ok(())
    }

    pub fn remove_from_cache(&self, path: &Path) {
        self.cache.write().remove(path);
    }

    pub fn clear_cache(&self) {
        self.cache.write().clear();
    }

    pub fn cache_size(&self) -> usize {
        self.cache.read().len()
    }

    pub fn total_cache_size_bytes(&self) -> u64 {
        self.cache.read().values().map(|e| e.size).sum()
    }

    pub fn prune_cache(&self) -> Result<()> {
        let mut cache = self.cache.write();
        let mut entries: Vec<_> = cache.drain().collect();

        // Sort by last modified (oldest first)
        entries.sort_by_key(|(_, e)| e.last_modified);

        let mut total_size: u64 = entries.iter().map(|(_, e)| e.size).sum();
        let max_size = self.config.max_cache_size as u64;

        // Remove oldest entries until under max size
        while total_size > max_size && !entries.is_empty() {
            if let Some((_, entry)) = entries.first() {
                total_size -= entry.size;
            }
            entries.remove(0);
        }

        // Rebuild cache
        for (path, entry) in entries {
            cache.insert(path, entry);
        }

        Ok(())
    }

    fn file_hash(&self, path: &Path) -> Result<String> {
        let content = std::fs::read(path)?;
        let mut hasher = Sha256::new();
        hasher.update(&content);
        Ok(format!("{:x}", hasher.finalize()))
    }

    fn extract_dependencies(&self, path: &Path) -> Result<Vec<PathBuf>> {
        let mut deps = Vec::new();
        let content = std::fs::read_to_string(path)?;

        for line in content.lines() {
            let trimmed = line.trim();
            if trimmed.starts_with("import ") || trimmed.starts_with("from ") {
                // Extract import path
                if let Some(import) = trimmed.split_whitespace().nth(1) {
                    let import = import.trim_end_matches(';');
                    // Resolve import to file path (simplified)
                    if let Some(dep_path) = self.resolve_import(path, import) {
                        deps.push(dep_path);
                    }
                }
            }
        }

        Ok(deps)
    }

    fn resolve_import(&self, current_file: &Path, import: &str) -> Option<PathBuf> {
        // Simplified import resolution
        let current_dir = current_file.parent()?;
        Some(current_dir.join(import.replace('.', "/")).with_extension("nova"))
    }

    pub async fn watch_files(&self, paths: Vec<PathBuf>) -> Result<()> {
        if !self.config.enabled {
            return Ok(());
        }

        let dirty_files = Arc::clone(&self.dirty_files);
        let debounce = self.config.file_watch_debounce;

        for path in paths {
            let dirty_files = Arc::clone(&dirty_files);
            let path = path.clone();

            tokio::spawn(async move {
                let mut last_modified = SystemTime::UNIX_EPOCH;

                loop {
                    tokio::time::sleep(debounce).await;

                    if let Ok(metadata) = std::fs::metadata(&path) {
                        if let Ok(modified) = metadata.modified() {
                            if modified > last_modified {
                                last_modified = modified;
                                let mut dirty = dirty_files.write();
                                if !dirty.contains(&path) {
                                    dirty.push(path.clone());
                                }
                            }
                        }
                    }
                }
            });
        }

        Ok(())
    }
}

impl Default for IncrementalCompiler {
    fn default() -> Self {
        Self::new(IncrementalConfig::default())
    }
}