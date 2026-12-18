//! Document handling for NOVA Language Server

use tower_lsp::lsp_types::*;
use std::collections::HashMap;
use tokio::sync::RwLock;
use std::sync::Arc;

#[derive(Debug, Clone)]
pub struct Document {
    pub uri: Url,
    pub version: i32,
    pub content: String,
    pub language_id: String,
}

#[derive(Debug, Default)]
pub struct DocumentManager {
    documents: Arc<RwLock<HashMap<Url, Document>>>,
}

impl DocumentManager {
    pub fn new() -> Self {
        Self::default()
    }

    pub async fn open(&self, params: DidOpenTextDocumentParams) {
        let doc = Document {
            uri: params.text_document.uri,
            version: params.text_document.version,
            content: params.text_document.text,
            language_id: params.text_document.language_id,
        };
        self.documents.write().await.insert(doc.uri.clone(), doc);
    }

    pub async fn change(&self, params: DidChangeTextDocumentParams) {
        let mut docs = self.documents.write().await;
        if let Some(doc) = docs.get_mut(&params.text_document.uri) {
            doc.version = params.text_document.version;
            for change in params.content_changes {
                // In lsp-types 0.95, TextDocumentContentChangeEvent is a struct
                // Full change: range is None
                // Incremental change: range is Some
                if change.range.is_none() {
                    // Full document change
                    doc.content = change.text;
                } else {
                    // Incremental change
                    if let Some(range) = change.range {
                        let start = range.start.line as usize;
                        let end = range.end.line as usize;
                        let lines: Vec<&str> = doc.content.lines().collect();
                        if start < lines.len() && end <= lines.len() {
                            let mut new_lines: Vec<String> = lines[..start].iter().map(|s| s.to_string()).collect();
                            new_lines.push(change.text);
                            if end < lines.len() {
                                new_lines.extend(lines[end..].iter().map(|s| s.to_string()));
                            }
                            doc.content = new_lines.join("\n");
                        } else {
                            doc.content = change.text;
                        }
                    } else {
                        doc.content = change.text;
                    }
                }
            }
        }
    }

    pub async fn close(&self, params: DidCloseTextDocumentParams) {
        self.documents.write().await.remove(&params.text_document.uri);
    }

    pub async fn get(&self, uri: &Url) -> Option<Document> {
        self.documents.read().await.get(uri).cloned()
    }

    pub async fn get_content(&self, uri: &Url) -> Option<String> {
        self.documents.read().await.get(uri).map(|d| d.content.clone())
    }
}