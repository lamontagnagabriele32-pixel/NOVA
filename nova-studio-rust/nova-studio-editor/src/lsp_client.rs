//! LSP (Language Server Protocol) client for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use std::process::Stdio;
use std::io::{BufRead, Write};
use tokio::io::{AsyncBufReadExt, AsyncReadExt, AsyncWriteExt, BufReader};
use tokio::sync::{mpsc, Mutex, RwLock};
use tokio::process::Command as TokioCommand;
use lsp_types::*;
use serde_json::{json, Value};
use tracing::{debug, error, info, warn};
use anyhow::{Result, Context};

pub struct LspClient {
    server_config: LspServerConfig,
    process: Arc<Mutex<Option<tokio::process::Child>>>,
    stdin: Arc<Mutex<Option<tokio::process::ChildStdin>>>,
    request_id: Arc<Mutex<u64>>,
    pending_requests: Arc<RwLock<HashMap<u64, mpsc::UnboundedSender<Value>>>>,
    notification_tx: mpsc::UnboundedSender<Value>,
    notification_rx: Arc<Mutex<mpsc::UnboundedReceiver<Value>>>,
    initialized: Arc<RwLock<bool>>,
    shutdown_tx: Option<mpsc::UnboundedSender<()>>,
}

#[derive(Clone, Debug)]
pub struct LspServerConfig {
    pub name: String,
    pub command: String,
    pub args: Vec<String>,
    pub env: HashMap<String, String>,
    pub root_uri: Option<Url>,
    pub capabilities: Option<ServerCapabilities>,
    pub initialization_options: Option<Value>,
}

impl Default for LspServerConfig {
    fn default() -> Self {
        Self {
            name: "nova-language-server".to_string(),
            command: "java".to_string(),
            args: vec![
                "-jar".to_string(),
                "nova-language-server.jar".to_string(),
            ],
            env: HashMap::new(),
            root_uri: None,
            capabilities: None,
            initialization_options: None,
        }
    }
}

pub struct LspClientBuilder {
    config: LspServerConfig,
}

impl LspClientBuilder {
    pub fn new(config: LspServerConfig) -> Self {
        Self { config }
    }

    pub fn command(mut self, command: String) -> Self {
        self.config.command = command;
        self
    }

    pub fn args(mut self, args: Vec<String>) -> Self {
        self.config.args = args;
        self
    }

    pub fn env(mut self, env: HashMap<String, String>) -> Self {
        self.config.env = env;
        self
    }

    pub fn root_uri(mut self, root_uri: Url) -> Self {
        self.config.root_uri = Some(root_uri);
        self
    }

    pub fn initialization_options(mut self, options: Value) -> Self {
        self.config.initialization_options = Some(options);
        self
    }

    pub async fn spawn(self) -> Result<LspClient> {
        let mut client = LspClient::new(self.config);
        client.start().await?;
        Ok(client)
    }
}

impl LspClient {
    pub fn new(config: LspServerConfig) -> Self {
        let (notification_tx, notification_rx) = mpsc::unbounded_channel();
        Self {
            server_config: config,
            process: Arc::new(Mutex::new(None)),
            stdin: Arc::new(Mutex::new(None)),
            request_id: Arc::new(Mutex::new(1)),
            pending_requests: Arc::new(RwLock::new(HashMap::new())),
            notification_tx,
            notification_rx: Arc::new(Mutex::new(notification_rx)),
            initialized: Arc::new(RwLock::new(false)),
            shutdown_tx: None,
        }
    }

