//! References handler for NOVA LSP

use tower_lsp::lsp_types::*;
use tower_lsp::Client;
use tower_lsp::jsonrpc::Result as LspResult;
use nova_studio_core::SharedState;

pub struct ReferencesHandler;

impl ReferencesHandler {
    pub fn new() -> Self {
        Self
    }

    pub async fn handle(&self, _client: &Client, params: &ReferenceParams, _state: &SharedState) -> LspResult<Option<Vec<Location>>> {
        let uri = &params.text_document_position.text_document.uri;
        let position = params.text_document_position.position;

        let references = self.find_references(uri, position).await;

        Ok(references)
    }

    async fn find_references(&self, _uri: &Url, _position: Position) -> Option<Vec<Location>> {
        // Real implementation would:
        // 1. Get word at position
        // 2. Search workspace for all references to that symbol
        // 2. Return Vec<Location>

        None
    }
}