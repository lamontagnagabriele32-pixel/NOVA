//! Nova Studio Error Handling System
//! Migrated from Tauri implementation during Electron/Tauri removal (2026-11-17)
//! Now native Rust with ErrorBuilder factory and RecoveryAction support

use std::fmt;
use thiserror::Error;
use anyhow;

#[derive(Error, Debug)]
pub enum NovaError {
    #[error("Project not found: {path}")]
    ProjectNotFound { path: String },

    #[error("Failed to create project at {path}: {reason}")]
    ProjectCreateFailed { path: String, reason: String },

    #[error("Failed to read file {path}: {reason}")]
    FileReadFailed { path: String, reason: String },

    #[error("Failed to write file {path}: {reason}")]
    FileWriteFailed { path: String, reason: String },

    #[error("Java not found at {path}")]
    JavaNotFound { path: String },

    #[error("Build failed: {message}")]
    BuildFailed { message: String },

    #[error("Nova not built. Run scripts/build.sh first.")]
    NovaNotBuilt,

    #[error("Failed to compile mod at {path}: {reason}")]
    RunModCompileFailed { path: String, reason: String },

    #[error("Mod not found: {id}")]
    ModNotFound { id: String },

    #[error("Configuration invalid: {file}: {reason}")]
    ConfigInvalid { file: String, reason: String },

    #[error("System permission denied: {operation}")]
    SystemPermissionDenied { operation: String },

    #[error("Unknown error in {operation}: {reason}")]
    Unknown { operation: String, reason: String },
}

impl NovaError {
    pub fn project_not_found(path: &str) -> Self {
        Self::ProjectNotFound { path: path.to_string() }
    }

    pub fn project_create_failed(path: &str, reason: &str) -> Self {
        Self::ProjectCreateFailed { path: path.to_string(), reason: reason.to_string() }
    }

    pub fn file_read_failed(path: &str, reason: &str) -> Self {
        Self::FileReadFailed { path: path.to_string(), reason: reason.to_string() }
    }

    pub fn file_write_failed(path: &str, reason: &str) -> Self {
        Self::FileWriteFailed { path: path.to_string(), reason: reason.to_string() }
    }

    pub fn java_not_found(path: &str) -> Self {
        Self::JavaNotFound { path: path.to_string() }
    }

    pub fn build_failed(message: &str) -> Self {
        Self::BuildFailed { message: message.to_string() }
    }

    pub fn build_nova_not_built() -> Self {
        Self::NovaNotBuilt
    }

    pub fn run_mod_compile_failed(path: &str, reason: &str) -> Self {
        Self::RunModCompileFailed { path: path.to_string(), reason: reason.to_string() }
    }

    pub fn mod_not_found(id: &str) -> Self {
        Self::ModNotFound { id: id.to_string() }
    }

    pub fn config_invalid(file: &str, reason: &str) -> Self {
        Self::ConfigInvalid { file: file.to_string(), reason: reason.to_string() }
    }

    pub fn system_permission_denied(operation: &str) -> Self {
        Self::SystemPermissionDenied { operation: operation.to_string() }
    }