    pub async fn start(&mut self) -> Result<()> {
        info!("Starting LSP server: {}", self.server_config.name);

        let mut cmd = TokioCommand::new(&self.server_config.command);
        cmd.args(&self.server_config.args)
            .stdin(Stdio::piped())
            .stdout(Stdio::piped())
            .stderr(Stdio::piped());

        for (key, value) in &self.server_config.env {
            cmd.env(key, value);
        }

        let mut child = cmd.spawn()
            .context("Failed to spawn LSP server process")?;

        let stdin = child.stdin.take()
            .context("Failed to get stdin")?;
        let stdout = child.stdout.take()
            .context("Failed to get stdout")?;
        let stderr = child.stderr.take()
            .context("Failed to get stderr")?;

        // Store stdin for sending messages
        *self.stdin.lock().await = Some(stdin);

        // Stderr logging task
        tokio::spawn(async move {
            let mut reader = BufReader::new(stderr);
            let mut line = String::new();
            loop {
                line.clear();
                match reader.read_line(&mut line).await {
                    Ok(0) => break, // EOF
                    Ok(_) => {
                        debug!("[LSP stderr] {}", line.trim());
                    }
                    Err(e) => {
                        error!("Error reading LSP stderr: {}", e);
                        break;
                    }
                }
            }
        });

        // Response reader task - properly parse JSON-RPC messages
        let pending_requests = Arc::clone(&self.pending_requests);
        let notification_tx = self.notification_tx.clone();
        let mut reader = BufReader::new(stdout);

        tokio::spawn(async move {
            let mut headers: HashMap<String, String> = HashMap::new();
            let mut content_length = 0;
            let mut line = String::new();

            loop {
                line.clear();
                match reader.read_line(&mut line).await {
                    Ok(0) => {
                        debug!("LSP stdout EOF");
                        break; // EOF
                    }
                    Ok(_) => {
                        let line = line.trim_end_matches('\n').trim_end_matches('\r');

                        if line.is_empty() {
                            if content_length > 0 {
                                // Read content body
                                let mut buffer = vec![0u8; content_length];
                                if let Err(e) = reader.read_exact(&mut buffer).await {
                                    error!("Error reading LSP message body: {}", e);
                                    break;
                                }

                                let content_str = String::from_utf8_lossy(&buffer);
                                debug!("[LSP message] {}", content_str);

                                // Parse JSON-RPC message
                                if let Ok(json_value) = serde_json::from_str::<Value>(&content_str) {
                                    // Check if it's a response (has id) or notification (no id)
                                    if json_value.get("id").is_some() {
                                        // Response to a request
                                        if let Some(id) = json_value.get("id").and_then(|v| v.as_u64()) {
                                            let mut pending = pending_requests.write().await;
                                            if let Some(tx) = pending.remove(&id) {
                                                let _ = tx.send(json_value);
                                            }
                                        }
                                    } else {
                                        // Notification
                                        if let Err(e) = notification_tx.send(json_value) {
                                            warn!("Failed to send notification: {}", e);
                                        }
                                    }
                                }

                                content_length = 0;
                                headers.clear();
                            }
                            continue;
                        }

                        if let Some(colon_pos) = line.find(':') {
                            let header_name = line[..colon_pos].trim().to_string();
                            let header_value = line[colon_pos + 1..].trim().to_string();
                            headers.insert(header_name.clone(), header_value.clone());

                            if header_name.eq_ignore_ascii_case("Content-Length") {
                                content_length = header_value.parse().unwrap_or(0);
                            }
                        }
                    }
                    Err(e) => {
                        error!("Error reading LSP stdout: {}", e);
                        break;
                    }
                }
            }
        });

        {
            let mut process_guard = self.process.lock().await;
            *process_guard = Some(child);
        }

        // Send initialize request
        self.initialize().await?;

        Ok(())
    }

    async fn initialize(&mut self) -> Result<()> {
        let params = InitializeParams {
            process_id: Some(std::process::id()),
            root_uri: self.server_config.root_uri.clone(),
            root_path: None,
            initialization_options: self.server_config.initialization_options.clone(),
            capabilities: ClientCapabilities::default(),
            trace: Some(TraceValue::Off),
            workspace_folders: None,
            client_info: Some(ClientInfo {
                name: "NOVA Studio".to_string(),
                version: Some(env!("CARGO_PKG_VERSION").to_string()),
            }),
            locale: None,
            work_done_progress_params: WorkDoneProgressParams::default(),
            ..Default::default()
        };

        let response: InitializeResult = self.request("initialize", params).await?;

        // Send initialized notification
        self.notify("initialized", ()).await?;

        *self.initialized.write().await = true;

        info!("LSP server initialized: {:?}", response.capabilities);

        Ok(())
    }

