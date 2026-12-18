//! Markdown rendering for NOVA Wiki

use pulldown_cmark::{Parser, Options, html, Event, Tag};
use std::collections::HashMap;

pub struct MarkdownRenderer {
    options: Options,
}

#[derive(Debug, Clone)]
pub struct MarkdownDocument {
    pub title: String,
    pub content: String,
    pub html: String,
    pub toc: Vec<TocEntry>,
    pub metadata: HashMap<String, String>,
}

#[derive(Debug, Clone)]
pub struct TocEntry {
    pub level: usize,
    pub text: String,
    pub anchor: String,
}

impl MarkdownRenderer {
    pub fn new() -> Self {
        let mut options = Options::empty();
        options.insert(Options::ENABLE_TABLES);
        options.insert(Options::ENABLE_FOOTNOTES);
        options.insert(Options::ENABLE_STRIKETHROUGH);
        options.insert(Options::ENABLE_TASKLISTS);
        options.insert(Options::ENABLE_SMART_PUNCTUATION);
        options.insert(Options::ENABLE_HEADING_ATTRIBUTES);

        Self { options }
    }

    pub fn render(&self, markdown: &str) -> MarkdownDocument {
        let parser = Parser::new_ext(markdown, self.options);

        let mut html_output = String::new();
        let toc = Vec::new();
        let metadata = HashMap::new();
        let mut title = String::new();
        let mut in_frontmatter = false;
        let mut heading_count = 0;

        // First pass: extract frontmatter and build TOC
        let events: Vec<Event> = parser.collect();

        // Simple frontmatter detection
        if let Some(Event::Start(Tag::MetadataBlock(_))) = events.first() {
            in_frontmatter = true;
        }

        // Build TOC from headings
        for event in &events {
            if let Event::Start(Tag::Heading { level: _, .. }) = event {
                heading_count += 1;
            }
        }

        // Render HTML
        let parser = Parser::new_ext(markdown, self.options);
        html::push_html(&mut html_output, parser);

        // Extract title from first heading
        let parser = Parser::new_ext(markdown, self.options);
        let mut title_found = false;
        for event in parser {
            if let Event::Start(Tag::Heading { level, .. }) = event {
                if level == pulldown_cmark::HeadingLevel::H1 {
                    title_found = true;
                }
            } else if title_found {
                if let Event::Text(text) = event {
                    title = text.to_string();
                    break;
                }
            }
        }

        MarkdownDocument {
            title,
            content: markdown.to_string(),
            html: html_output,
            toc,
            metadata,
        }
    }

    pub fn render_to_html(&self, markdown: &str) -> String {
        let parser = Parser::new_ext(markdown, self.options);
        let mut html_output = String::new();
        html::push_html(&mut html_output, parser);
        html_output
    }
}

impl Default for MarkdownRenderer {
    fn default() -> Self {
        Self::new()
    }
}

/// Custom markdown extensions for NOVA Wiki
pub struct NovaMarkdown {
    renderer: MarkdownRenderer,
}

impl NovaMarkdown {
    pub fn new() -> Self {
        Self {
            renderer: MarkdownRenderer::new(),
        }
    }

    pub fn render_with_nova_extensions(&self, markdown: &str) -> String {
        // Add NOVA-specific syntax highlighting
        let processed = self.preprocess_nova_syntax(markdown);
        self.renderer.render_to_html(&processed)
    }

    fn preprocess_nova_syntax(&self, markdown: &str) -> String {
        // Replace NOVA code blocks with syntax-highlighted versions
        // This is a simplified version - real implementation would use syntect
        markdown.to_string()
    }
}

impl Default for NovaMarkdown {
    fn default() -> Self {
        Self::new()
    }
}