//! Wiki navigation for NOVA Studio

use std::collections::HashMap;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct WikiNavigation {
    pub root: NavigationNode,
    pub flat_map: HashMap<String, NavigationNode>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct NavigationNode {
    pub id: String,
    pub title: String,
    pub url: Option<String>,
    pub children: Vec<NavigationNode>,
    pub expanded: bool,
    pub icon: Option<String>,
}

impl WikiNavigation {
    pub fn new() -> Self {
        let mut nav = Self {
            root: NavigationNode {
                id: "root".to_string(),
                title: "NOVA Wiki".to_string(),
                url: None,
                children: Vec::new(),
                expanded: true,
                icon: Some("📚".to_string()),
            },
            flat_map: HashMap::new(),
        };

        nav.build_default_structure();
        nav
    }

    fn build_default_structure(&mut self) {
        // Getting Started
        let getting_started = self.add_node("getting_started", "Getting Started", Some("guide://getting_started"), Some("🚀"), &["installation", "first_mod", "project_structure"]);

        // Language Reference
        let language_ref = self.add_node("language_reference", "Language Reference", Some("lang://"), Some("📝"), &[
            "content_types", "keywords", "types", "operators", "annotations", "control_flow"
        ]);

        // API Reference
        let api_ref = self.add_node("api_reference", "API Reference", Some("api://"), Some("🔧"), &[
            "player", "world", "entity", "block", "item", "event", "command", "inventory"
        ]);

        // Content Types
        let content_types = self.add_node("content_types", "Content Types", Some("lang://content_types"), Some("📦"), &[
            "mod", "fn", "on", "command", "item", "block", "entity",
            "biome", "dimension", "particle", "sound", "recipe", "loot",
            "advancement", "structure", "tag", "data", "function",
            "predicate", "damage", "enchantment", "potion", "villager"
        ]);

        // Tutorials
        let tutorials = self.add_node("tutorials", "Tutorials", Some("guide://tutorials"), Some("🎓"), &[
            "creating_items", "creating_blocks", "creating_entities",
            "event_handling", "commands", "custom_recipes"
        ]);

        // Advanced
        let advanced = self.add_node("advanced", "Advanced", None, Some("⚡"), &[
            "dependency_injection", "async_programming", "custom_serialization",
            "performance_optimization", "testing"
        ]);

        // Reference
        let reference = self.add_node("reference", "Reference", None, Some("📖"), &[
            "annotations", "built_in_functions", "standard_library",
            "configuration", "permissions", "metadata"
        ]);

        // Add to root
        self.root.children = vec![
            getting_started,
            language_ref,
            api_ref,
            content_types,
            tutorials,
            advanced,
            reference,
        ];
    }

    fn add_node(&mut self, id: &str, title: &str, url: Option<&str>, icon: Option<&str>, children: &[&str]) -> NavigationNode {
        let mut node = NavigationNode {
            id: id.to_string(),
            title: title.to_string(),
            url: url.map(|s| s.to_string()),
            children: Vec::new(),
            expanded: false,
            icon: icon.map(|s| s.to_string()),
        };

        for child_id in children {
            if let Some(child) = self.flat_map.get(*child_id) {
                node.children.push(child.clone());
            }
        }

        self.flat_map.insert(id.to_string(), node.clone());
        node
    }

    pub fn find_node(&self, id: &str) -> Option<&NavigationNode> {
        self.flat_map.get(id)
    }

    pub fn get_breadcrumbs(&self, node_id: &str) -> Vec<NavigationNode> {
        let mut breadcrumbs = Vec::new();
        let current = self.flat_map.get(node_id);

        while let Some(node) = current {
            breadcrumbs.insert(0, node.clone());
            // Find parent - simplified
            break;
        }

        breadcrumbs
    }

    pub fn get_siblings(&self, node_id: &str) -> Vec<NavigationNode> {
        if let Some(_node) = self.flat_map.get(node_id) {
            // In real implementation, would find parent and return its children
            vec![]
        } else {
            vec![]
        }
    }
}

impl Default for WikiNavigation {
    fn default() -> Self {
        Self::new()
    }
}