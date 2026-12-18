//! NOVA Studio Compiler Integration
//! Provides integration with the NOVA Java compiler

pub mod java_backend;
pub mod compiler_process;
pub mod compilation_result;
pub mod incremental_compiler;

pub use java_backend::{JavaBackend, JavaBackendConfig, CompilationTask};
pub use compiler_process::{CompilerProcess, CompilerProcessConfig};
pub use compilation_result::{CompilationResult, CompilationError, CompilationWarning};
pub use incremental_compiler::{IncrementalCompiler, IncrementalConfig};