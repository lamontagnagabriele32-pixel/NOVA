//! NOVA Language Server Protocol Implementation

pub mod server;
pub mod handlers;
pub mod diagnostics;
pub mod completion;
pub mod hover;
pub mod goto_definition;
pub mod references;
pub mod document_symbols;
pub mod formatting;
pub mod code_actions;
pub mod rename;
pub mod semantic_tokens;
pub mod document;

pub use server::{NovaLanguageServer, ServerConfig};
pub use handlers::NovaHandlers;