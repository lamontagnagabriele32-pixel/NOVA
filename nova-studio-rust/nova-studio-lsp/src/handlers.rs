//! NOVA Language Server Handlers

use tower_lsp::lsp_types::*;
use tower_lsp::{Client, LanguageServer};
use std::sync::Arc;
use tracing::info;
use tower_lsp::jsonrpc::Result as LspResult;
use nova_studio_core::SharedState;

use crate::completion::CompletionHandler;
use crate::hover::HoverHandler;
use crate::goto_definition::GotoDefinitionHandler;
use crate::references::ReferencesHandler;
use crate::document_symbols::DocumentSymbolsHandler;
use crate::formatting::FormattingHandler;
use crate::code_actions::CodeActionsHandler;
use crate::rename::RenameHandler;
use crate::semantic_tokens::SemanticTokensHandler;
use crate::diagnostics::DiagnosticsHandler;
use crate::document::DocumentManager;

pub struct NovaHandlers {
    client: Client,
    config: super::ServerConfig,
    state: SharedState,
    documents: Arc<DocumentManager>,

    completion: CompletionHandler,
    hover: HoverHandler,
    goto_definition: GotoDefinitionHandler,
    references: ReferencesHandler,
    document_symbols: DocumentSymbolsHandler,
    formatting: FormattingHandler,
    code_actions: CodeActionsHandler,
    rename: RenameHandler,
    semantic_tokens: SemanticTokensHandler,
    diagnostics: DiagnosticsHandler,
}

impl NovaHandlers {
    pub fn new(
        client: Client,
        config: super::ServerConfig,
        state: SharedState,
        documents: Arc<DocumentManager>,
    ) -> Self {
        Self {
            client,
            config,
            state,
            documents,
            completion: CompletionHandler::new(),
            hover: HoverHandler::new(),
            goto_definition: GotoDefinitionHandler::new(),
            references: ReferencesHandler::new(),
            document_symbols: DocumentSymbolsHandler::new(),
            formatting: FormattingHandler::new(),
            code_actions: CodeActionsHandler::new(),
            rename: RenameHandler::new(),
            semantic_tokens: SemanticTokensHandler::new(),
            diagnostics: DiagnosticsHandler::new(),
        }
    }

    pub async fn get_document(&self, uri: &Url) -> Option<String> {
        self.documents.get_content(uri).await
    }
}

#[tower_lsp::async_trait]
impl LanguageServer for NovaHandlers {
    async fn initialize(&self, _params: InitializeParams) -> LspResult<InitializeResult> {
        info!("Initializing NOVA Language Server");

        Ok(InitializeResult {
            capabilities: ServerCapabilities {
                text_document_sync: Some(TextDocumentSyncCapability::Kind(TextDocumentSyncKind::INCREMENTAL)),
                completion_provider: Some(CompletionOptions {
                    resolve_provider: Some(true),
                    trigger_characters: Some(vec![".".to_string(), ":".to_string(), "@".to_string(), "$".to_string()]),
                    ..Default::default()
                }),
                hover_provider: Some(HoverProviderCapability::Simple(true)),
                definition_provider: Some(OneOf::Left(true)),
                references_provider: Some(OneOf::Left(true)),
                document_symbol_provider: Some(OneOf::Left(true)),
                document_formatting_provider: Some(OneOf::Left(true)),
                document_range_formatting_provider: Some(OneOf::Left(true)),
                code_action_provider: Some(CodeActionProviderCapability::Simple(true)),
                rename_provider: Some(OneOf::Right(RenameOptions {
                    prepare_provider: None,
                    work_done_progress_options: WorkDoneProgressOptions::default(),
                })),
                semantic_tokens_provider: Some(SemanticTokensServerCapabilities::SemanticTokensRegistrationOptions(
                    SemanticTokensRegistrationOptions {
                        text_document_registration_options: TextDocumentRegistrationOptions {
                            document_selector: Some(vec![DocumentFilter {
                                language: Some("nova".to_string()),
                                scheme: Some("file".to_string()),
                                pattern: None,
                            }]),
                        },
                        semantic_tokens_options: SemanticTokensOptions {
                            legend: SemanticTokensLegend {
                                token_types: vec![
                                    SemanticTokenType::NAMESPACE,
                                    SemanticTokenType::TYPE,
                                    SemanticTokenType::CLASS,
                                    SemanticTokenType::ENUM,
                                    SemanticTokenType::INTERFACE,
                                    SemanticTokenType::STRUCT,
                                    SemanticTokenType::TYPE_PARAMETER,
                                    SemanticTokenType::PARAMETER,
                                    SemanticTokenType::VARIABLE,
                                    SemanticTokenType::PROPERTY,
                                    SemanticTokenType::ENUM_MEMBER,
                                    SemanticTokenType::EVENT,
                                    SemanticTokenType::FUNCTION,
                                    SemanticTokenType::METHOD,
                                    SemanticTokenType::MACRO,
                                    SemanticTokenType::KEYWORD,
                                    SemanticTokenType::MODIFIER,
                                    SemanticTokenType::COMMENT,
                                    SemanticTokenType::STRING,
                                    SemanticTokenType::NUMBER,
                                    SemanticTokenType::REGEXP,
                                    SemanticTokenType::OPERATOR,
                                    SemanticTokenType::DECORATOR,
                                ],
                                token_modifiers: vec![
                                    SemanticTokenModifier::DECLARATION,
                                    SemanticTokenModifier::DEFINITION,
                                    SemanticTokenModifier::READONLY,
                                    SemanticTokenModifier::STATIC,
                                    SemanticTokenModifier::DEPRECATED,
                                    SemanticTokenModifier::ABSTRACT,
                                    SemanticTokenModifier::ASYNC,
                                    SemanticTokenModifier::MODIFICATION,
                                    SemanticTokenModifier::DOCUMENTATION,
                                    SemanticTokenModifier::DEFAULT_LIBRARY,
                                ],
                            },
                            range: Some(true),
                            full: Some(SemanticTokensFullOptions::Bool(true)),
                            work_done_progress_options: WorkDoneProgressOptions::default(),
                        },
                        static_registration_options: StaticRegistrationOptions::default(),
                    }
                )),
                ..Default::default()
            },
            server_info: Some(ServerInfo {
                name: "NOVA Language Server".to_string(),
                version: Some(env!("CARGO_PKG_VERSION").to_string()),
            }),
        })
    }

