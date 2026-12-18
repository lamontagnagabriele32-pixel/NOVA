//! NOVA Debug Adapter Server

use anyhow::{Context, Result};
use nova_studio_core::installation;
use nova_studio_core::AppState;
use std::sync::Arc;

#[derive(Debug, Clone)]
pub struct DebugAdapterConfig {
    pub host: String,
    pub port: u16,
    pub project_root: std::path::PathBuf,
}

impl Default for DebugAdapterConfig {
    fn default() -> Self {
        Self {
            host: "127.0.0.1".to_string(),
            port: 4711,
            project_root: std::env::current_dir().unwrap_or_default(),
        }
    }
}

/// Serve one client over inherited standard streams. No TCP listener is opened.
/// host and port are retained only for source compatibility with older configurations.
pub struct NovaDebugAdapter {
    config: DebugAdapterConfig,
}

impl NovaDebugAdapter {
    pub fn new(config: DebugAdapterConfig, _state: Arc<AppState>) -> Self {
        Self { config }
    }

    pub async fn run(&self) -> Result<()> {
        let adapter = installation::java(
            &installation::home(),
            &self.config.project_root,
            "dev.nova.devtools.debugger.HostDebugAdapter",
        )?;
        let status = tokio::process::Command::from(adapter)
            .kill_on_drop(true)
            .status()
            .await
            .context("Start the Java host debug adapter with JDK 17")?;
        anyhow::ensure!(status.success(), "Debug adapter failed: {}", status);
        Ok(())
    }
}

pub struct DebugAdapterServer(NovaDebugAdapter);

impl DebugAdapterServer {
    pub fn new(config: DebugAdapterConfig, state: Arc<AppState>) -> Self {
        Self(NovaDebugAdapter::new(config, state))
    }

    pub async fn start(&self) -> Result<()> {
        self.0.run().await
    }
}
