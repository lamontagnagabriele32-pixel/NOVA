//! Wiki search for NOVA Studio

use std::collections::HashMap;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SearchResult {
    pub title: String,
    pub snippet: String,
    pub url: String,
    pub category: String,
    pub score: f32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SearchIndex {
    documents: HashMap<String, SearchDocument>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
struct SearchDocument {
    id: String,
    title: String,
    content: String,
    category: String,
    url: String,
}

pub struct WikiSearch {
    index: SearchIndex,
}

impl WikiSearch {
    pub fn new() -> Self {
        Self {
            index: SearchIndex {
                documents: HashMap::new(),
            },
        }
    }

    pub fn add_document(&mut self, id: String, title: String, content: String, category: String, url: String) {
        let doc_id = id.clone();
        self.index.documents.insert(id, SearchDocument {
            id: doc_id,
            title,
            content,
            category,
            url,
        });
    }

    pub fn search(&self, query: &str, limit: usize) -> Vec<SearchResult> {
        let query = query.to_lowercase();
        let mut results = Vec::new();

        for doc in self.index.documents.values() {
            let mut score = 0.0;

            // Title match
            if doc.title.to_lowercase().contains(&query) {
                score += 10.0;
            }

            // Content match
            let content_lower = doc.content.to_lowercase();
            let count = content_lower.matches(&query).count();
            score += count as f32 * 0.5;

            if score > 0.0 {
                // Generate snippet
                let snippet = self.generate_snippet(&doc.content, &query);

                results.push(SearchResult {
                    title: doc.title.clone(),
                    snippet,
                    url: doc.url.clone(),
                    category: doc.category.clone(),
                    score,
                });
            }
        }

        // Sort by score descending
        results.sort_by(|a, b| b.score.partial_cmp(&a.score).unwrap());

        results.into_iter().take(limit).collect()
    }

    fn generate_snippet(&self, content: &str, query: &str) -> String {
        let lines: Vec<&str> = content.lines().collect();
        let query_lower = query.to_lowercase();

        for line in lines {
            if line.to_lowercase().contains(&query_lower) {
                let start = line.to_lowercase().find(&query_lower).unwrap_or(0);
                let snippet_start = start.saturating_sub(50);
                let snippet_end = (start + query.len() + 50).min(line.len());
                return format!("...{}...", &line[snippet_start..snippet_end]);
            }
        }

        // Return first 150 chars if no match found
        content.chars().take(150).collect::<String>() + "..."
    }

    pub fn build_from_api_reference(&mut self, api_ref: &crate::api_reference::ApiReference) {
        for (id, entry) in &api_ref.entries {
            self.add_document(
                format!("api_{}", id),
                entry.name.clone(),
                entry.description.clone(),
                entry.category.clone(),
                format!("api://{}", id),
            );
        }
    }

    pub fn build_from_language_reference(&mut self, lang_ref: &crate::language_reference::LanguageReference) {
        for (id, entry) in &lang_ref.entries {
            self.add_document(
                format!("lang_{}", id),
                entry.name.clone(),
                entry.description.clone(),
                format!("{:?}", entry.category),
                format!("lang://{}", id),
            );
        }
    }
}

impl Default for WikiSearch {
    fn default() -> Self {
        Self::new()
    }
}