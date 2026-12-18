//! Diagnostics management for NOVA Studio

use std::collections::HashMap;
use std::path::PathBuf;
use lsp_types::*;
use serde::{Deserialize, Serialize};

pub struct DiagnosticsManager {
    pub diagnostics: HashMap<PathBuf, Vec<Diagnostic>>,
    pub version: HashMap<PathBuf, i32>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Diagnostic {
    pub range: Range,
    pub severity: Option<DiagnosticSeverity>,
    pub code: Option<NumberOrString>,
    pub code_description: Option<CodeDescription>,
    pub source: Option<String>,
    pub message: String,
    pub tags: Option<Vec<DiagnosticTag>>,
    pub related_information: Option<Vec<DiagnosticRelatedInformation>>,
    pub data: Option<serde_json::Value>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum DiagnosticSeverity {
    Error = 1,
    Warning = 2,
    Information = 3,
    Hint = 4,
}

impl DiagnosticSeverity {
    pub fn from_lsp(severity: Option<lsp_types::DiagnosticSeverity>) -> Self {
        match severity {
            Some(lsp_types::DiagnosticSeverity::ERROR) => DiagnosticSeverity::Error,
            Some(lsp_types::DiagnosticSeverity::WARNING) => DiagnosticSeverity::Warning,
            Some(lsp_types::DiagnosticSeverity::INFORMATION) => DiagnosticSeverity::Information,
            Some(lsp_types::DiagnosticSeverity::HINT) => DiagnosticSeverity::Hint,
            Some(_) => DiagnosticSeverity::Information,
            None => DiagnosticSeverity::Information,
        }
    }

    pub fn to_lsp(self) -> lsp_types::DiagnosticSeverity {
        match self {
            DiagnosticSeverity::Error => lsp_types::DiagnosticSeverity::ERROR,
            DiagnosticSeverity::Warning => lsp_types::DiagnosticSeverity::WARNING,
            DiagnosticSeverity::Information => lsp_types::DiagnosticSeverity::INFORMATION,
            DiagnosticSeverity::Hint => lsp_types::DiagnosticSeverity::HINT,
        }
    }

    pub fn color(&self) -> &'static str {
        match self {
            DiagnosticSeverity::Error => "#ff6b6b",
            DiagnosticSeverity::Warning => "#ffd93d",
            DiagnosticSeverity::Information => "#6bcb77",
            DiagnosticSeverity::Hint => "#4d96ff",
        }
    }

    pub fn icon(&self) -> &'static str {
        match self {
            DiagnosticSeverity::Error => "✕",
            DiagnosticSeverity::Warning => "⚠",
            DiagnosticSeverity::Information => "ℹ",
            DiagnosticSeverity::Hint => "💡",
        }
    }
}

impl Default for DiagnosticsManager {
    fn default() -> Self {
        Self::new()
    }
}

impl DiagnosticsManager {
    pub fn new() -> Self {
        Self {
            diagnostics: HashMap::new(),
            version: HashMap::new(),
        }
    }

    pub fn update(&mut self, uri: &Url, diagnostics: Vec<Diagnostic>, version: Option<i32>) {
        if let Ok(path) = Self::uri_to_path(uri) {
            self.diagnostics.insert(path.clone(), diagnostics);
            if let Some(v) = version {
                self.version.insert(path, v);
            }
        }
    }

    pub fn clear(&mut self, uri: &Url) {
        if let Ok(path) = Self::uri_to_path(uri) {
            self.diagnostics.remove(&path);
            self.version.remove(&path);
        }
    }

    pub fn get(&self, uri: &Url) -> Option<&Vec<Diagnostic>> {
        if let Ok(path) = Self::uri_to_path(uri) {
            self.diagnostics.get(&path)
        } else {
            None
        }
    }

    pub fn get_by_path(&self, path: &PathBuf) -> Option<&Vec<Diagnostic>> {
        self.diagnostics.get(path)
    }

    pub fn all_diagnostics(&self) -> Vec<(&PathBuf, &Vec<Diagnostic>)> {
        self.diagnostics.iter().collect()
    }

