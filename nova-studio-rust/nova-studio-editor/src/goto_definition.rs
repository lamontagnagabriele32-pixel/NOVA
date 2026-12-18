//! Go to definition provider for NOVA Studio

use lsp_types::*;
use std::collections::HashMap;

pub struct GotoDefinitionManager {
    pub definitions: HashMap<String, Vec<Location>>,
    pub references: HashMap<String, Vec<Location>>,
}

#[derive(Debug, Clone)]
pub struct Location {
    pub uri: Url,
    pub range: Range,
}

impl Default for GotoDefinitionManager {
    fn default() -> Self {
        Self::new()
    }
}

impl GotoDefinitionManager {
    pub fn new() -> Self {
        Self {
            definitions: HashMap::new(),
            references: HashMap::new(),
        }
    }

    pub fn add_definition(&mut self, symbol: String, location: Location) {
        self.definitions.entry(symbol).or_default().push(location);
    }

    pub fn add_reference(&mut self, symbol: String, location: Location) {
        self.references.entry(symbol).or_default().push(location);
    }

    pub fn get_definitions(&self, symbol: &str) -> Option<&Vec<Location>> {
        self.definitions.get(symbol)
    }

    pub fn get_references(&self, symbol: &str) -> Option<&Vec<Location>> {
        self.references.get(symbol)
    }

    pub fn find_definition_at_position(&self, content: &str, position: Position) -> Option<Location> {
        let lines: Vec<&str> = content.lines().collect();
        if position.line as usize >= lines.len() {
            return None;
        }

        let line = lines[position.line as usize];
        let char_idx = position.character as usize;

        if char_idx >= line.len() {
            return None;
        }

        // Find word at position
        let mut start = char_idx;
        let mut end = char_idx;

        while start > 0 && is_identifier_char(line.chars().nth(start - 1).unwrap()) {
            start -= 1;
        }

        while end < line.len() && is_identifier_char(line.chars().nth(end).unwrap()) {
            end += 1;
        }

        if start < end {
            let word = &line[start..end];

            // Search for definition in current file
            for (i, l) in lines.iter().enumerate() {
                if l.trim_start().starts_with(&format!("{} {}", get_definition_keyword(word), word)) ||
                   l.trim_start().starts_with(&format!("{}{{", word)) {
                    return Some(Location {
                        uri: Url::parse("file:///current").ok()?,
                        range: Range {
                            start: Position { line: i as u32, character: 0 },
                            end: Position { line: i as u32, character: l.len() as u32 },
                        },
                    });
                }
            }

            // Check cached definitions
            if let Some(locations) = self.definitions.get(word) {
                return locations.first().cloned();
            }
        }

        None
    }

    pub fn find_references_at_position(&self, content: &str, position: Position) -> Vec<Location> {
        let mut refs = Vec::new();

        let lines: Vec<&str> = content.lines().collect();
        if position.line as usize >= lines.len() {
            return refs;
        }

        let line = lines[position.line as usize];
        let char_idx = position.character as usize;

        if char_idx >= line.len() {
            return refs;
        }

        // Find word at position
        let mut start = char_idx;
        let mut end = char_idx;

        while start > 0 && is_identifier_char(line.chars().nth(start - 1).unwrap()) {
            start -= 1;
        }

        while end < line.len() && is_identifier_char(line.chars().nth(end).unwrap()) {
            end += 1;
        }

        if start < end {
            let word = &line[start..end];

            // Search for references in current file
            for (i, l) in lines.iter().enumerate() {
                if l.contains(word) && !l.trim_start().starts_with(&format!("{} {}", get_definition_keyword(word), word)) {
                    refs.push(Location {
                        uri: Url::parse("file:///current").ok().unwrap(),
                        range: Range {
                            start: Position { line: i as u32, character: 0 },
                            end: Position { line: i as u32, character: l.len() as u32 },
                        },
                    });
                }
            }

            // Add cached references
            if let Some(cached) = self.references.get(word) {
                refs.extend(cached.iter().cloned());
            }
        }

        refs
    }

    pub fn clear(&mut self) {
        self.definitions.clear();
        self.references.clear();
    }

    pub fn index_file(&mut self, uri: Url, content: &str) {
        let lines: Vec<&str> = content.lines().collect();

        for (i, line) in lines.iter().enumerate() {
            let trimmed = line.trim_start();

            // Look for definitions
            for keyword in DEFINITION_KEYWORDS {
                if let Some(rest) = trimmed.strip_prefix(keyword) {
                    let rest = rest.trim_start();
                    if let Some(name_end) = rest.find(|c: char| !is_identifier_char(c)) {
                        let name = &rest[..name_end];
                        self.add_definition(name.to_string(), Location {
                            uri: uri.clone(),
                            range: Range {
                                start: Position { line: i as u32, character: 0 },
                                end: Position { line: i as u32, character: line.len() as u32 },
                            },
                        });
                    } else if !rest.is_empty() {
                        let name = rest.split_whitespace().next().unwrap_or("");
                        if !name.is_empty() {
                            self.add_definition(name.to_string(), Location {
                                uri: uri.clone(),
                                range: Range {
                                    start: Position { line: i as u32, character: 0 },
                                    end: Position { line: i as u32, character: line.len() as u32 },
                                },
                            });
                        }
                    }
                }
            }
        }
    }
}

const DEFINITION_KEYWORDS: &[&str] = &[
    "mod ",
    "fn ",
    "on ",
    "command ",
    "item ",
    "block ",
    "entity ",
    "biome ",
    "dimension ",
    "particle ",
    "sound ",
    "recipe ",
    "loot ",
    "advancement ",
    "structure ",
    "tag ",
    "data ",
    "function ",
    "predicate ",
    "damage ",
    "enchantment ",
    "potion ",
    "villager ",
    "class ",
    "interface ",
    "enum ",
    "type ",
    "val ",
    "var ",
    "const ",
];

fn get_definition_keyword(_word: &str) -> &'static str {
    // In a real implementation, this would be smarter
    "fn "
}

fn is_identifier_char(ch: char) -> bool {
    ch.is_alphanumeric() || ch == '_'
}

/// Convert to LSP types
impl From<Location> for lsp_types::Location {
    fn from(loc: Location) -> Self {
        Self {
            uri: loc.uri,
            range: loc.range,
        }
    }
}

impl From<lsp_types::Location> for Location {
    fn from(loc: lsp_types::Location) -> Self {
        Self {
            uri: loc.uri,
            range: loc.range,
        }
    }
}

pub type GotoDefinitionResponse = Option<Vec<Location>>;