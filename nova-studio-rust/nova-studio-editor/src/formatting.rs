//! Code formatting for NOVA Studio

use lsp_types::*;

pub struct FormattingManager {
    pub options: FormatOptions,
}

#[derive(Debug, Clone)]
pub struct FormatOptions {
    pub tab_size: usize,
    pub insert_spaces: bool,
    pub trim_trailing_whitespace: bool,
    pub insert_final_newline: bool,
    pub max_line_length: usize,

    // NOVA-specific
    pub nova_align_fields: bool,
    pub nova_sort_fields: bool,
    pub nova_brace_style: BraceStyle,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub enum BraceStyle {
    SameLine,
    NextLine,
    Stroustrup,
}

impl Default for FormatOptions {
    fn default() -> Self {
        Self {
            tab_size: 4,
            insert_spaces: true,
            trim_trailing_whitespace: true,
            insert_final_newline: true,
            max_line_length: 120,
            nova_align_fields: true,
            nova_sort_fields: false,
            nova_brace_style: BraceStyle::SameLine,
        }
    }
}

impl Default for FormattingManager {
    fn default() -> Self {
        Self::new()
    }
}

impl FormattingManager {
    pub fn new() -> Self {
        Self {
            options: FormatOptions::default(),
        }
    }

    pub fn with_options(mut self, options: FormatOptions) -> Self {
        self.options = options;
        self
    }

    pub fn format_document(&self, content: &str) -> String {
        let mut formatter = DocumentFormatter::new(self.options.clone());
        formatter.format(content)
    }

    pub fn format_range(&self, content: &str, range: Range) -> Vec<TextEdit> {
        let mut formatter = DocumentFormatter::new(self.options.clone());
        formatter.format_range(content, range)
    }

    pub fn format_on_type(&self, content: &str, position: Position, ch: char) -> Vec<TextEdit> {
        let mut formatter = DocumentFormatter::new(self.options.clone());
        formatter.format_on_type(content, position, ch)
    }
}

struct DocumentFormatter {
    options: FormatOptions,
    indent_level: usize,
    line_start: usize,
}

impl DocumentFormatter {
    fn new(options: FormatOptions) -> Self {
        Self {
            options,
            indent_level: 0,
            line_start: 0,
        }
    }

    fn format(&mut self, content: &str) -> String {
        let lines: Vec<&str> = content.lines().collect();
        let mut result = Vec::new();
        let mut i = 0;

        while i < lines.len() {
            let line = lines[i];
            let trimmed = line.trim();

            // Skip empty lines
            if trimmed.is_empty() {
                if self.options.insert_final_newline || i < lines.len() - 1 {
                    result.push(String::new());
                }
                i += 1;
                continue;
            }

            // Handle closing braces
            if trimmed.starts_with('}') || trimmed.starts_with(')') || trimmed.starts_with(']') {
                if self.indent_level > 0 {
                    self.indent_level -= 1;
                }
            }

            // Format line
            let formatted = self.format_line(trimmed);
            result.push(formatted);

            // Handle opening braces
            if trimmed.ends_with('{') || trimmed.ends_with('(') || trimmed.ends_with('[') {
                self.indent_level += 1;
            }

            // Handle single-line blocks
            if trimmed.contains('{') && trimmed.contains('}') {
                let open = trimmed.matches('{').count();
                let close = trimmed.matches('}').count();
                if open > close {
                    self.indent_level += open - close;
                } else if close > open {
                    self.indent_level = self.indent_level.saturating_sub(close - open);
                }
            }

            i += 1;
        }

        // Ensure final newline
        if self.options.insert_final_newline && !result.is_empty() {
            if !result.last().unwrap().is_empty() {
                result.push(String::new());
            }
        }

        result.join("\n")
    }

    fn format_line(&self, line: &str) -> String {
        let indent = self.indent_string();
        let mut formatted = String::with_capacity(indent.len() + line.len());
        formatted.push_str(&indent);
        formatted.push_str(line);

        // Trim trailing whitespace
        if self.options.trim_trailing_whitespace {
            formatted = formatted.trim_end().to_string();
        }

        formatted
    }

    fn indent_string(&self) -> String {
        if self.options.insert_spaces {
            " ".repeat(self.indent_level * self.options.tab_size)
        } else {
            "\t".repeat(self.indent_level)
        }
    }

    fn format_range(&mut self, content: &str, range: Range) -> Vec<TextEdit> {
        let lines: Vec<&str> = content.lines().collect();
        let start_line = range.start.line as usize;
        let end_line = range.end.line as usize;

        if start_line >= lines.len() || end_line >= lines.len() {
            return Vec::new();
        }

        let range_content = lines[start_line..=end_line].join("\n");
        let formatted = self.format(&range_content);

        vec![TextEdit {
            range,
            new_text: formatted,
        }]
    }