    pub fn count_by_severity(&self, path: &PathBuf) -> (usize, usize, usize, usize) {
        if let Some(diags) = self.diagnostics.get(path) {
            let mut errors = 0;
            let mut warnings = 0;
            let mut infos = 0;
            let mut hints = 0;

            for diag in diags {
                match diag.severity {
                    Some(DiagnosticSeverity::Error) => errors += 1,
                    Some(DiagnosticSeverity::Warning) => warnings += 1,
                    Some(DiagnosticSeverity::Information) => infos += 1,
                    Some(DiagnosticSeverity::Hint) => hints += 1,
                    None => infos += 1,
                }
            }

            (errors, warnings, infos, hints)
        } else {
            (0, 0, 0, 0)
        }
    }

    pub fn total_counts(&self) -> (usize, usize, usize, usize) {
        let mut errors = 0;
        let mut warnings = 0;
        let mut infos = 0;
        let mut hints = 0;

        for diags in self.diagnostics.values() {
            for diag in diags {
                match diag.severity {
                    Some(DiagnosticSeverity::Error) => errors += 1,
                    Some(DiagnosticSeverity::Warning) => warnings += 1,
                    Some(DiagnosticSeverity::Information) => infos += 1,
                    Some(DiagnosticSeverity::Hint) => hints += 1,
                    None => infos += 1,
                }
            }
        }

        (errors, warnings, infos, hints)
    }

    fn uri_to_path(uri: &Url) -> Result<PathBuf, anyhow::Error> {
        if uri.scheme() == "file" {
            Ok(PathBuf::from(uri.path()))
        } else {
            Err(anyhow::anyhow!("Non-file URI: {}", uri))
        }
    }

    pub fn from_lsp_diagnostics(_uri: &Url, diagnostics: Vec<lsp_types::Diagnostic>) -> Vec<Diagnostic> {
        diagnostics.into_iter().map(|d| Diagnostic {
            range: d.range,
            severity: Some(DiagnosticSeverity::from_lsp(d.severity)),
            code: d.code,
            code_description: d.code_description,
            source: d.source,
            message: d.message,
            tags: d.tags,
            related_information: d.related_information,
            data: d.data,
        }).collect()
    }

    pub fn to_lsp_diagnostics(&self, path: &PathBuf) -> Vec<lsp_types::Diagnostic> {
        if let Some(diags) = self.diagnostics.get(path) {
            diags.iter().map(|d| lsp_types::Diagnostic {
                range: d.range,
                severity: d.severity.map(|s| s.to_lsp()),
                code: d.code.clone(),
                code_description: d.code_description.clone(),
                source: d.source.clone(),
                message: d.message.clone(),
                tags: d.tags.clone(),
                related_information: d.related_information.clone(),
                data: d.data.clone(),
            }).collect()
        } else {
            Vec::new()
        }
    }
}

/// NOVA-specific diagnostic codes
pub mod nova_codes {
    pub const UNDEFINED_CONTENT_TYPE: &str = "NOVA001";
    pub const INVALID_SYNTAX: &str = "NOVA002";
    pub const MISSING_REQUIRED_FIELD: &str = "NOVA003";
    pub const INVALID_FIELD_VALUE: &str = "NOVA004";
    pub const DUPLICATE_DEFINITION: &str = "NOVA005";
    pub const UNRESOLVED_REFERENCE: &str = "NOVA006";
    pub const TYPE_MISMATCH: &str = "NOVA007";
    pub const MISSING_PERMISSION: &str = "NOVA008";
    pub const INVALID_COMMAND_SYNTAX: &str = "NOVA009";
    pub const DEPRECATED_API: &str = "NOVA010";

    pub fn code_description(code: &str) -> Option<String> {
        match code {
            UNDEFINED_CONTENT_TYPE => Some("Unknown content type. Valid types: mod, fn, on, command, item, block, entity, biome, dimension, particle, sound, recipe, loot, advancement, structure, tag, data, function, predicate, damage, enchantment, potion, villager".to_string()),
            INVALID_SYNTAX => Some("Syntax error in NOVA file".to_string()),
            MISSING_REQUIRED_FIELD => Some("Required field is missing".to_string()),
            INVALID_FIELD_VALUE => Some("Invalid value for field".to_string()),
            DUPLICATE_DEFINITION => Some("Duplicate definition found".to_string()),
            UNRESOLVED_REFERENCE => Some("Could not resolve reference".to_string()),
            TYPE_MISMATCH => Some("Type mismatch".to_string()),
            MISSING_PERMISSION => Some("Missing required permission".to_string()),
            INVALID_COMMAND_SYNTAX => Some("Invalid command syntax".to_string()),
            DEPRECATED_API => Some("Using deprecated API".to_string()),
            _ => None,
        }
    }
}