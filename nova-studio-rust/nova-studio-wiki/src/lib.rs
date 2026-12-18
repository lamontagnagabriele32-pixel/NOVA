//! NOVA Wiki Integration

pub mod markdown;
pub mod api_reference;
pub mod language_reference;
pub mod search;
pub mod navigation;

pub use markdown::{MarkdownRenderer, MarkdownDocument};
pub use api_reference::{ApiReference, ApiEntry};
pub use language_reference::{LanguageReference, LanguageEntry};
pub use search::{WikiSearch, SearchResult};
pub use navigation::{WikiNavigation, NavigationNode};

/// High-level wiki engine that combines all wiki functionality
pub struct WikiEngine {
    markdown_renderer: MarkdownRenderer,
    api_reference: ApiReference,
    language_reference: LanguageReference,
    search: WikiSearch,
    navigation: WikiNavigation,
}

impl WikiEngine {
    pub fn new() -> Self {
        Self {
            markdown_renderer: MarkdownRenderer::new(),
            api_reference: ApiReference::new(),
            language_reference: LanguageReference::new(),
            search: WikiSearch::new(),
            navigation: WikiNavigation::new(),
        }
    }

    pub fn render_markdown(&self, content: &str) -> String {
        self.markdown_renderer.render_to_html(content)
    }

    pub fn get_api_entry(&self, id: &str) -> Option<&ApiEntry> {
        self.api_reference.get_entry(id)
    }

    pub fn get_language_entry(&self, id: &str) -> Option<&LanguageEntry> {
        self.language_reference.get_entry(id)
    }

    pub fn search(&self, query: &str) -> Vec<SearchResult> {
        self.search.search(query, 10)
    }

    pub fn get_navigation(&self) -> &WikiNavigation {
        &self.navigation
    }
}

impl Default for WikiEngine {
    fn default() -> Self {
        Self::new()
    }
}