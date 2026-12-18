//! NOVA Language Server

use std::sync::Arc;
use tower_lsp::{LspService, Server};
use tokio::io::{stdin, stdout};
use tracing::info;
use tower_lsp::jsonrpc::Result as LspResult;
use nova_studio_core::{NovaSettings, SharedState};
use crate::document::DocumentManager;
use crate::handlers::NovaHandlers;

#[derive(Debug, Clone)]
pub struct ServerConfig {
    pub project_root: std::path::PathBuf,
    pub settings: NovaSettings,
}

impl Default for ServerConfig {
    fn default() -> Self {
        Self {
            project_root: std::env::current_dir().unwrap_or_default(),
            settings: NovaSettings::default(),
        }
    }
}

pub struct NovaLanguageServer {
    config: ServerConfig,
    state: SharedState,
    documents: Arc<DocumentManager>,
}

impl NovaLanguageServer {
    pub fn new(config: ServerConfig, state: SharedState) -> Self {
        Self {
            config,
            state,
            documents: Arc::new(DocumentManager::new()),
        }
    }

    pub async fn run(&self) -> LspResult<()> {
        info!("Starting NOVA Language Server");

        // Create a loopback channel for server-to-client communication
        let (service, socket) = LspService::new(|client| {
            NovaHandlers::new(client, self.config.clone(), self.state.clone(), self.documents.clone())
        });

        // Use stdin/stdout for stdio transport with ClientSocket as loopback
        let stdin = stdin();
        let stdout = stdout();
        let server = Server::new(stdin, stdout, socket);
        server.serve(service).await;

        Ok(())
    }
}