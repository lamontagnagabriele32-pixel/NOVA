//! Compiler process management

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::Arc;
use tokio::sync::{Mutex, mpsc};
use tokio::process::Child;
use tracing::{debug, info};
use anyhow::Result;

#[derive(Debug, Clone)]
pub struct CompilerProcessConfig {
    pub java_path: PathBuf,
    pub compiler_jar: PathBuf,
    pub classpath: Vec<PathBuf>,
    pub jvm_args: Vec<String>,
    pub working_dir: PathBuf,
    pub env: HashMap<String, String>,
}

impl Default for CompilerProcessConfig {
    fn default() -> Self {
        Self {
            java_path: PathBuf::from("java"),
            compiler_jar: PathBuf::from("nova-compiler.jar"),
            classpath: Vec::new(),
            jvm_args: vec!["-Xmx2G".to_string()],
            working_dir: std::env::current_dir().unwrap_or_default(),
            env: HashMap::new(),
        }
    }
}

/// Unified compiler process wrapper for long-running compilation with streaming output
pub struct CompilerProcess {
    config: CompilerProcessConfig,
    child: Arc<Mutex<Option<Child>>>,
    stdout_tx: Option<mpsc::UnboundedSender<String>>,
    stderr_tx: Option<mpsc::UnboundedSender<String>>,
}

impl CompilerProcess {
    pub fn new(config: CompilerProcessConfig) -> Self {
        Self {
            config,
            child: Arc::new(Mutex::new(None)),
            stdout_tx: None,
            stderr_tx: None,
        }
    }

    pub fn set_stdout_handler(&mut self, tx: mpsc::UnboundedSender<String>) {
        self.stdout_tx = Some(tx);
    }

    pub fn set_stderr_handler(&mut self, tx: mpsc::UnboundedSender<String>) {
        self.stderr_tx = Some(tx);
    }

    /// Spawn the compiler process with the given arguments
    pub async fn spawn(&self, args: Vec<String>) -> Result<u32> {
        let mut cmd = tokio::process::Command::new(&self.config.java_path);

        for arg in &self.config.jvm_args {
            cmd.arg(arg);
        }

        let mut classpath = self.config.classpath.clone();
        classpath.push(self.config.compiler_jar.clone());

        let cp_str = classpath.iter()
            .map(|p| p.to_string_lossy())
            .collect::<Vec<_>>()
            .join(if cfg!(windows) { ";" } else { ":" });

        cmd.arg("-cp").arg(cp_str);
        cmd.arg("dev.nova.compiler.Main");

        for arg in args {
            cmd.arg(arg);
        }

        cmd.current_dir(&self.config.working_dir);

        for (key, value) in &self.config.env {
            cmd.env(key, value);
        }

        cmd.stdout(std::process::Stdio::piped());
        cmd.stderr(std::process::Stdio::piped());
        cmd.stdin(std::process::Stdio::piped());

        let mut child = cmd.spawn()?;
        let pid = child.id().unwrap_or(0);

        // Handle stdout streaming
        if let Some(tx) = &self.stdout_tx {
            if let Some(stdout) = child.stdout.take() {
                let tx = tx.clone();
                tokio::spawn(async move {
                    use tokio::io::{BufReader, AsyncBufReadExt};
                    let reader = BufReader::new(stdout);
                    let mut lines = reader.lines();
                    while let Ok(Some(line)) = lines.next_line().await {
                        if tx.send(line).is_err() {
                            break;
                        }
                    }
                });
            }
        }

        // Handle stderr streaming
        if let Some(tx) = &self.stderr_tx {
            if let Some(stderr) = child.stderr.take() {
                let tx = tx.clone();
                tokio::spawn(async move {
                    use tokio::io::{BufReader, AsyncBufReadExt};
                    let reader = BufReader::new(stderr);
                    let mut lines = reader.lines();
                    while let Ok(Some(line)) = lines.next_line().await {
                        if tx.send(line).is_err() {
                            break;
                        }
                    }
                });
            }
        }

        *self.child.lock().await = Some(child);

        info!("Spawned compiler process with PID: {}", pid);
        Ok(pid)
    }

    /// Wait for the compiler process to complete and return its exit status
    pub async fn wait(&self) -> Result<std::process::ExitStatus> {
        let mut child_lock = self.child.lock().await;
        if let Some(mut child) = child_lock.take() {
            let status = child.wait().await?;
            info!("Compiler process exited with status: {}", status);
            Ok(status)
        } else {
            Err(anyhow::anyhow!("No running compiler process"))
        }
    }

    /// Kill the compiler process if running
    pub async fn kill(&self) -> Result<()> {
        let mut child_lock = self.child.lock().await;
        if let Some(mut child) = child_lock.take() {
            child.kill().await?;
            info!("Killed compiler process");
        }
        Ok(())
    }

    /// Check if the compiler process is currently running
    pub async fn is_running(&self) -> bool {
        let child_lock = self.child.lock().await;
        child_lock.is_some()
    }

    /// Get the process ID if running
    pub async fn get_pid(&self) -> Option<u32> {
        let child_lock = self.child.lock().await;
        child_lock.as_ref().and_then(|c| c.id())
    }

    /// Get the configuration
    pub fn config(&self) -> &CompilerProcessConfig {
        &self.config
    }

    /// Get a mutable reference to the configuration
    pub fn config_mut(&mut self) -> &mut CompilerProcessConfig {
        &mut self.config
    }
}

/// Manages multiple compiler processes
pub struct CompilerProcessManager {
    processes: Arc<Mutex<HashMap<String, Arc<CompilerProcess>>>>,
}

impl CompilerProcessManager {
    pub fn new() -> Self {
        Self {
            processes: Arc::new(Mutex::new(HashMap::new())),
        }
    }

    pub async fn add_process(&self, name: String, process: CompilerProcess) {
        let mut processes = self.processes.lock().await;
        processes.insert(name, Arc::new(process));
    }

    pub async fn remove_process(&self, name: &str) -> Option<Arc<CompilerProcess>> {
        let mut processes = self.processes.lock().await;
        processes.remove(name)
    }

    pub async fn get_process(&self, name: &str) -> Option<Arc<CompilerProcess>> {
        let processes = self.processes.lock().await;
        processes.get(name).cloned()
    }

    pub async fn kill_all(&self) {
        let mut processes = self.processes.lock().await;
        for (name, process) in processes.drain() {
            let _ = process.kill().await;
            debug!("Killed compiler process: {}", name);
        }
    }

    pub async fn list_processes(&self) -> Vec<String> {
        let processes = self.processes.lock().await;
        processes.keys().cloned().collect()
    }
}

impl Default for CompilerProcessManager {
    fn default() -> Self {
        Self::new()
    }
}