//! Document symbols provider for NOVA Studio

use lsp_types::*;
use std::collections::HashMap;

pub struct DocumentSymbolsManager {
    pub symbols_cache: HashMap<String, Vec<DocumentSymbol>>,
}

#[derive(Debug, Clone)]
pub struct DocumentSymbol {
    pub name: String,
    pub detail: Option<String>,
    pub kind: SymbolKind,
    pub tags: Option<Vec<SymbolTag>>,
    pub deprecated: Option<bool>,
    pub range: Range,
    pub selection_range: Range,
    pub children: Option<Vec<DocumentSymbol>>,
}

impl Default for DocumentSymbolsManager {
    fn default() -> Self {
        Self::new()
    }
}

impl DocumentSymbolsManager {
    pub fn new() -> Self {
        Self {
            symbols_cache: HashMap::new(),
        }
    }

    pub fn extract_symbols(&self, content: &str) -> Vec<DocumentSymbol> {
        let mut symbols = Vec::new();
        let lines: Vec<&str> = content.lines().collect();

        let mut i = 0;
        while i < lines.len() {
            let line = lines[i].trim_start();

            if let Some(symbol) = self.parse_symbol(&lines, i, line) {
                symbols.push(symbol.0);
                i = symbol.1;
            } else {
                i += 1;
            }
        }

        symbols
    }

    fn parse_symbol(&self, lines: &[&str], start_idx: usize, line: &str) -> Option<(DocumentSymbol, usize)> {
        // NOVA content types
        if let Some((kind, name, detail)) = self.parse_content_type(line) {
            let end_idx = self.find_block_end(lines, start_idx);
            let children = self.extract_children(&lines[start_idx..=end_idx], kind);

            let name_pos = line.find(&name).unwrap_or(0);
            let name_len = name.len();

            return Some((DocumentSymbol {
                name,
                detail,
                kind,
                tags: None,
                deprecated: None,
                range: Range {
                    start: Position { line: start_idx as u32, character: 0 },
                    end: Position { line: end_idx as u32, character: lines[end_idx].len() as u32 },
                },
                selection_range: Range {
                    start: Position { line: start_idx as u32, character: name_pos as u32 },
                    end: Position { line: start_idx as u32, character: (name_pos + name_len) as u32 },
                },
                children: if children.is_empty() { None } else { Some(children) },
            }, end_idx));
        }

        // Function
        if line.starts_with("fn ") {
            if let Some(name) = extract_name_after_keyword(line, "fn ") {
                let end_idx = self.find_block_end(lines, start_idx);

                let fn_pos = line.find("fn ").unwrap_or(0) + 3;
                let name_len = name.len();

                return Some((DocumentSymbol {
                    name,
                    detail: Some("Function".to_string()),
                    kind: SymbolKind::FUNCTION,
                    tags: None,
                    deprecated: None,
                    range: Range {
                        start: Position { line: start_idx as u32, character: 0 },
                        end: Position { line: end_idx as u32, character: lines[end_idx].len() as u32 },
                    },
                    selection_range: Range {
                        start: Position { line: start_idx as u32, character: fn_pos as u32 },
                        end: Position { line: start_idx as u32, character: (fn_pos + name_len) as u32 },
                    },
                    children: None,
                }, end_idx));
            }
        }

        // Kotlin/Java class
        if line.starts_with("class ") || line.starts_with("interface ") || line.starts_with("enum ") {
            let keyword = if line.starts_with("class ") { "class " }
                          else if line.starts_with("interface ") { "interface " }
                          else { "enum " };
            let kind = if line.starts_with("class ") { SymbolKind::CLASS }
                       else if line.starts_with("interface ") { SymbolKind::INTERFACE }
                       else { SymbolKind::ENUM };

            if let Some(name) = extract_name_after_keyword(line, keyword) {
                let end_idx = self.find_block_end(lines, start_idx);
                let children = self.extract_class_members(&lines[start_idx..=end_idx]);

                let kw_pos = line.find(keyword).unwrap_or(0);
                let kw_len = keyword.len();
                let name_len = name.len();

                return Some((DocumentSymbol {
                    name,
                    detail: Some(keyword.trim().to_string()),
                    kind,
                    tags: None,
                    deprecated: None,
                    range: Range {
                        start: Position { line: start_idx as u32, character: 0 },
                        end: Position { line: end_idx as u32, character: lines[end_idx].len() as u32 },
                    },
                    selection_range: Range {
                        start: Position { line: start_idx as u32, character: (kw_pos + kw_len) as u32 },
                        end: Position { line: start_idx as u32, character: (kw_pos + kw_len + name_len) as u32 },
                    },
                    children: if children.is_empty() { None } else { Some(children) },
                }, end_idx));
            }
        }

        // Variable/property
        if line.starts_with("val ") || line.starts_with("var ") || line.starts_with("const ") {
            let keyword = if line.starts_with("val ") { "val " }
                          else if line.starts_with("var ") { "var " }
                          else { "const " };
            let kind = if line.starts_with("const ") { SymbolKind::CONSTANT } else { SymbolKind::PROPERTY };

            if let Some(name) = extract_name_after_keyword(line, keyword) {
                let kw_pos = line.find(keyword).unwrap_or(0);
                let kw_len = keyword.len();
                let name_len = name.len();

                return Some((DocumentSymbol {
                    name,
                    detail: Some("Property".to_string()),
                    kind,
                    tags: None,
                    deprecated: None,
                    range: Range {
                        start: Position { line: start_idx as u32, character: 0 },
                        end: Position { line: start_idx as u32, character: line.len() as u32 },
                    },
                    selection_range: Range {
                        start: Position { line: start_idx as u32, character: (kw_pos + kw_len) as u32 },
                        end: Position { line: start_idx as u32, character: (kw_pos + kw_len + name_len) as u32 },
                    },
                    children: None,
                }, start_idx));
            }
        }

        None
    }

