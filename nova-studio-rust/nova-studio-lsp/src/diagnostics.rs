//! Diagnostics handler for NOVA LSP

use tower_lsp::lsp_types::*;
use tower_lsp::Client;

pub struct DiagnosticsHandler;

impl DiagnosticsHandler {
    pub fn new() -> Self {
        Self
    }

    pub async fn check_document(&self, client: &Client, uri: &Url, content: &str) {
        let diagnostics = self.validate_nova(content);

        client.publish_diagnostics(uri.clone(), diagnostics, None).await;
    }

    pub async fn clear_document(&self, client: &Client, uri: &Url) {
        client.publish_diagnostics(uri.clone(), vec![], None).await;
    }

    fn validate_nova(&self, content: &str) -> Vec<Diagnostic> {
        let mut diagnostics = Vec::new();
        let lines: Vec<&str> = content.lines().collect();

        let mut brace_stack: Vec<(usize, char)> = Vec::new();
        let mut in_string = false;
        let mut string_char = '\0';

        for (line_idx, line) in lines.iter().enumerate() {
            // Character-by-character parsing for basic validation
            let mut chars = line.chars().peekable();
            let mut col: u32 = 0;

            while let Some(ch) = chars.next() {
                // Handle string literals
                if !in_string && (ch == '"' || ch == '\'') {
                    in_string = true;
                    string_char = ch;
                } else if in_string && ch == string_char {
                    // Check for escaped quote
                    let mut back_count = 0;
                    for c in line[..col as usize].chars().rev() {
                        if c == '\\' {
                            back_count += 1;
                        } else {
                            break;
                        }
                    }
                    if back_count % 2 == 0 {
                        in_string = false;
                    }
                }

                if in_string {
                    col += ch.len_utf16() as u32;
                    continue;
                }

                // Track braces
                match ch {
                    '{' => brace_stack.push((line_idx, ch)),
                    '}' => {
                        if brace_stack.is_empty() {
                            diagnostics.push(Diagnostic {
                                range: Range {
                                    start: Position { line: line_idx as u32, character: col },
                                    end: Position { line: line_idx as u32, character: col + 1 },
                                },
                                severity: Some(DiagnosticSeverity::ERROR),
                                message: "Unexpected closing brace".to_string(),
                                source: Some("nova-lsp".to_string()),
                                code: Some(NumberOrString::String("unexpected-brace".to_string())),
                                ..Default::default()
                            });
                        } else {
                            brace_stack.pop();
                        }
                    }
                    _ => {}
                }

                col += ch.len_utf16() as u32;
            }
        }

        // Report unclosed braces
        for (brace_line, _) in brace_stack {
            diagnostics.push(Diagnostic {
                range: Range {
                    start: Position { line: brace_line as u32, character: 0 },
                    end: Position { line: brace_line as u32, character: lines.get(brace_line).map(|l| l.len() as u32).unwrap_or(0) },
                },
                severity: Some(DiagnosticSeverity::ERROR),
                message: "Unclosed brace".to_string(),
                source: Some("nova-lsp".to_string()),
                code: Some(NumberOrString::String("unclosed-brace".to_string())),
                ..Default::default()
            });
        }

        // Check for missing mod declaration
        let has_mod = lines.iter().any(|l| l.trim().starts_with("mod "));
        if !has_mod && !content.trim().is_empty() {
            diagnostics.push(Diagnostic {
                range: Range {
                    start: Position { line: 0, character: 0 },
                    end: Position { line: 0, character: 0 },
                },
                severity: Some(DiagnosticSeverity::WARNING),
                message: "Missing mod declaration".to_string(),
                source: Some("nova-lsp".to_string()),
                code: Some(NumberOrString::String("missing-mod".to_string())),
                ..Default::default()
            });
        }

        // Check for invalid content type declarations
        let valid_content_types = ["mod", "fn", "on", "command", "item", "block", "entity", "biome", "dimension", "recipe", "loot_table", "advancement", "structure", "tag", "function", "predicate", "damage_type", "enchantment", "potion", "villager", "particle", "sound", "attribute"];
        for (line_idx, line) in lines.iter().enumerate() {
            let trimmed = line.trim();
            if trimmed.is_empty() || trimmed.starts_with("//") {
                continue;
            }

            // Check if line starts with a content type
            for ct in &valid_content_types {
                if trimmed.starts_with(&format!("{} ", ct)) || trimmed == *ct {
                    // Valid content type declaration
                    break;
                }
            }
        }

        diagnostics
    }
}