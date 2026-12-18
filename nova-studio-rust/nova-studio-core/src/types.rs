//! Core types for NOVA Studio

use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::time::{SystemTime, UNIX_EPOCH};
use uuid::Uuid;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct NovaProject {
    pub id: String,
    pub name: String,
    pub path: String,
    pub template: String,
    pub created_at: u64,
    pub modified_at: u64,
    pub minecraft_version: String,
    pub nova_version: String,
}

impl NovaProject {
    pub fn new(name: String, path: String, template: String) -> Self {
        let now = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs();
        Self {
            id: Uuid::new_v4().to_string(),
            name,
            path,
            template,
            created_at: now,
            modified_at: now,
            minecraft_version: "1.20.1".to_string(),
            nova_version: "0.1.0".to_string(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct NovaMod {
    pub id: String,
    pub name: String,
    pub version: String,
    pub path: String,
    pub enabled: bool,
    pub minecraft_version: String,
    pub dependencies: Vec<String>,
    pub has_errors: bool,
    pub error_message: Option<String>,
    // Extended metadata fields
    #[serde(default)]
    pub description: String,
    #[serde(default)]
    pub authors: Vec<String>,
    #[serde(default)]
    pub supported_mc_versions: Vec<String>,
    #[serde(default)]
    pub nova_version: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CompilerOutput {
    pub success: bool,
    pub output: String,
    pub errors: Vec<CompilerError>,
    pub warnings: Vec<CompilerWarning>,
    pub duration_ms: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CompilerError {
    pub file: String,
    pub line: usize,
    pub column: usize,
    pub message: String,
    pub severity: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CompilerWarning {
    pub file: String,
    pub line: usize,
    pub column: usize,
    pub message: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TerminalSession {
    pub id: String,
    pub name: String,
    pub cwd: String,
    pub shell: String,
    pub pid: Option<u32>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct NovaSettings {
    pub theme: String,
    pub font_size: u32,
    pub tab_size: u32,
    pub word_wrap: bool,
    pub minimap: bool,
    pub auto_save: bool,
    pub java_path: String,
    pub minecraft_dir: String,
    pub memory_allocation: String,
    pub mc_version: String,
    pub live_reload: bool,
    pub compiler_path: String,
    pub nova_installation_path: String,
}

impl Default for NovaSettings {
    fn default() -> Self {
        Self {
            theme: "dark".to_string(),
            font_size: 14,
            tab_size: 4,
            word_wrap: false,
            minimap: true,
            auto_save: true,
            java_path: String::new(),
            minecraft_dir: String::new(),
            memory_allocation: "4G".to_string(),
            mc_version: "1.20.1".to_string(),
            live_reload: true,
            compiler_path: String::new(),
            nova_installation_path: String::new(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FileEntry {
    pub name: String,
    pub path: String,
    pub is_dir: bool,
    pub size: Option<u64>,
    pub modified: Option<u64>,
    // Editor-specific fields
    #[serde(skip_serializing_if = "String::is_empty")]
    pub content: String,
    #[serde(skip)]
    pub is_dirty: bool,
    #[serde(skip_serializing_if = "String::is_empty")]
    pub language: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct UpdateInfo {
    pub available: bool,
    pub current_version: String,
    pub latest_version: String,
    pub release_notes: String,
    pub download_url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LiveReloadEvent {
    pub event_type: String,
    pub file_path: String,
    pub content: Option<String>,
    pub timestamp: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ValidationResult {
    pub valid: bool,
    pub problems: Vec<ValidationProblem>,
    pub load_order: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ValidationProblem {
    pub code: String,
    pub message: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ReloadResult {
    pub success: bool,
    pub applied: bool,
    pub restart_required: bool,
    pub message: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct WatchResult {
    pub process_id: u32,
    pub watching: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DoctorResult {
    pub success: bool,
    pub output: String,
    pub errors: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct InspectResult {
    pub success: bool,
    pub fails: u32,
    pub output: String,
    pub errors: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TestResult {
    pub success: bool,
    pub passed: u32,
    pub failed: u32,
    pub skipped: u32,
    pub duration_ms: u64,
    pub output: String,
    pub errors: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ProjectStructureValidation {
    pub valid: bool,
    pub issues: Vec<StructureIssue>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct StructureIssue {
    pub code: String,
    pub message: String,
    pub severity: String,
}