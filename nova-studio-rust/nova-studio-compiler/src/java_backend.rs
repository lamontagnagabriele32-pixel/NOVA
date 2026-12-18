//! Java backend for NOVA compiler integration

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::{Mutex, mpsc};
use tokio::time::timeout;
use serde::{Deserialize, Serialize};
use tracing::{info, warn};
use anyhow::{Result, Context};
use crate::{compilation_result::CompilationResult, compiler_process::{CompilerProcess, CompilerProcessConfig}};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct JavaBackendConfig {
    pub java_path: PathBuf,
    pub nova_compiler_jar: PathBuf,
    pub classpath: Vec<PathBuf>,
    pub jvm_args: Vec<String>,
    pub working_dir: PathBuf,
    pub timeout: Duration,
    pub memory: String,
}

impl Default for JavaBackendConfig {
    fn default() -> Self {
        Self {
            java_path: PathBuf::from("java"),
            nova_compiler_jar: PathBuf::from("nova-compiler.jar"),
            classpath: Vec::new(),
            jvm_args: vec!["-Xmx2G".to_string(), "-Dfile.encoding=UTF-8".to_string()],
            working_dir: std::env::current_dir().unwrap_or_default(),
            timeout: Duration::from_secs(120),
            memory: "2G".to_string(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CompilationTask {
    pub id: String,
    pub project_path: PathBuf,
    pub source_files: Vec<PathBuf>,
    pub output_dir: PathBuf,
    pub classpath: Vec<PathBuf>,
    pub options: CompilationOptions,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CompilationOptions {
    pub target_version: String,
    pub debug: bool,
    pub optimize: bool,
    pub strict: bool,
    pub generate_sources: bool,
    pub annotation_processing: bool,
    pub incremental: bool,
}

impl Default for CompilationOptions {
    fn default() -> Self {
        Self {
            target_version: "17".to_string(),
            debug: true,
            optimize: false,
            strict: true,
            generate_sources: true,
            annotation_processing: true,
            incremental: true,
        }
    }
}

pub struct JavaBackend {
    config: JavaBackendConfig,
    running_compilations: Arc<Mutex<HashMap<String, Arc<CompilerProcess>>>>,
}

impl JavaBackend {
    pub fn new(config: JavaBackendConfig) -> Self {
        Self {
            config,
            running_compilations: Arc::new(Mutex::new(HashMap::new())),
        }
    }

    pub async fn compile(&self, task: CompilationTask) -> Result<CompilationResult> {
        info!("Starting compilation task: {}", task.id);

        let start = std::time::Instant::now();

        // Create compiler process config from JavaBackendConfig
        let compiler_config = self.to_compiler_process_config(&task);

        // Create channels for streaming output
        let (stdout_tx, mut stdout_rx) = mpsc::unbounded_channel::<String>();
        let (stderr_tx, mut stderr_rx) = mpsc::unbounded_channel::<String>();

        // Create and configure compiler process
        let mut compiler_process = CompilerProcess::new(compiler_config);
        compiler_process.set_stdout_handler(stdout_tx);
        compiler_process.set_stderr_handler(stderr_tx);

        // Build compiler arguments
        let args = self.build_compiler_args(&task);

        // Spawn the process
        compiler_process.spawn(args).await
            .context("Failed to spawn compiler process")?;

        // Track running compilation
        let process_arc = Arc::new(compiler_process);
        {
            let mut running = self.running_compilations.lock().await;
            running.insert(task.id.clone(), process_arc.clone());
        }

        // Collect stdout/stderr in background
        let mut stdout_lines = Vec::new();
        let mut stderr_lines = Vec::new();
        let stdout_handle = tokio::spawn(async move {
            while let Some(line) = stdout_rx.recv().await {
                stdout_lines.push(line);
            }
            stdout_lines
        });
        let stderr_handle = tokio::spawn(async move {
            while let Some(line) = stderr_rx.recv().await {
                stderr_lines.push(line);
            }
            stderr_lines
        });

        // Wait for completion with timeout
        let wait_result = timeout(self.config.timeout, async {
            process_arc.wait().await
        }).await;

        // Wait for output collection to finish
        let stdout = stdout_handle.await.unwrap_or_default().join("\n");
        let stderr = stderr_handle.await.unwrap_or_default().join("\n");

        // Remove from running compilations
        {
            let mut running = self.running_compilations.lock().await;
            running.remove(&task.id);
        }

        let exit_status = match wait_result {
            Ok(Ok(status)) => status,
            Ok(Err(e)) => return Err(e.into()),
            Err(_) => {
                // Timeout - kill process
                self.kill_compilation(&task.id).await;
                return Err(anyhow::anyhow!("Compilation timed out after {:?}", self.config.timeout));
            }
        };

        let success = exit_status.success();

        // Parse errors and warnings from stderr
        let (errors, warnings) = if !stderr.is_empty() {
            let result = crate::compilation_result::parse_compiler_output(&stderr, &task.project_path);
            (result.errors, result.warnings)
        } else {
            (Vec::new(), Vec::new())
        };

        let compiler_output = CompilationResult {
            success,
            exit_code: exit_status.code(),
            stdout,
            stderr,
            errors,
            warnings,
            generated_files: Vec::new(),
            duration_ms: start.elapsed().as_millis() as u64,
            timestamp: chrono::Utc::now().to_rfc3339(),
        };

        if success {
            info!("Compilation task {} succeeded", task.id);
        } else {
            warn!("Compilation task {} failed with exit code {:?}", task.id, exit_status.code());
        }

        Ok(compiler_output)
    }

    fn to_compiler_process_config(&self, task: &CompilationTask) -> CompilerProcessConfig {
        CompilerProcessConfig {
            java_path: self.config.java_path.clone(),
            compiler_jar: self.config.nova_compiler_jar.clone(),
            classpath: {
                let mut cp = self.config.classpath.clone();
                cp.push(self.config.nova_compiler_jar.clone());
                cp.extend(task.classpath.clone());
                cp
            },
            jvm_args: {
                let mut args = self.config.jvm_args.clone();
                args.push(format!("-Xmx{}", self.config.memory));
                args
            },
            working_dir: task.project_path.clone(),
            env: {
                let mut env = HashMap::new();
                env.insert("NOVA_PROJECT_PATH".to_string(), task.project_path.to_string_lossy().to_string());
                if let Ok(java_home) = std::env::var("JAVA_HOME") {
                    env.insert("JAVA_HOME".to_string(), java_home);
                }
                env
            },
        }
    }

    fn build_compiler_args(&self, task: &CompilationTask) -> Vec<String> {
        let mut args = Vec::new();

        args.push("--project".to_string());
        args.push(task.project_path.to_string_lossy().to_string());
        args.push("--output".to_string());
        args.push(task.output_dir.to_string_lossy().to_string());

        if task.options.debug {
            args.push("--debug".to_string());
        }

        if task.options.optimize {
            args.push("--optimize".to_string());
        }

        if task.options.strict {
            args.push("--strict".to_string());
        }

        if task.options.generate_sources {
            args.push("--generate-sources".to_string());
        }

        if !task.options.annotation_processing {
            args.push("--no-annotation-processing".to_string());
        }

        if task.options.incremental {
            args.push("--incremental".to_string());
        }

        // Source files
        for file in &task.source_files {
            args.push("--source".to_string());
            args.push(file.to_string_lossy().to_string());
        }

        args
    }

    pub async fn kill_compilation(&self, task_id: &str) {
        let mut running = self.running_compilations.lock().await;
        if let Some(process) = running.remove(task_id) {
            let _ = process.kill().await;
            info!("Killed compilation task: {}", task_id);
        }
    }

    pub async fn kill_all(&self) {
        let mut running = self.running_compilations.lock().await;
        for (id, process) in running.drain() {
            let _ = process.kill().await;
            info!("Killed compilation task: {}", id);
        }
    }

    pub fn config(&self) -> &JavaBackendConfig {
        &self.config
    }

    pub fn config_mut(&mut self) -> &mut JavaBackendConfig {
        &mut self.config
    }
}