    pub fn unknown(operation: &str, reason: &str) -> Self {
        Self::Unknown { operation: operation.to_string(), reason: reason.to_string() }
    }
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct NovaErrorInfo {
    pub code: String,
    pub message: String,
    pub technical: Option<String>,
    pub hint: Option<String>,
    pub recovery_actions: Vec<RecoveryAction>,
    pub severity: Severity,
    pub category: Category,
    pub timestamp: u64,
    pub context: serde_json::Value,
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct RecoveryAction {
    pub label: String,
    pub action: String,
    pub params: serde_json::Value,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, serde::Serialize, serde::Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Severity {
    Info,
    Warning,
    Error,
    Critical,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, serde::Serialize, serde::Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Category {
    FileSystem,
    Network,
    Compilation,
    Runtime,
    Configuration,
    Validation,
    UserInput,
    Internal,
    External,
    Unknown,
}

pub struct ErrorBuilder {
    info: NovaErrorInfo,
}

impl ErrorBuilder {
    pub fn new(code: &str, message: &str) -> Self {
        Self {
            info: NovaErrorInfo {
                code: code.to_string(),
                message: message.to_string(),
                technical: None,
                hint: None,
                recovery_actions: Vec::new(),
                severity: Severity::Error,
                category: Category::Unknown,
                timestamp: std::time::SystemTime::now()
                    .duration_since(std::time::UNIX_EPOCH)
                    .unwrap()
                    .as_secs(),
                context: serde_json::json!({}),
            },
        }
    }

    pub fn with_technical(mut self, technical: &str) -> Self {
        self.info.technical = Some(technical.to_string());
        self
    }

    pub fn with_hint(mut self, hint: &str) -> Self {
        self.info.hint = Some(hint.to_string());
        self
    }

    pub fn with_recovery(mut self, action: RecoveryAction) -> Self {
        self.info.recovery_actions.push(action);
        self
    }

    pub fn with_severity(mut self, severity: Severity) -> Self {
        self.info.severity = severity;
        self
    }

    pub fn with_category(mut self, category: Category) -> Self {
        self.info.category = category;
        self
    }

    pub fn with_context(mut self, key: &str, value: serde_json::Value) -> Self {
        if let serde_json::Value::Object(ref mut map) = self.info.context {
            map.insert(key.to_string(), value);
        }
        self
    }

    pub fn build(self) -> NovaErrorInfo {
        self.info
    }
}

impl ErrorBuilder {
    pub fn project_not_found(path: &str) -> NovaErrorInfo {
        ErrorBuilder::new("PROJECT_NOT_FOUND", &format!("Project not found: {}", path))
            .with_category(Category::FileSystem)
            .with_recovery(RecoveryAction {
                label: "Create new project".to_string(),
                action: "create_project".to_string(),
                params: serde_json::json!({}),
            })
            .build()
    }

    pub fn project_create_failed(path: &str, reason: &str) -> NovaErrorInfo {
        ErrorBuilder::new("PROJECT_CREATE_FAILED", &format!("Failed to create project: {}", reason))
            .with_technical(&format!("Path: {}", path))
            .with_category(Category::FileSystem)
            .with_recovery(RecoveryAction {
                label: "Choose different location".to_string(),
                action: "choose_location".to_string(),
                params: serde_json::json!({}),
            })
            .build()
    }

    pub fn file_read_failed(path: &str, reason: &str) -> NovaErrorInfo {
        ErrorBuilder::new("FILE_READ_FAILED", &format!("Failed to read file: {}", reason))
            .with_technical(&format!("Path: {}", path))
            .with_category(Category::FileSystem)
            .with_recovery(RecoveryAction {
                label: "Check file permissions".to_string(),
                action: "check_permissions".to_string(),
                params: serde_json::json!({"path": path}),
            })
            .build()
    }

    pub fn file_write_failed(path: &str, reason: &str) -> NovaErrorInfo {
        ErrorBuilder::new("FILE_WRITE_FAILED", &format!("Failed to write file: {}", reason))
            .with_technical(&format!("Path: {}", path))
            .with_category(Category::FileSystem)
            .with_recovery(RecoveryAction {
                label: "Check disk space".to_string(),
                action: "check_disk_space".to_string(),
                params: serde_json::json!({}),
            })
            .build()
    }

    pub fn java_not_found(path: &str) -> NovaErrorInfo {
        ErrorBuilder::new("JAVA_NOT_FOUND", &format!("Java not found at: {}", path))
            .with_category(Category::Configuration)
            .with_recovery(RecoveryAction {
                label: "Configure Java path".to_string(),
                action: "configure_java".to_string(),
                params: serde_json::json!({}),
            })
            .with_recovery(RecoveryAction {
                label: "Auto-detect Java".to_string(),
                action: "detect_java".to_string(),
                params: serde_json::json!({}),
            })
            .build()
    }

    pub fn build_failed(stderr: &str, errors: Vec<CompilerError>) -> NovaErrorInfo {
        let mut builder = ErrorBuilder::new("BUILD_FAILED", "Build failed")
            .with_technical(stderr)
            .with_category(Category::Compilation)
            .with_severity(Severity::Error);

        for err in errors {
            builder = builder.with_context(&format!("error_{}", err.line), serde_json::json!({
                "file": err.file,
                "line": err.line,
                "column": err.column,
                "message": err.message,
                "severity": err.severity,
            }));
        }

        builder = builder.with_recovery(RecoveryAction {
            label: "View problems".to_string(),
            action: "show_problems".to_string(),
            params: serde_json::json!({}),
        });

        builder.build()
    }

    pub fn build_nova_not_built() -> NovaErrorInfo {
        ErrorBuilder::new("NOVA_NOT_BUILT", "Nova compiler not built")
            .with_category(Category::Configuration)
            .with_recovery(RecoveryAction {
                label: "Build Nova".to_string(),
                action: "build_nova".to_string(),
                params: serde_json::json!({}),
            })
            .build()
    }

    pub fn run_java_not_found(path: &str) -> NovaErrorInfo {
        ErrorBuilder::new("RUN_JAVA_NOT_FOUND", &format!("Java not found for running: {}", path))
            .with_category(Category::Configuration)
            .with_recovery(RecoveryAction {
                label: "Configure Java".to_string(),
                action: "configure_java".to_string(),
                params: serde_json::json!({}),
            })
            .build()
    }

    pub fn run_mod_compile_failed(path: &str, reason: &str) -> NovaErrorInfo {
        ErrorBuilder::new("RUN_MOD_COMPILE_FAILED", &format!("Failed to compile mod for running: {}", reason))
            .with_technical(&format!("Project: {}", path))
            .with_category(Category::Compilation)
            .build()
    }

    pub fn mod_not_found(id: &str) -> NovaErrorInfo {
        ErrorBuilder::new("MOD_NOT_FOUND", &format!("Mod not found: {}", id))
            .with_category(Category::FileSystem)
            .build()
    }

    pub fn config_invalid(file: &str, reason: &str) -> NovaErrorInfo {
        ErrorBuilder::new("CONFIG_INVALID", &format!("Invalid configuration in {}: {}", file, reason))
            .with_category(Category::Configuration)
            .with_recovery(RecoveryAction {
                label: "Reset to defaults".to_string(),
                action: "reset_settings".to_string(),
                params: serde_json::json!({}),
            })
            .build()
    }
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct CompilerError {
    pub file: String,
    pub line: usize,
    pub column: usize,
    pub message: String,
    pub severity: String,
}

pub type NovaResult<T> = Result<T, NovaError>;

impl From<NovaError> for NovaErrorInfo {
    fn from(err: NovaError) -> Self {
        match err {
            NovaError::ProjectNotFound { path } => ErrorBuilder::project_not_found(&path),
            NovaError::ProjectCreateFailed { path, reason } => ErrorBuilder::project_create_failed(&path, &reason),
            NovaError::FileReadFailed { path, reason } => ErrorBuilder::file_read_failed(&path, &reason),
            NovaError::FileWriteFailed { path, reason } => ErrorBuilder::file_write_failed(&path, &reason),
            NovaError::JavaNotFound { path } => ErrorBuilder::java_not_found(&path),
            NovaError::BuildFailed { message } => ErrorBuilder::new("BUILD_FAILED", &message).with_category(Category::Compilation).build(),
            NovaError::NovaNotBuilt => ErrorBuilder::build_nova_not_built(),
            NovaError::RunModCompileFailed { path, reason } => ErrorBuilder::run_mod_compile_failed(&path, &reason),
            NovaError::ModNotFound { id } => ErrorBuilder::mod_not_found(&id),
            NovaError::ConfigInvalid { file, reason } => ErrorBuilder::config_invalid(&file, &reason),
            NovaError::SystemPermissionDenied { operation } => ErrorBuilder::new("PERMISSION_DENIED", &format!("Permission denied: {}", operation)).with_category(Category::FileSystem).build(),
            NovaError::Unknown { operation, reason } => ErrorBuilder::new("UNKNOWN", &format!("Unknown error in {}: {}", operation, reason)).with_category(Category::Unknown).build(),
        }
    }
}

impl From<anyhow::Error> for NovaError {
    fn from(err: anyhow::Error) -> Self {
        NovaError::unknown("anyhow", &err.to_string())
    }
}