    fn parse_content_type(&self, line: &str) -> Option<(SymbolKind, String, Option<String>)> {
        for content_type in NOVA_CONTENT_TYPES {
            if line.starts_with(&format!("{} ", content_type)) {
                if let Some(name) = extract_name_after_keyword(line, &format!("{} ", content_type)) {
                    let kind = content_type_to_symbol_kind(content_type);
                    return Some((kind, name, Some(format!("NOVA {}", content_type))));
                }
            }
        }
        None
    }

    fn extract_children(&self, lines: &[&str], _parent_kind: SymbolKind) -> Vec<DocumentSymbol> {
        let mut children = Vec::new();
        let mut i = 1; // Skip parent line

        while i < lines.len() {
            let line = lines[i].trim_start();

            // Look for fields/properties inside content type
            if line.contains('=') && !line.starts_with("//") {
                let parts: Vec<&str> = line.split('=').collect();
                if parts.len() == 2 {
                    let name = parts[0].trim();
                    if is_valid_identifier(name) {
                        children.push(DocumentSymbol {
                            name: name.to_string(),
                            detail: Some("Field".to_string()),
                            kind: SymbolKind::FIELD,
                            tags: None,
                            deprecated: None,
                            range: Range {
                                start: Position { line: i as u32, character: 0 },
                                end: Position { line: i as u32, character: line.len() as u32 },
                            },
                            selection_range: Range {
                                start: Position { line: i as u32, character: 0 },
                                end: Position { line: i as u32, character: name.len() as u32 },
                            },
                            children: None,
                        });
                    }
                }
            }

            // Nested content types
            if let Some((kind, name, detail)) = self.parse_content_type(line) {
                let end_idx = self.find_block_end(lines, i);
                let nested_children = self.extract_children(&lines[i..=end_idx], kind);

                let name_pos = line.find(&name).unwrap_or(0);
                let name_len = name.len();

                children.push(DocumentSymbol {
                    name,
                    detail,
                    kind,
                    tags: None,
                    deprecated: None,
                    range: Range {
                        start: Position { line: i as u32, character: 0 },
                        end: Position { line: end_idx as u32, character: lines[end_idx].len() as u32 },
                    },
                    selection_range: Range {
                        start: Position { line: i as u32, character: name_pos as u32 },
                        end: Position { line: i as u32, character: (name_pos + name_len) as u32 },
                    },
                    children: if nested_children.is_empty() { None } else { Some(nested_children) },
                });

                i = end_idx;
            }

            i += 1;
        }

        children
    }

