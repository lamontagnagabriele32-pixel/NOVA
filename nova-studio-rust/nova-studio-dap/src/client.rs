//! DAP Client for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use tokio::net::TcpStream;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use anyhow::Result;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use tracing::info;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DapClientConfig {
    pub host: String,
    pub port: u16,
    pub timeout_ms: u64,
}

impl Default for DapClientConfig {
    fn default() -> Self {
        Self {
            host: "127.0.0.1".to_string(),
            port: 4711,
            timeout_ms: 5000,
        }
    }
}

pub struct DapClient {
    config: DapClientConfig,
    stream: Arc<RwLock<Option<TcpStream>>>,
    request_id: Arc<RwLock<i64>>,
    pending_requests: Arc<RwLock<HashMap<i64, tokio::sync::oneshot::Sender<Value>>>>,
}

impl DapClient {
    pub fn new(config: DapClientConfig) -> Self {
        Self {
            config,
            stream: Arc::new(RwLock::new(None)),
            request_id: Arc::new(RwLock::new(1)),
            pending_requests: Arc::new(RwLock::new(HashMap::new())),
        }
    }

    pub async fn connect(&self) -> Result<()> {
        let addr = format!("{}:{}", self.config.host, self.config.port);
        let stream = tokio::time::timeout(
            std::time::Duration::from_millis(self.config.timeout_ms),
            TcpStream::connect(&addr),
        ).await??;

        *self.stream.write() = Some(stream);
        info!("Connected to DAP server at {}", addr);

        // Start reading responses
        self.start_reader().await;

        Ok(())
    }

    async fn start_reader(&self) {
        let stream = self.stream.clone();
        let _pending = self.pending_requests.clone();

        tokio::spawn(async move {
            let _buf = vec![0u8; 4096];
            loop {
                // Check if stream exists without holding guard across await
                let has_stream = {
                    let stream_guard = stream.read();
                    stream_guard.is_some()
                };

                if has_stream {
                    // Note: We can't easily read from a shared stream without proper framing
                    // This is a simplified implementation
                    tokio::time::sleep(std::time::Duration::from_millis(100)).await;
                } else {
                    break;
                }
            }
        });
    }

    pub async fn send_request(&self, command: &str, arguments: Value) -> Result<Value> {
        let id = {
            let mut id_guard = self.request_id.write();
            let id = *id_guard;
            *id_guard += 1;
            id
        };

        let request = DapRequest {
            seq: id,
            type_: "request".to_string(),
            command: command.to_string(),
            arguments: Some(arguments),
        };

        let (tx, rx) = tokio::sync::oneshot::channel();
        self.pending_requests.write().insert(id, tx);

        self.write_request(&request).await?;

        match tokio::time::timeout(
            std::time::Duration::from_millis(self.config.timeout_ms),
            rx,
        ).await {
            Ok(Ok(response)) => Ok(response),
            Ok(Err(_)) => anyhow::bail!("Response channel closed"),
            Err(_) => anyhow::bail!("Request timeout"),
        }
    }

    async fn write_request(&self, request: &DapRequest) -> Result<()> {
        let json = serde_json::to_string(request)?;
        let content = format!("Content-Length: {}\r\n\r\n{}", json.len(), json);

        let mut stream_guard = self.stream.write();
        if let Some(stream) = stream_guard.as_mut() {
            stream.write_all(content.as_bytes()).await?;
            stream.flush().await?;
        } else {
            anyhow::bail!("Not connected to DAP server");
        }

        Ok(())
    }

    pub async fn disconnect(&self) -> Result<()> {
        let _ = self.send_request("disconnect", serde_json::json!({})).await;

        let mut stream_guard = self.stream.write();
        if let Some(mut stream) = stream_guard.take() {
            stream.shutdown().await?;
        }

        Ok(())
    }

    // Debug session management
    pub async fn initialize(&self, client_name: &str, client_version: &str) -> Result<Value> {
        self.send_request("initialize", serde_json::json!({
            "clientName": client_name,
            "clientVersion": client_version,
            "adapterID": "nova",
            "pathFormat": "path",
            "linesStartAt1": true,
            "columnsStartAt1": true,
            "supportsVariableType": true,
            "supportsVariablePaging": true,
            "supportsRunInTerminalRequest": true,
            "supportsMemoryReferences": true,
            "supportsProgressReporting": true,
            "supportsInvalidatedEvent": true,
            "supportsMemoryEvent": true,
            "supportsArgsCanBeInterpretedByShell": true,
            "supportsStartDebuggingRequest": true,
        })).await
    }

