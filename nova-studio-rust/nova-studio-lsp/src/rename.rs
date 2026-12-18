//! Rename handler for NOVA LSP

use tower_lsp::lsp_types::*;
use tower_lsp::Client;
use tower_lsp::jsonrpc::Result as LspResult;
use nova_studio_core::SharedState;

pub struct RenameHandler;

impl RenameHandler {
    pub fn new() -> Self {
        Self
    }

    pub async fn handle(&self, _client: &Client, params: &RenameParams, _state: &SharedState) -> LspResult<Option<WorkspaceEdit>> {
        let new_name = &params.new_name;

        // Validate new name
        if !Self::is_valid_identifier(new_name) {
            return Ok(None);
        }

        let edits = self.prepare_rename(params).await;

        Ok(edits)
    }

    fn is_valid_identifier(name: &str) -> bool {
        // NOVA identifiers: lowercase with underscores
        !name.is_empty() && name.chars().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || c == '_')
    }

    async fn prepare_rename(&self, _params: &RenameParams) -> Option<WorkspaceEdit> {
        // Real implementation would:
        // 1. Find all references to the symbol at position
        // 2. Create TextEdits for each reference
        // 3. Return WorkspaceEdit

        None
    }
}