    async fn initialized(&self, _: InitializedParams) {
        info!("NOVA Language Server initialized");
    }

    async fn shutdown(&self) -> LspResult<()> {
        info!("NOVA Language Server shutting down");
        Ok(())
    }

    async fn did_open(&self, params: DidOpenTextDocumentParams) {
        let uri = params.text_document.uri.clone();
        self.documents.open(params).await;
        if let Some(text) = self.documents.get_content(&uri).await {
            self.diagnostics.check_document(&self.client, &uri, &text).await;
        }
    }

    async fn did_change(&self, params: DidChangeTextDocumentParams) {
        let uri = params.text_document.uri.clone();
        self.documents.change(params).await;
        if let Some(text) = self.documents.get_content(&uri).await {
            self.diagnostics.check_document(&self.client, &uri, &text).await;
        }
    }

    async fn did_close(&self, params: DidCloseTextDocumentParams) {
        let uri = params.text_document.uri.clone();
        self.documents.close(params).await;
        self.diagnostics.clear_document(&self.client, &uri).await;
    }

    async fn did_save(&self, params: DidSaveTextDocumentParams) {
        if let Some(text) = params.text {
            self.diagnostics.check_document(&self.client, &params.text_document.uri, &text).await;
        }
    }

    async fn completion(&self, params: CompletionParams) -> LspResult<Option<CompletionResponse>> {
        self.completion.handle(&self.client, &params, &self.state).await
    }

    async fn completion_resolve(&self, params: CompletionItem) -> LspResult<CompletionItem> {
        self.completion.resolve(&self.client, params).await
    }

    async fn hover(&self, params: HoverParams) -> LspResult<Option<Hover>> {
        self.hover.handle(&self.client, &params, &self.state).await
    }

    async fn goto_definition(&self, params: GotoDefinitionParams) -> LspResult<Option<GotoDefinitionResponse>> {
        self.goto_definition.handle(&self.client, &params, &self.state).await
    }

    async fn references(&self, params: ReferenceParams) -> LspResult<Option<Vec<Location>>> {
        self.references.handle(&self.client, &params, &self.state).await
    }

    async fn document_symbol(&self, params: DocumentSymbolParams) -> LspResult<Option<DocumentSymbolResponse>> {
        self.document_symbols.handle(&self.client, &params, &self.state).await
    }

    async fn formatting(&self, params: DocumentFormattingParams) -> LspResult<Option<Vec<TextEdit>>> {
        self.formatting.handle(&self.client, &params, &self.state).await
    }

    async fn range_formatting(&self, params: DocumentRangeFormattingParams) -> LspResult<Option<Vec<TextEdit>>> {
        self.formatting.handle_range(&self.client, &params, &self.state).await
    }

    async fn code_action(&self, params: CodeActionParams) -> LspResult<Option<Vec<CodeActionOrCommand>>> {
        self.code_actions.handle(&self.client, &params, &self.state).await
    }

    async fn rename(&self, params: RenameParams) -> LspResult<Option<WorkspaceEdit>> {
        self.rename.handle(&self.client, &params, &self.state).await
    }

    async fn semantic_tokens_full(&self, params: SemanticTokensParams) -> LspResult<Option<SemanticTokensResult>> {
        self.semantic_tokens.handle_full(&self.client, &params, &self.state).await
    }

    async fn semantic_tokens_range(&self, params: SemanticTokensRangeParams) -> LspResult<Option<SemanticTokensRangeResult>> {
        self.semantic_tokens.handle_range(&self.client, &params, &self.state).await
    }
}