    pub async fn launch(&self, program: &str, args: Vec<String>, cwd: &str) -> Result<Value> {
        self.send_request("launch", serde_json::json!({
            "program": program,
            "args": args,
            "cwd": cwd,
            "stopOnEntry": false,
        })).await
    }

    pub async fn attach(&self, process_id: u32) -> Result<Value> {
        self.send_request("attach", serde_json::json!({
            "processId": process_id,
        })).await
    }

    pub async fn set_breakpoints(&self, source_path: &str, breakpoints: Vec<SourceBreakpoint>) -> Result<Value> {
        self.send_request("setBreakpoints", serde_json::json!({
            "source": { "path": source_path },
            "breakpoints": breakpoints,
        })).await
    }

    pub async fn set_function_breakpoints(&self, breakpoints: Vec<FunctionBreakpoint>) -> Result<Value> {
        self.send_request("setFunctionBreakpoints", serde_json::json!({
            "breakpoints": breakpoints,
        })).await
    }

    pub async fn configuration_done(&self) -> Result<Value> {
        self.send_request("configurationDone", serde_json::json!({})).await
    }

    pub async fn continue_execution(&self, thread_id: i64) -> Result<Value> {
        self.send_request("continue", serde_json::json!({
            "threadId": thread_id,
        })).await
    }

    pub async fn pause(&self, thread_id: i64) -> Result<Value> {
        self.send_request("pause", serde_json::json!({
            "threadId": thread_id,
        })).await
    }

    pub async fn step_over(&self, thread_id: i64) -> Result<Value> {
        self.send_request("next", serde_json::json!({
            "threadId": thread_id,
        })).await
    }

    pub async fn step_into(&self, thread_id: i64) -> Result<Value> {
        self.send_request("stepIn", serde_json::json!({
            "threadId": thread_id,
        })).await
    }

    pub async fn step_out(&self, thread_id: i64) -> Result<Value> {
        self.send_request("stepOut", serde_json::json!({
            "threadId": thread_id,
        })).await
    }

    pub async fn get_threads(&self) -> Result<Value> {
        self.send_request("threads", serde_json::json!({})).await
    }

    pub async fn get_stack_trace(&self, thread_id: i64, start_frame: i64, levels: i64) -> Result<Value> {
        self.send_request("stackTrace", serde_json::json!({
            "threadId": thread_id,
            "startFrame": start_frame,
            "levels": levels,
        })).await
    }

    pub async fn get_scopes(&self, frame_id: i64) -> Result<Value> {
        self.send_request("scopes", serde_json::json!({
            "frameId": frame_id,
        })).await
    }

    pub async fn get_variables(&self, variables_reference: i64) -> Result<Value> {
        self.send_request("variables", serde_json::json!({
            "variablesReference": variables_reference,
        })).await
    }

    pub async fn evaluate(&self, expression: &str, frame_id: Option<i64>, context: Option<&str>) -> Result<Value> {
        let mut args = serde_json::json!({
            "expression": expression,
        });

        if let Some(frame_id) = frame_id {
            args["frameId"] = serde_json::json!(frame_id);
        }

        if let Some(context) = context {
            args["context"] = serde_json::json!(context);
        }

        self.send_request("evaluate", args).await
    }

    pub async fn set_variable(&self, variables_reference: i64, name: &str, value: &str) -> Result<Value> {
        self.send_request("setVariable", serde_json::json!({
            "variablesReference": variables_reference,
            "name": name,
            "value": value,
        })).await
    }

    pub async fn disconnect_session(&self, terminate_debuggee: bool) -> Result<Value> {
        self.send_request("disconnect", serde_json::json!({
            "terminateDebuggee": terminate_debuggee,
        })).await
    }
}

#[derive(Debug, Serialize, Deserialize)]
struct DapRequest {
    seq: i64,
    #[serde(rename = "type")]
    type_: String,
    command: String,
    arguments: Option<Value>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SourceBreakpoint {
    pub line: i64,
    pub condition: Option<String>,
    pub hit_condition: Option<String>,
    pub log_message: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FunctionBreakpoint {
    pub name: String,
    pub condition: Option<String>,
    pub hit_condition: Option<String>,
}