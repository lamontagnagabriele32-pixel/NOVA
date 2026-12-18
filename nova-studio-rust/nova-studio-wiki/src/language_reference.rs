//! Language Reference for NOVA Wiki

use std::collections::HashMap;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LanguageReference {
    pub entries: HashMap<String, LanguageEntry>,
    pub categories: HashMap<String, Vec<String>>,
    pub version: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LanguageEntry {
    pub id: String,
    pub name: String,
    pub category: LanguageCategory,
    pub description: String,
    pub syntax: String,
    pub parameters: Vec<LanguageParameter>,
    pub return_type: Option<String>,
    pub examples: Vec<LanguageExample>,
    pub see_also: Vec<String>,
    pub since: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum LanguageCategory {
    ContentType,
    Keyword,
    Type,
    Operator,
    Annotation,
    BuiltinFunction,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LanguageParameter {
    pub name: String,
    pub type_: String,
    pub description: String,
    pub optional: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LanguageExample {
    pub title: String,
    pub code: String,
    pub explanation: String,
}

impl LanguageReference {
    pub fn new() -> Self {
        let mut entries = HashMap::new();
        let mut categories = HashMap::new();

        Self::populate_builtin_language(&mut entries, &mut categories);

        Self {
            entries,
            categories,
            version: "0.1.0".to_string(),
        }
    }

    fn populate_builtin_language(entries: &mut HashMap<String, LanguageEntry>, categories: &mut HashMap<String, Vec<String>>) {
        // Content Types
        let content_types = [
            ("mod", "Declares a NOVA mod", "mod <name> { ... }"),
            ("fn", "Declares a function", "fn <name>(params) -> ReturnType { ... }"),
            ("on", "Event handler", "on <EventType> { ... }"),
            ("command", "Command declaration", "command <name> { ... }"),
            ("item", "Custom item", "item <name> { ... }"),
            ("block", "Custom block", "block <name> { ... }"),
            ("entity", "Custom entity", "entity <name> { ... }"),
            ("biome", "Custom biome", "biome <name> { ... }"),
            ("dimension", "Custom dimension", "dimension <name> { ... }"),
            ("particle", "Custom particle", "particle <name> { ... }"),
            ("sound", "Custom sound", "sound <name> { ... }"),
            ("recipe", "Custom recipe", "recipe <name> { ... }"),
            ("loot", "Loot table", "loot <name> { ... }"),
            ("advancement", "Advancement", "advancement <name> { ... }"),
            ("structure", "Structure", "structure <name> { ... }"),
            ("tag", "Tag", "tag <name> { ... }"),
            ("data", "Data pack", "data <name> { ... }"),
            ("function", "Function", "function <name> { ... }"),
            ("predicate", "Predicate", "predicate <name> { ... }"),
            ("damage", "Damage type", "damage <name> { ... }"),
            ("enchantment", "Enchantment", "enchantment <name> { ... }"),
            ("potion", "Potion effect", "potion <name> { ... }"),
            ("villager", "Villager type", "villager <name> { ... }"),
        ];

        for (id, desc, syntax) in content_types {
            Self::add_entry(entries, categories, id, LanguageEntry {
                id: id.to_string(),
                name: id.to_string(),
                category: LanguageCategory::ContentType,
                description: desc.to_string(),
                syntax: syntax.to_string(),
                parameters: vec![],
                return_type: None,
                examples: vec![],
                see_also: vec![],
                since: "0.1.0".to_string(),
            }, "Content Types");
        }

        // Keywords
        let keywords = [
            ("import", "Import statement", "import <path>"),
            ("as", "Import alias", "import <path> as <alias>"),
            ("public", "Public visibility", "public <declaration>"),
            ("private", "Private visibility", "private <declaration>"),
            ("static", "Static member", "static <declaration>"),
            ("final", "Final/constant", "final <declaration>"),
            ("return", "Return from function", "return <expression>"),
            ("if", "Conditional", "if (condition) { ... } else { ... }"),
            ("else", "Else branch", "else { ... }"),
            ("for", "For loop", "for (item in collection) { ... }"),
            ("while", "While loop", "while (condition) { ... }"),
            ("break", "Break loop", "break"),
            ("continue", "Continue loop", "continue"),
            ("try", "Try block", "try { ... } catch (e) { ... }"),
            ("catch", "Catch exception", "catch (e) { ... }"),
            ("throw", "Throw exception", "throw <exception>"),
        ];

        for (id, desc, syntax) in keywords {
            Self::add_entry(entries, categories, id, LanguageEntry {
                id: id.to_string(),
                name: id.to_string(),
                category: LanguageCategory::Keyword,
                description: desc.to_string(),
                syntax: syntax.to_string(),
                parameters: vec![],
                return_type: None,
                examples: vec![],
                see_also: vec![],
                since: "0.1.0".to_string(),
            }, "Keywords");
        }

        // Types
        let types = [
            ("String", "Text string", "String"),
            ("Int", "32-bit integer", "Int"),
            ("Float", "32-bit float", "Float"),
            ("Bool", "Boolean", "Bool"),
            ("Void", "No return value", "Void"),
            ("List", "List collection", "List<Type>"),
            ("Map", "Map collection", "Map<Key, Value>"),
            ("Set", "Set collection", "Set<Type>"),
            ("Optional", "Optional value", "Optional<Type>"),
        ];

        for (id, desc, syntax) in types {
            Self::add_entry(entries, categories, id, LanguageEntry {
                id: id.to_string(),
                name: id.to_string(),
                category: LanguageCategory::Type,
                description: desc.to_string(),
                syntax: syntax.to_string(),
                parameters: vec![],
                return_type: None,
                examples: vec![],
                see_also: vec![],
                since: "0.1.0".to_string(),
            }, "Types");
        }

        // Operators
        let operators = [
            ("+", "Addition", "a + b"),
            ("-", "Subtraction", "a - b"),
            ("*", "Multiplication", "a * b"),
            ("/", "Division", "a / b"),
            ("%", "Modulo", "a % b"),
            ("==", "Equality", "a == b"),
            ("!=", "Inequality", "a != b"),
            ("<", "Less than", "a < b"),
            (">", "Greater than", "a > b"),
            ("<=", "Less or equal", "a <= b"),
            (">=", "Greater or equal", "a >= b"),
            ("&&", "Logical AND", "a && b"),
            ("||", "Logical OR", "a || b"),
            ("!", "Logical NOT", "!a"),
        ];

        for (id, desc, syntax) in operators {
            Self::add_entry(entries, categories, id, LanguageEntry {
                id: id.to_string(),
                name: id.to_string(),
                category: LanguageCategory::Operator,
                description: desc.to_string(),
                syntax: syntax.to_string(),
                parameters: vec![],
                return_type: None,
                examples: vec![],
                see_also: vec![],
                since: "0.1.0".to_string(),
            }, "Operators");
        }
    }

    fn add_entry(entries: &mut HashMap<String, LanguageEntry>, categories: &mut HashMap<String, Vec<String>>, key: &str, entry: LanguageEntry, cat_name: &str) {
        categories.entry(cat_name.to_string()).or_default().push(key.to_string());
        entries.insert(key.to_string(), entry);
    }

    pub fn get_entry(&self, id: &str) -> Option<&LanguageEntry> {
        self.entries.get(id)
    }

    pub fn get_category(&self, category: &str) -> Vec<&LanguageEntry> {
        self.categories.get(category)
            .map(|ids| ids.iter().filter_map(|id| self.entries.get(id)).collect())
            .unwrap_or_default()
    }

    pub fn search(&self, query: &str) -> Vec<&LanguageEntry> {
        let query = query.to_lowercase();
        self.entries.values()
            .filter(|entry| {
                entry.name.to_lowercase().contains(&query) ||
                entry.description.to_lowercase().contains(&query) ||
                entry.syntax.to_lowercase().contains(&query)
            })
            .collect()
    }
}

impl Default for LanguageReference {
    fn default() -> Self {
        Self::new()
    }
}