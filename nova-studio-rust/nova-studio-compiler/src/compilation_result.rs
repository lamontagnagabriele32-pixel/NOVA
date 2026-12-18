//! Compilation result types

use std::path::PathBuf;
use serde::{Deserialize, Serialize};
use nova_studio_core::{NovaError, NovaResult};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CompilationResult {
    pub success: bool,
    pub exit_code: Option<i32>,
    pub stdout: String,
    pub stderr: String,
    pub errors: Vec<CompilationError>,
    pub warnings: Vec<CompilationWarning>,
    pub generated_files: Vec<PathBuf>,
    pub duration_ms: u64,
    pub timestamp: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CompilationError {
    pub file: PathBuf,
    pub line: usize,
    pub column: usize,
    pub end_line: Option<usize>,
    pub end_column: Option<usize>,
    pub message: String,
    pub code: Option<String>,
    pub severity: ErrorSeverity,
    pub suggestion: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CompilationWarning {
    pub file: PathBuf,
    pub line: usize,
    pub column: usize,
    pub end_line: Option<usize>,
    pub end_column: Option<usize>,
    pub message: String,
    pub code: Option<String>,
    pub suggestion: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ErrorSeverity {
    Error,
    Warning,
    Info,
    Hint,
}

impl CompilationResult {
    pub fn new() -> Self {
        Self {
            success: false,
            exit_code: None,
            stdout: String::new(),
            stderr: String::new(),
            errors: Vec::new(),
            warnings: Vec::new(),
            generated_files: Vec::new(),
            duration_ms: 0,
            timestamp: chrono::Utc::now().to_rfc3339(),
        }
    }

    pub fn success(mut self, success: bool) -> Self {
        self.success = success;
        self
    }

    pub fn exit_code(mut self, code: Option<i32>) -> Self {
        self.exit_code = code;
        self
    }

    pub fn stdout(mut self, stdout: String) -> Self {
        self.stdout = stdout;
        self
    }

    pub fn stderr(mut self, stderr: String) -> Self {
        self.stderr = stderr;
        self
    }

    pub fn add_error(mut self, error: CompilationError) -> Self {
        self.errors.push(error);
        self.success = false;
        self
    }

    pub fn add_warning(mut self, warning: CompilationWarning) -> Self {
        self.warnings.push(warning);
        self
    }

    pub fn add_generated_file(mut self, file: PathBuf) -> Self {
        self.generated_files.push(file);
        self
    }

    pub fn duration(mut self, ms: u64) -> Self {
        self.duration_ms = ms;
        self
    }

    pub fn has_errors(&self) -> bool {
        !self.errors.is_empty()
    }

    pub fn has_warnings(&self) -> bool {
        !self.warnings.is_empty()
    }

    pub fn error_count(&self) -> usize {
        self.errors.len()
    }

    pub fn warning_count(&self) -> usize {
        self.warnings.len()
    }

    pub fn to_nova_result(&self) -> NovaResult<()> {
        if self.success {
            Ok(())
        } else if let Some(first_error) = self.errors.first() {
            Err(NovaError::build_failed(&format!(
                "{}:{}: {}",
                first_error.file.display(), first_error.line, first_error.message
            )))
        } else {
            Err(NovaError::build_failed("Compilation failed"))
        }
    }
}

impl Default for CompilationResult {
    fn default() -> Self {
        Self::new()
    }
}

impl CompilationError {
    pub fn new(file: PathBuf, line: usize, column: usize, message: String) -> Self {
        Self {
            file,
            line,
            column,
            end_line: None,
            end_column: None,
            message,
            code: None,
            severity: ErrorSeverity::Error,
            suggestion: None,
        }
    }

    pub fn with_code(mut self, code: String) -> Self {
        self.code = Some(code);
        self
    }

    pub fn with_severity(mut self, severity: ErrorSeverity) -> Self {
        self.severity = severity;
        self
    }

    pub fn with_range(mut self, end_line: usize, end_column: usize) -> Self {
        self.end_line = Some(end_line);
        self.end_column = Some(end_column);
        self
    }

    pub fn with_suggestion(mut self, suggestion: String) -> Self {
        self.suggestion = Some(suggestion);
        self
    }
}

impl CompilationWarning {
    pub fn new(file: PathBuf, line: usize, column: usize, message: String) -> Self {
        Self {
            file,
            line,
            column,
            end_line: None,
            end_column: None,
            message,
            code: None,
            suggestion: None,
        }
    }

    pub fn with_code(mut self, code: String) -> Self {
        self.code = Some(code);
        self
    }

    pub fn with_range(mut self, end_line: usize, end_column: usize) -> Self {
        self.end_line = Some(end_line);
        self.end_column = Some(end_column);
        self
    }

    pub fn with_suggestion(mut self, suggestion: String) -> Self {
        self.suggestion = Some(suggestion);
        self
    }
}

/// Parse compiler output into structured results
pub fn parse_compiler_output(output: &str, project_root: &PathBuf) -> CompilationResult {
    let mut result = CompilationResult::new();

    for line in output.lines() {
        // Parse error format: file:line:col: error: message
        if let Some(parsed) = parse_error_line(line, project_root) {
            result = result.add_error(parsed);
        } else if let Some(parsed) = parse_warning_line(line, project_root) {
            result = result.add_warning(parsed);
        }
    }

    result
}

fn parse_error_line(line: &str, project_root: &PathBuf) -> Option<CompilationError> {
    // Format: /path/to/file.nova:10:5: error: message
    let parts: Vec<&str> = line.splitn(4, ':').collect();
    if parts.len() >= 4 {
        let file_part = parts[0];
        let line_part = parts[1];
        let col_part = parts[2];
        let rest = parts[3].trim_start();

        if let (Ok(line), Ok(column)) = (line_part.parse::<usize>(), col_part.parse::<usize>()) {
            if rest.starts_with("error:") || rest.starts_with("Error:") {
                let message = rest[6..].trim().to_string();
                let file = if file_part.starts_with('/') {
                    PathBuf::from(file_part)
                } else {
                    project_root.join(file_part)
                };

                return Some(CompilationError::new(file, line, column, message));
            }
        }
    }
    None
}

fn parse_warning_line(line: &str, project_root: &PathBuf) -> Option<CompilationWarning> {
    let parts: Vec<&str> = line.splitn(4, ':').collect();
    if parts.len() >= 4 {
        let file_part = parts[0];
        let line_part = parts[1];
        let col_part = parts[2];
        let rest = parts[3].trim_start();

        if let (Ok(line), Ok(column)) = (line_part.parse::<usize>(), col_part.parse::<usize>()) {
            if rest.starts_with("warning:") || rest.starts_with("Warning:") {
                let message = rest[8..].trim().to_string();
                let file = if file_part.starts_with('/') {
                    PathBuf::from(file_part)
                } else {
                    project_root.join(file_part)
                };

                return Some(CompilationWarning::new(file, line, column, message));
            }
        }
    }
    None
}