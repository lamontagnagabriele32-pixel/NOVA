//! Completion handler for NOVA LSP

use tower_lsp::lsp_types::*;
use tower_lsp::Client;
use tower_lsp::jsonrpc::Result as LspResult;
use nova_studio_core::SharedState;

pub struct CompletionHandler {
    // Completion items cache
}

impl CompletionHandler {
    pub fn new() -> Self {
        Self {}
    }

    pub async fn handle(&self, _client: &Client, params: &CompletionParams, _state: &SharedState) -> LspResult<Option<CompletionResponse>> {
        let _uri = &params.text_document_position.text_document.uri;
        let _position = params.text_document_position.position;

        // Get document content
        // In real implementation, would fetch from document store

        // Return NOVA-specific completions
        let items = self.get_nova_completions();

        Ok(Some(CompletionResponse::Array(items)))
    }

    pub async fn resolve(&self, _client: &Client, item: CompletionItem) -> LspResult<CompletionItem> {
        Ok(item)
    }

    fn get_nova_completions(&self) -> Vec<CompletionItem> {
        vec![
            CompletionItem {
                label: "mod".to_string(),
                kind: Some(CompletionItemKind::MODULE),
                detail: Some("NOVA mod declaration".to_string()),
                documentation: Some(Documentation::MarkupContent(MarkupContent {
                    kind: MarkupKind::Markdown,
                    value: "Declares a new NOVA mod".to_string(),
                })),
                insert_text: Some("mod ${1:name} {\n    ${0}\n}".to_string()),
                insert_text_format: Some(InsertTextFormat::SNIPPET),
                ..Default::default()
            },
            CompletionItem {
                label: "fn".to_string(),
                kind: Some(CompletionItemKind::FUNCTION),
                detail: Some("NOVA function declaration".to_string()),
                documentation: Some(Documentation::MarkupContent(MarkupContent {
                    kind: MarkupKind::Markdown,
                    value: "Declares a new function".to_string(),
                })),
                insert_text: Some("fn ${1:name}(${2:params}) -> ${3:ReturnType} {\n    ${0}\n}".to_string()),
                insert_text_format: Some(InsertTextFormat::SNIPPET),
                ..Default::default()
            },
            CompletionItem {
                label: "on".to_string(),
                kind: Some(CompletionItemKind::EVENT),
                detail: Some("NOVA event handler".to_string()),
                documentation: Some(Documentation::MarkupContent(MarkupContent {
                    kind: MarkupKind::Markdown,
                    value: "Handles a game event".to_string(),
                })),
                insert_text: Some("on ${1:EventType} {\n    ${0}\n}".to_string()),
                insert_text_format: Some(InsertTextFormat::SNIPPET),
                ..Default::default()
            },
            CompletionItem {
                label: "command".to_string(),
                kind: Some(CompletionItemKind::FUNCTION),
                detail: Some("NOVA command declaration".to_string()),
                documentation: Some(Documentation::MarkupContent(MarkupContent {
                    kind: MarkupKind::Markdown,
                    value: "Declares a new command".to_string(),
                })),
                insert_text: Some("command ${1:name} {\n    description = \"${2:Description}\"\n    permission = \"${3:nova.command.$1}\"\n    executor = { sender, args, label ->\n        ${0}\n        return true\n    }\n}".to_string()),
                insert_text_format: Some(InsertTextFormat::SNIPPET),
                ..Default::default()
            },
            CompletionItem {
                label: "item".to_string(),
                kind: Some(CompletionItemKind::CLASS),
                detail: Some("NOVA custom item".to_string()),
                documentation: Some(Documentation::MarkupContent(MarkupContent {
                    kind: MarkupKind::Markdown,
                    value: "Declares a custom item".to_string(),
                })),
                insert_text: Some("item ${1:name} {\n    display_name = \"${2:Display Name}\"\n    material = ${3:DIAMOND}\n    ${0}\n}".to_string()),
                insert_text_format: Some(InsertTextFormat::SNIPPET),
                ..Default::default()
            },
            CompletionItem {
                label: "block".to_string(),
                kind: Some(CompletionItemKind::CLASS),
                detail: Some("NOVA custom block".to_string()),
                documentation: Some(Documentation::MarkupContent(MarkupContent {
                    kind: MarkupKind::Markdown,
                    value: "Declares a custom block".to_string(),
                })),
                insert_text: Some("block ${1:name} {\n    material = ${2:DIAMOND_BLOCK}\n    hardness = ${3:5.0}\n    ${0}\n}".to_string()),
                insert_text_format: Some(InsertTextFormat::SNIPPET),
                ..Default::default()
            },
            CompletionItem {
                label: "entity".to_string(),
                kind: Some(CompletionItemKind::CLASS),
                detail: Some("NOVA custom entity".to_string()),
                documentation: Some(Documentation::MarkupContent(MarkupContent {
                    kind: MarkupKind::Markdown,
                    value: "Declares a custom entity".to_string(),
                })),
                insert_text: Some("entity ${1:name} {\n    type = ${2:ZOMBIE}\n    health = ${3:20.0}\n    ${0}\n}".to_string()),
                insert_text_format: Some(InsertTextFormat::SNIPPET),
                ..Default::default()
            },
        ]
    }
}