    fn extract_class_members(&self, lines: &[&str]) -> Vec<DocumentSymbol> {
        let mut children = Vec::new();

        for (i, line) in lines.iter().enumerate() {
            let trimmed = line.trim_start();

            // Functions
            if trimmed.starts_with("fn ") || trimmed.starts_with("fun ") {
                let fn_keyword = if trimmed.starts_with("fn ") { "fn " } else { "fun " };
                if let Some(name) = extract_name_after_keyword(trimmed, fn_keyword) {
                    let fn_pos = trimmed.find(fn_keyword).unwrap_or(0) + fn_keyword.len();
                    let name_len = name.len();

                    children.push(DocumentSymbol {
                        name,
                        detail: Some("Method".to_string()),
                        kind: SymbolKind::METHOD,
                        tags: None,
                        deprecated: None,
                        range: Range {
                            start: Position { line: i as u32, character: 0 },
                            end: Position { line: i as u32, character: line.len() as u32 },
                        },
                        selection_range: Range {
                            start: Position { line: i as u32, character: fn_pos as u32 },
                            end: Position { line: i as u32, character: (fn_pos + name_len) as u32 },
                        },
                        children: None,
                    });
                }
            }

            // Properties
            if trimmed.starts_with("val ") || trimmed.starts_with("var ") {
                let keyword = if trimmed.starts_with("val ") { "val " } else { "var " };
                if let Some(name) = extract_name_after_keyword(trimmed, keyword) {
                    let kw_pos = trimmed.find(keyword).unwrap_or(0) + keyword.len();
                    let name_len = name.len();

                    children.push(DocumentSymbol {
                        name,
                        detail: Some("Property".to_string()),
                        kind: SymbolKind::PROPERTY,
                        tags: None,
                        deprecated: None,
                        range: Range {
                            start: Position { line: i as u32, character: 0 },
                            end: Position { line: i as u32, character: line.len() as u32 },
                        },
                        selection_range: Range {
                            start: Position { line: i as u32, character: kw_pos as u32 },
                            end: Position { line: i as u32, character: (kw_pos + name_len) as u32 },
                        },
                        children: None,
                    });
                }
            }
        }

        children
    }

    fn find_block_end(&self, lines: &[&str], start_idx: usize) -> usize {
        let mut brace_count = 0;
        let mut found_first_brace = false;

        for i in start_idx..lines.len() {
            for ch in lines[i].chars() {
                if ch == '{' {
                    brace_count += 1;
                    found_first_brace = true;
                } else if ch == '}' {
                    brace_count -= 1;
                    if found_first_brace && brace_count == 0 {
                        return i;
                    }
                }
            }
        }

        lines.len() - 1
    }

    pub fn cache_symbols(&mut self, uri: String, symbols: Vec<DocumentSymbol>) {
        self.symbols_cache.insert(uri, symbols);
    }

    pub fn get_cached_symbols(&self, uri: &str) -> Option<&Vec<DocumentSymbol>> {
        self.symbols_cache.get(uri)
    }

    pub fn clear_cache(&mut self) {
        self.symbols_cache.clear();
    }
}

const NOVA_CONTENT_TYPES: &[&str] = &[
    "mod", "fn", "on", "command", "item", "block", "entity",
    "biome", "dimension", "particle", "sound", "recipe", "loot",
    "advancement", "structure", "tag", "data", "function",
    "predicate", "damage", "enchantment", "potion", "villager",
];

fn content_type_to_symbol_kind(content_type: &str) -> SymbolKind {
    match content_type {
        "mod" => SymbolKind::MODULE,
        "fn" => SymbolKind::FUNCTION,
        "on" => SymbolKind::EVENT,
        "command" => SymbolKind::METHOD,
        "item" => SymbolKind::CLASS,
        "block" => SymbolKind::CLASS,
        "entity" => SymbolKind::CLASS,
        "biome" => SymbolKind::CLASS,
        "dimension" => SymbolKind::CLASS,
        "particle" => SymbolKind::CLASS,
        "sound" => SymbolKind::CLASS,
        "recipe" => SymbolKind::CLASS,
        "loot" => SymbolKind::CLASS,
        "advancement" => SymbolKind::CLASS,
        "structure" => SymbolKind::CLASS,
        "tag" => SymbolKind::CLASS,
        "data" => SymbolKind::CLASS,
        "function" => SymbolKind::FUNCTION,
        "predicate" => SymbolKind::CLASS,
        "damage" => SymbolKind::CLASS,
        "enchantment" => SymbolKind::CLASS,
        "potion" => SymbolKind::CLASS,
        "villager" => SymbolKind::CLASS,
        _ => SymbolKind::STRUCT,
    }
}

fn extract_name_after_keyword(line: &str, keyword: &str) -> Option<String> {
    if let Some(rest) = line.strip_prefix(keyword) {
        let rest = rest.trim_start();
        let mut name = String::new();
        for ch in rest.chars() {
            if ch.is_alphanumeric() || ch == '_' {
                name.push(ch);
            } else {
                break;
            }
        }
        if !name.is_empty() {
            return Some(name);
        }
    }
    None
}

fn is_valid_identifier(s: &str) -> bool {
    !s.is_empty() && s.chars().all(|c| c.is_alphanumeric() || c == '_')
}

/// Convert to LSP types
impl From<DocumentSymbol> for lsp_types::DocumentSymbol {
    fn from(sym: DocumentSymbol) -> Self {
        Self {
            name: sym.name,
            detail: sym.detail,
            kind: sym.kind,
            tags: sym.tags,
            deprecated: sym.deprecated,
            range: sym.range,
            selection_range: sym.selection_range,
            children: sym.children.map(|c| c.into_iter().map(Into::into).collect()),
        }
    }
}