    fn format_on_type(&mut self, content: &str, position: Position, ch: char) -> Vec<TextEdit> {
        // Handle auto-formatting on specific characters
        match ch {
            '}' => {
                // Re-indent the current line
                let lines: Vec<&str> = content.lines().collect();
                let line_idx = position.line as usize;

                if line_idx < lines.len() {
                    let line = lines[line_idx];
                    let trimmed = line.trim_start();

                    if trimmed.starts_with('}') {
                        if self.indent_level > 0 {
                            self.indent_level -= 1;
                        }

                        let formatted = self.format_line(trimmed);

                        return vec![TextEdit {
                            range: Range {
                                start: Position { line: position.line, character: 0 },
                                end: Position { line: position.line, character: line.len() as u32 },
                            },
                            new_text: formatted,
                        }];
                    }
                }
            }
            ';' => {
                // Could add semicolon formatting
            }
            '\n' => {
                // Could add newline formatting
            }
            _ => {}
        }

        Vec::new()
    }
}

/// NOVA-specific formatter
pub struct NovaFormatter {
    options: FormatOptions,
}

impl NovaFormatter {
    pub fn new(options: FormatOptions) -> Self {
        Self { options }
    }

    pub fn format(&self, content: &str) -> String {
        let mut content = content.to_string();

        // Align fields in content types
        if self.options.nova_align_fields {
            content = self.align_fields(&content);
        }

        // Sort fields if enabled
        if self.options.nova_sort_fields {
            content = self.sort_fields(&content);
        }

        // Apply brace style
        content = self.apply_brace_style(&content);

        // General formatting
        let mut formatter = DocumentFormatter::new(self.options.clone());
        formatter.format(&content)
    }

    fn align_fields(&self, content: &str) -> String {
        let lines: Vec<&str> = content.lines().collect();
        let mut result = Vec::new();
        let mut i = 0;

        while i < lines.len() {
            let line = lines[i];
            let trimmed = line.trim_start();

            // Check if we're inside a content type block
            if trimmed.starts_with("mod ") || trimmed.starts_with("item ") ||
               trimmed.starts_with("block ") || trimmed.starts_with("entity ") ||
               trimmed.starts_with("command ") {
                // Find the block
                let block_start = i;
                let mut brace_count = 0;
                let mut found_brace = false;
                let mut block_end = i;

                for j in i..lines.len() {
                    for ch in lines[j].chars() {
                        if ch == '{' {
                            brace_count += 1;
                            found_brace = true;
                        } else if ch == '}' {
                            brace_count -= 1;
                            if found_brace && brace_count == 0 {
                                block_end = j;
                                break;
                            }
                        }
                    }
                    if found_brace && brace_count == 0 {
                        break;
                    }
                }

                // Align fields in this block
                let block_lines = &lines[block_start..=block_end];
                let aligned = self.align_block_fields(block_lines);
                result.extend(aligned);

                i = block_end + 1;
                continue;
            }

            result.push(line.to_string());
            i += 1;
        }

        result.join("\n")
    }

    fn align_block_fields(&self, lines: &[&str]) -> Vec<String> {
        // Find all field assignments
        let mut fields = Vec::new();
        let mut max_name_len = 0;

        for line in lines {
            let trimmed = line.trim_start();
            if trimmed.contains('=') && !trimmed.starts_with("//") && !trimmed.starts_with('}') {
                let parts: Vec<&str> = trimmed.split('=').collect();
                if parts.len() == 2 {
                    let name = parts[0].trim();
                    let value = parts[1].trim();
                    if is_valid_identifier(name) {
                        max_name_len = max_name_len.max(name.len());
                        fields.push((name.to_string(), value.to_string(), line.len() - line.trim_start().len()));
                    }
                }
            }
        }

        // Rebuild with alignment
        let mut result = Vec::new();
        let mut field_idx = 0;

        for line in lines {
            let trimmed = line.trim_start();
            if trimmed.contains('=') && !trimmed.starts_with("//") && !trimmed.starts_with('}') {
                let parts: Vec<&str> = trimmed.split('=').collect();
                if parts.len() == 2 {
                    let name = parts[0].trim();
                    if is_valid_identifier(name) && field_idx < fields.len() {
                        let (_, value, indent) = &fields[field_idx];
                        let padding = " ".repeat(max_name_len - name.len() + 1);
                        let indent_str = " ".repeat(*indent);
                        result.push(format!("{}{} {}= {}", indent_str, name, padding, value));
                        field_idx += 1;
                        continue;
                    }
                }
            }
            result.push(line.to_string());
        }

        result
    }

    fn sort_fields(&self, content: &str) -> String {
        // Sort fields alphabetically within content type blocks
        // This is a simplified implementation
        content.to_string()
    }

    fn apply_brace_style(&self, content: &str) -> String {
        match self.options.nova_brace_style {
            BraceStyle::SameLine => {
                // Already same line by default
                content.to_string()
            }
            BraceStyle::NextLine => {
                // Move opening braces to next line
                content.replace(" {", "\n{")
            }
            BraceStyle::Stroustrup => {
                // Same line for most, next line for functions/classes
                // Simplified: same as SameLine for now
                content.to_string()
            }
        }
    }
}

fn is_valid_identifier(s: &str) -> bool {
    !s.is_empty() && s.chars().all(|c| c.is_alphanumeric() || c == '_')
}