//! Live patch server for NOVA Studio

use std::collections::HashMap;
use std::net::SocketAddr;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::Duration;
use parking_lot::RwLock;
use serde::{Deserialize, Serialize};
use tokio::sync::mpsc;
use tokio::net::{TcpListener, TcpStream};
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tracing::{error, info, warn};
use anyhow::{Result, Context};
use uuid::Uuid;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LivePatchConfig {
    pub enabled: bool,
    pub bind_address: SocketAddr,
    pub max_connections: usize,
    pub patch_timeout: Duration,
    pub auto_reload: bool,
}

impl Default for LivePatchConfig {
    fn default() -> Self {
        Self {
            enabled: true,
            bind_address: "127.0.0.1:4712".parse().unwrap(),
            max_connections: 10,
            patch_timeout: Duration::from_secs(30),
            auto_reload: true,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PatchStatus {
    pub patch_id: String,
    pub mod_id: String,
    pub status: PatchState,
    pub timestamp: std::time::SystemTime,
    pub changes: Vec<PatchChange>,
    pub error: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum PatchState {
    Pending,
    Applying,
    Applied,
    Failed,
    RolledBack,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PatchChange {
    pub file: PathBuf,
    pub change_type: ChangeType,
    pub old_hash: Option<String>,
    pub new_hash: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ChangeType {
    Created,
    Modified,
    Deleted,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(tag = "type")]
pub enum PatchMessage {
    Connect { client_id: String, version: String },
    Disconnect { client_id: String },
    PatchRequest { patch_id: String, mod_id: String, changes: Vec<PatchChange> },
    PatchResponse { patch_id: String, success: bool, error: Option<String> },
    ReloadRequest { mod_id: String },
    ReloadResponse { mod_id: String, success: bool, error: Option<String> },
    Heartbeat { client_id: String },
    Error { message: String },
}

pub struct LivePatchServer {
    config: LivePatchConfig,
    listener: Option<TcpListener>,
    clients: Arc<RwLock<HashMap<String, ClientInfo>>>,
    patches: Arc<RwLock<HashMap<String, PatchStatus>>>,
    shutdown_tx: Option<mpsc::UnboundedSender<()>>,
}

#[derive(Debug, Clone)]
struct ClientInfo {
    id: String,
    addr: SocketAddr,
    connected_at: std::time::SystemTime,
    last_heartbeat: std::time::SystemTime,
    version: String,
}

impl LivePatchServer {
    pub fn new(config: LivePatchConfig) -> Self {
        Self {
            config,
            listener: None,
            clients: Arc::new(RwLock::new(HashMap::new())),
            patches: Arc::new(RwLock::new(HashMap::new())),
            shutdown_tx: None,
        }
    }

    pub async fn start(&mut self) -> Result<()> {
        if !self.config.enabled {
            info!("Live patch server disabled");
            return Ok(());
        }

        let listener = TcpListener::bind(self.config.bind_address).await
            .context("Failed to bind live patch server")?;

        info!("Live patch server listening on {}", self.config.bind_address);

        self.listener = Some(listener);

        // Start accepting connections - take ownership of listener
        let listener = self.listener.take().unwrap();
        let clients = Arc::clone(&self.clients);
        let patches = Arc::clone(&self.patches);
        let config = self.config.clone();
        let (shutdown_tx, mut shutdown_rx) = mpsc::unbounded_channel();
        self.shutdown_tx = Some(shutdown_tx);

        tokio::spawn(async move {
            loop {
                tokio::select! {
                    _ = shutdown_rx.recv() => {
                        info!("Live patch server shutting down");
                        break;
                    }
                    result = listener.accept() => {
                        match result {
                            Ok((stream, addr)) => {
                                let clients = Arc::clone(&clients);
                                let patches = Arc::clone(&patches);
                                let config = config.clone();

                                tokio::spawn(async move {
                                    if let Err(e) = Self::handle_client(stream, addr, clients, patches, config).await {
                                        error!("Client handler error: {}", e);
                                    }
                                });
                            }
                            Err(e) => {
                                error!("Failed to accept connection: {}", e);
                            }
                        }
                    }
                }
            }
        });

        // Start heartbeat monitor
        let clients = Arc::clone(&self.clients);
        tokio::spawn(async move {
            let mut interval = tokio::time::interval(Duration::from_secs(10));
            loop {
                interval.tick().await;
                Self::check_heartbeats(&clients).await;
            }
        });

        Ok(())
    }

    pub async fn stop(&mut self) -> Result<()> {
        if let Some(tx) = self.shutdown_tx.take() {
            let _ = tx.send(());
        }

        // Close all client connections
        let clients = self.clients.read();
        for _client in clients.values() {
            // Would send disconnect message
        }

        info!("Live patch server stopped");
        Ok(())
    }

    async fn handle_client(
        mut stream: TcpStream,
        addr: SocketAddr,
        clients: Arc<RwLock<HashMap<String, ClientInfo>>>,
        patches: Arc<RwLock<HashMap<String, PatchStatus>>>,
        _config: LivePatchConfig,
    ) -> Result<()> {
        let client_id = Uuid::new_v4().to_string();
        info!("New live patch client connected: {} ({})", client_id, addr);

        // Register client
        {
            let mut clients = clients.write();
            clients.insert(client_id.clone(), ClientInfo {
                id: client_id.clone(),
                addr,
                connected_at: std::time::SystemTime::now(),
                last_heartbeat: std::time::SystemTime::now(),
                version: "unknown".to_string(),
            });
        }

        let mut buffer = vec![0u8; 4096];

        loop {
            let n = match stream.read(&mut buffer).await {
                Ok(0) => break, // Connection closed
                Ok(n) => n,
                Err(e) => {
                    error!("Read error from {}: {}", addr, e);
                    break;
                }
            };

            let data = &buffer[..n];
            let message: PatchMessage = match serde_json::from_slice(data) {
                Ok(msg) => msg,
                Err(e) => {
                    error!("Failed to parse message from {}: {}", addr, e);
                    continue;
                }
            };

            Self::process_message(message, &client_id, &mut stream, &clients, &patches).await?;
        }

        // Cleanup
        {
            let mut clients = clients.write();
            clients.remove(&client_id);
        }

        info!("Live patch client disconnected: {} ({})", client_id, addr);
        Ok(())
    }

    async fn process_message(
        message: PatchMessage,
        client_id: &str,
        stream: &mut TcpStream,
        clients: &Arc<RwLock<HashMap<String, ClientInfo>>>,
        patches: &Arc<RwLock<HashMap<String, PatchStatus>>>,
    ) -> Result<()> {
        match message {
            PatchMessage::Connect { client_id: _, version } => {
                // Update client version
                {
                    let mut clients_guard = clients.write();
                    if let Some(client) = clients_guard.get_mut(client_id) {
                        client.version = version;
                    }
                } // Drop guard before await

                // Send acknowledgment
                let response = PatchMessage::Connect { client_id: client_id.to_string(), version: "1.0".to_string() };
                Self::send_message(stream, &response).await?;
            }

            PatchMessage::Disconnect { client_id: _ } => {
                // Client requested disconnect
                return Err(anyhow::anyhow!("Client requested disconnect"));
            }

            PatchMessage::PatchRequest { patch_id, mod_id, changes } => {
                info!("Received patch request {} for mod {}", patch_id, mod_id);

                let status = PatchStatus {
                    patch_id: patch_id.clone(),
                    mod_id: mod_id.clone(),
                    status: PatchState::Applying,
                    timestamp: std::time::SystemTime::now(),
                    changes: changes.clone(),
                    error: None,
                };

                {
                    let mut patches_guard = patches.write();
                    patches_guard.insert(patch_id.clone(), status);
                } // Drop guard

                // Apply patch (in real implementation, would apply to running server)
                // For now, simulate success
                let success = true;
                let error = None;

                let status = PatchStatus {
                    patch_id: patch_id.clone(),
                    mod_id: mod_id.clone(),
                    status: if success { PatchState::Applied } else { PatchState::Failed },
                    timestamp: std::time::SystemTime::now(),
                    changes,
                    error: error.clone(),
                };

                {
                    let mut patches_guard = patches.write();
                    patches_guard.insert(patch_id.clone(), status.clone());
                } // Drop guard before await

                let response = PatchMessage::PatchResponse {
                    patch_id,
                    success,
                    error,
                };
                Self::send_message(stream, &response).await?;
            }

            PatchMessage::ReloadRequest { mod_id } => {
                info!("Received reload request for mod: {}", mod_id);

                // In real implementation, would trigger mod reload
                let success = true;
                let error = None;

                let response = PatchMessage::ReloadResponse {
                    mod_id,
                    success,
                    error,
                };
                Self::send_message(stream, &response).await?;
            }

            PatchMessage::Heartbeat { client_id: _ } => {
                // Update heartbeat
                let mut clients = clients.write();
                if let Some(client) = clients.get_mut(client_id) {
                    client.last_heartbeat = std::time::SystemTime::now();
                }
            }

            PatchMessage::Error { message } => {
                error!("Client error: {}", message);
            }

            _ => {}
        }

        Ok(())
    }

    async fn send_message(stream: &mut TcpStream, message: &PatchMessage) -> Result<()> {
        let data = serde_json::to_vec(message)?;
        stream.write_all(&data).await?;
        stream.flush().await?;
        Ok(())
    }

    async fn check_heartbeats(clients: &Arc<RwLock<HashMap<String, ClientInfo>>>) {
        let mut clients = clients.write();
        let now = std::time::SystemTime::now();
        let timeout = Duration::from_secs(30);

        clients.retain(|id, client| {
            if now.duration_since(client.last_heartbeat).unwrap_or(Duration::MAX) > timeout {
                warn!("Client {} heartbeat timeout, disconnecting", id);
                false
            } else {
                true
            }
        });
    }

    pub fn get_connected_clients(&self) -> Vec<ClientInfo> {
        self.clients.read().values().cloned().collect()
    }

    pub fn get_patch_status(&self, patch_id: &str) -> Option<PatchStatus> {
        self.patches.read().get(patch_id).cloned()
    }

    pub fn get_all_patches(&self) -> Vec<PatchStatus> {
        self.patches.read().values().cloned().collect()
    }

    pub fn config(&self) -> &LivePatchConfig {
        &self.config
    }
}

impl Default for LivePatchServer {
    fn default() -> Self {
        Self::new(LivePatchConfig::default())
    }
}