    pub async fn request<P: serde::Serialize, R: serde::de::DeserializeOwned>(
        &self,
        method: &str,
        params: P,
    ) -> Result<R> {
        if !*self.initialized.read().await && method != "initialize" {
            return Err(anyhow::anyhow!("LSP client not initialized"));
        }

        let id = {
            let mut id = self.request_id.lock().await;
            *id += 1;
            *id
        };

        let (tx, mut rx) = mpsc::unbounded_channel();
        self.pending_requests.write().await.insert(id, tx);

        let request = json!({
            "jsonrpc": "2.0",
            "id": id,
            "method": method,
            "params": params,
        });

        self.send_message(&request).await?;

        // Wait for response
        let response = rx.recv().await
            .ok_or_else(|| anyhow::anyhow!("Request channel closed"))?;

        self.pending_requests.write().await.remove(&id);

        if let Some(error) = response.get("error") {
            return Err(anyhow::anyhow!("LSP error: {}", error));
        }

        let result = response.get("result")
            .ok_or_else(|| anyhow::anyhow!("No result in response"))?;

        serde_json::from_value(result.clone())
            .context("Failed to deserialize LSP response")
    }

    pub async fn notify<P: serde::Serialize>(&self, method: &str, params: P) -> Result<()> {
        let notification = json!({
            "jsonrpc": "2.0",
            "method": method,
            "params": params,
        });

        self.send_message(&notification).await?;
        Ok(())
    }

    async fn send_message(&self, message: &Value) -> Result<()> {
        let content = serde_json::to_string(message)?;
        let header = format!("Content-Length: {}\r\n\r\n", content.len());
        let full_message = format!("{}{}", header, content);

        let mut stdin_guard = self.stdin.lock().await;
        if let Some(stdin) = stdin_guard.as_mut() {
            stdin.write_all(full_message.as_bytes()).await?;
            stdin.flush().await?;
        } else {
            return Err(anyhow::anyhow!("LSP stdin not available"));
        }

        Ok(())
    }

    // Document synchronization
    pub async fn did_open(&self, params: DidOpenTextDocumentParams) -> Result<()> {
        self.notify("textDocument/didOpen", params).await
    }

    pub async fn did_change(&self, params: DidChangeTextDocumentParams) -> Result<()> {
        self.notify("textDocument/didChange", params).await
    }

    pub async fn did_save(&self, params: DidSaveTextDocumentParams) -> Result<()> {
        self.notify("textDocument/didSave", params).await
    }

    pub async fn did_close(&self, params: DidCloseTextDocumentParams) -> Result<()> {
        self.notify("textDocument/didClose", params).await
    }

    // Completion
    pub async fn completion(&self, params: CompletionParams) -> Result<Option<CompletionResponse>> {
        self.request("textDocument/completion", params).await
    }

    pub async fn completion_resolve(&self, params: CompletionItem) -> Result<CompletionItem> {
        self.request("textDocument/completion/resolve", params).await
    }

    // Hover
    pub async fn hover(&self, params: HoverParams) -> Result<Option<Hover>> {
        self.request("textDocument/hover", params).await
    }

    // Go to definition
    pub async fn goto_definition(&self, params: GotoDefinitionParams) -> Result<Option<GotoDefinitionResponse>> {
        self.request("textDocument/definition", params).await
    }

    // References
    pub async fn references(&self, params: ReferenceParams) -> Result<Option<Vec<Location>>> {
        self.request("textDocument/references", params).await
    }

    // Document symbols
    pub async fn document_symbols(&self, params: DocumentSymbolParams) -> Result<Option<Vec<DocumentSymbol>>> {
        self.request("textDocument/documentSymbol", params).await
    }

