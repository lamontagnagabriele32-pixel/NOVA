//! NOVA Studio Editor Library
//! Provides syntax highlighting, LSP integration, and editor components

pub mod syntax_highlighting;
pub mod lsp_client;
pub mod code_completion;
pub mod diagnostics;
pub mod hover;
pub mod goto_definition;
pub mod document_symbols;
pub mod formatting;

pub use syntax_highlighting::{SyntaxHighlighter, HighlightTheme, NOVA_SYNTAX};
pub use lsp_client::{LspClient, LspClientBuilder, LspServerConfig, LspManager};
pub use code_completion::{CompletionManager, CompletionItem, CompletionKind};
pub use diagnostics::{DiagnosticsManager, Diagnostic, DiagnosticSeverity};
pub use hover::{HoverManager, HoverContent};
pub use goto_definition::{GotoDefinitionManager, Location};
pub use document_symbols::{DocumentSymbolsManager, DocumentSymbol};
pub use formatting::{FormattingManager, FormatOptions};