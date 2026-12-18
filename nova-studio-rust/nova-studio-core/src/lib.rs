//! NOVA Studio Core Library
//! Core types, error handling, project management, and state management

pub mod error;
pub mod types;
pub mod nova_installation;
pub mod settings;
pub mod project;
pub mod state;

pub use error::{NovaError, NovaErrorInfo, NovaResult, ErrorBuilder, RecoveryAction, Severity, Category, CompilerError};
pub use types::*;
pub use nova_installation::{find_nova_installation, build_nova_classpath, build_nova_module_path, get_native_lib_path, javafx_module_args, detect_java, get_java_version};
pub use settings::SettingsManager;
pub use project::ProjectManager;
pub use state::{AppState, StateManager, SharedState};
pub mod installation;
