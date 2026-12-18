//! API Reference for NOVA Wiki

use std::collections::HashMap;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ApiReference {
    pub entries: HashMap<String, ApiEntry>,
    pub categories: HashMap<String, Vec<String>>,
    pub version: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ApiEntry {
    pub id: String,
    pub name: String,
    pub category: String,
    pub description: String,
    pub syntax: String,
    pub parameters: Vec<ApiParameter>,
    pub return_type: Option<String>,
    pub examples: Vec<ApiExample>,
    pub see_also: Vec<String>,
    pub since: String,
    pub deprecated: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ApiParameter {
    pub name: String,
    pub type_: String,
    pub description: String,
    pub optional: bool,
    pub default: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ApiExample {
    pub title: String,
    pub code: String,
    pub explanation: String,
}

impl ApiReference {
    pub fn new() -> Self {
        let mut entries = HashMap::new();
        let mut categories = HashMap::new();

        // Add built-in API entries
        Self::populate_builtin_api(&mut entries, &mut categories);

        Self {
            entries,
            categories,
            version: "0.1.0".to_string(),
        }
    }

    fn populate_builtin_api(entries: &mut HashMap<String, ApiEntry>, categories: &mut HashMap<String, Vec<String>>) {
        // Player API
        Self::add_entry(entries, categories, "player", ApiEntry {
            id: "player".to_string(),
            name: "Player".to_string(),
            category: "Entities".to_string(),
            description: "Represents a player in the game".to_string(),
            syntax: "Player".to_string(),
            parameters: vec![],
            return_type: None,
            examples: vec![
                ApiExample {
                    title: "Send message to player".to_string(),
                    code: "player.sendMessage(\"Hello!\")".to_string(),
                    explanation: "Sends a chat message to the player".to_string(),
                }
            ],
            see_also: vec!["CommandSender".to_string(), "Entity".to_string()],
            since: "0.1.0".to_string(),
            deprecated: false,
        });

        // World API
        Self::add_entry(entries, categories, "world", ApiEntry {
            id: "world".to_string(),
            name: "World".to_string(),
            category: "World".to_string(),
            description: "Represents a game world".to_string(),
            syntax: "World".to_string(),
            parameters: vec![],
            return_type: None,
            examples: vec![
                ApiExample {
                    title: "Get block at position".to_string(),
                    code: "world.getBlockAt(x, y, z)".to_string(),
                    explanation: "Gets the block at the specified coordinates".to_string(),
                }
            ],
            see_also: vec!["Block".to_string(), "Chunk".to_string()],
            since: "0.1.0".to_string(),
            deprecated: false,
        });

        // ItemStack API
        Self::add_entry(entries, categories, "itemstack", ApiEntry {
            id: "itemstack".to_string(),
            name: "ItemStack".to_string(),
            category: "Items".to_string(),
            description: "Represents an item stack".to_string(),
            syntax: "ItemStack".to_string(),
            parameters: vec![],
            return_type: None,
            examples: vec![
                ApiExample {
                    title: "Create item stack".to_string(),
                    code: "ItemStack(Material.DIAMOND, 64)".to_string(),
                    explanation: "Creates a stack of 64 diamonds".to_string(),
                }
            ],
            see_also: vec!["Item".to_string(), "Material".to_string()],
            since: "0.1.0".to_string(),
            deprecated: false,
        });

        // Block API
        Self::add_entry(entries, categories, "block", ApiEntry {
            id: "block".to_string(),
            name: "Block".to_string(),
            category: "Blocks".to_string(),
            description: "Represents a block in the world".to_string(),
            syntax: "Block".to_string(),
            parameters: vec![],
            return_type: None,
            examples: vec![
                ApiExample {
                    title: "Set block type".to_string(),
                    code: "block.setType(Material.DIAMOND_BLOCK)".to_string(),
                    explanation: "Changes the block to a diamond block".to_string(),
                }
            ],
            see_also: vec!["BlockState".to_string(), "Material".to_string()],
            since: "0.1.0".to_string(),
            deprecated: false,
        });

        // Event API
        Self::add_entry(entries, categories, "event", ApiEntry {
            id: "event".to_string(),
            name: "Event".to_string(),
            category: "Events".to_string(),
            description: "Base class for all events".to_string(),
            syntax: "Event".to_string(),
            parameters: vec![],
            return_type: None,
            examples: vec![],
            see_also: vec!["Listener".to_string(), "EventHandler".to_string()],
            since: "0.1.0".to_string(),
            deprecated: false,
        });

        // Command API
        Self::add_entry(entries, categories, "command", ApiEntry {
            id: "command".to_string(),
            name: "Command".to_string(),
            category: "Commands".to_string(),
            description: "Represents a command".to_string(),
            syntax: "Command".to_string(),
            parameters: vec![],
            return_type: None,
            examples: vec![],
            see_also: vec!["CommandSender".to_string(), "TabCompleter".to_string()],
            since: "0.1.0".to_string(),
            deprecated: false,
        });
    }

    fn add_entry(entries: &mut HashMap<String, ApiEntry>, categories: &mut HashMap<String, Vec<String>>, key: &str, entry: ApiEntry) {
        categories.entry(entry.category.clone()).or_default().push(key.to_string());
        entries.insert(key.to_string(), entry);
    }

    pub fn get_entry(&self, id: &str) -> Option<&ApiEntry> {
        self.entries.get(id)
    }

    pub fn get_category(&self, category: &str) -> Vec<&ApiEntry> {
        self.categories.get(category)
            .map(|ids| ids.iter().filter_map(|id| self.entries.get(id)).collect())
            .unwrap_or_default()
    }

    pub fn search(&self, query: &str) -> Vec<&ApiEntry> {
        let query = query.to_lowercase();
        self.entries.values()
            .filter(|entry| {
                entry.name.to_lowercase().contains(&query) ||
                entry.description.to_lowercase().contains(&query) ||
                entry.id.to_lowercase().contains(&query)
            })
            .collect()
    }

    pub fn get_all_categories(&self) -> Vec<&String> {
        self.categories.keys().collect()
    }
}

impl Default for ApiReference {
    fn default() -> Self {
        Self::new()
    }
}