    // Workspace symbols
    pub async fn workspace_symbols(&self, params: WorkspaceSymbolParams) -> Result<Option<Vec<SymbolInformation>>> {
        self.request("workspace/symbol", params).await
    }

    // Code actions
    pub async fn code_action(&self, params: CodeActionParams) -> Result<Option<Vec<CodeActionOrCommand>>> {
        self.request("textDocument/codeAction", params).await
    }

    // Formatting
    pub async fn formatting(&self, params: DocumentFormattingParams) -> Result<Option<Vec<TextEdit>>> {
        self.request("textDocument/formatting", params).await
    }

    pub async fn range_formatting(&self, params: DocumentRangeFormattingParams) -> Result<Option<Vec<TextEdit>>> {
        self.request("textDocument/rangeFormatting", params).await
    }

    // Rename
    pub async fn rename(&self, params: RenameParams) -> Result<Option<WorkspaceEdit>> {
        self.request("textDocument/rename", params).await
    }

    // Diagnostics
    pub async fn diagnostics(&self, params: DocumentDiagnosticParams) -> Result<DocumentDiagnosticReport> {
        self.request("textDocument/diagnostic", params).await
    }

    // Shutdown
    pub async fn shutdown(&self) -> Result<()> {
        info!("Shutting down LSP server");

        let _: Value = self.request("shutdown", ()).await?;
        self.notify("exit", ()).await?;

        // Kill process using interior mutability
        let mut process_guard = self.process.lock().await;
        if let Some(mut child) = process_guard.take() {
            let _ = child.kill().await;
        }

        Ok(())
    }

    pub fn is_initialized(&self) -> bool {
        // Can't use async in sync fn, would need a different approach
        false
    }

    /// Try to receive the next notification from the LSP server
    pub async fn try_recv_notification(&self) -> Option<Value> {
        let mut rx = self.notification_rx.lock().await;
        rx.try_recv().ok()
    }
}

impl Drop for LspClient {
    fn drop(&mut self) {
        // Try to kill process - use try_lock to avoid blocking in Drop
        if let Ok(mut process_guard) = self.process.try_lock() {
            if let Some(mut child) = process_guard.take() {
                let _ = child.start_kill();
            }
        }
    }
}

/// Manager for multiple LSP clients
pub struct LspManager {
    clients: Arc<RwLock<HashMap<String, Arc<LspClient>>>>,
    default_client: Arc<RwLock<Option<String>>>,
}

impl LspManager {
    pub fn new() -> Self {
        Self {
            clients: Arc::new(RwLock::new(HashMap::new())),
            default_client: Arc::new(RwLock::new(None)),
        }
    }

    pub async fn add_client(&self, name: String, client: LspClient) {
        let mut clients = self.clients.write().await;
        let is_first = clients.is_empty();
        clients.insert(name.clone(), Arc::new(client));

        if is_first {
            *self.default_client.write().await = Some(name);
        }
    }

    pub async fn remove_client(&self, name: &str) {
        let mut clients = self.clients.write().await;
        clients.remove(name);

        let mut default = self.default_client.write().await;
        if default.as_deref() == Some(name) {
            *default = clients.keys().next().cloned();
        }
    }

    pub async fn get_client(&self, name: &str) -> Option<Arc<LspClient>> {
        self.clients.read().await.get(name).cloned()
    }

    pub async fn default_client(&self) -> Option<Arc<LspClient>> {
        let default = self.default_client.read().await;
        if let Some(name) = default.as_ref() {
            self.get_client(name).await
        } else {
            None
        }
    }

    pub async fn shutdown_all(&self) {
        let mut clients = self.clients.write().await;
        for (_, client) in clients.drain() {
            let _ = client.shutdown().await;
            // The Drop impl will handle process cleanup
        }
    }
}

impl Default for LspManager {
    fn default() -> Self {
        Self::new()
    }
}