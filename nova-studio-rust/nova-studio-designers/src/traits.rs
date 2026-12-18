//! Common traits and types for all NOVA Studio designers

use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

/// Trait that all designers must implement
pub trait Designer: Send + Sync {
    /// Unique identifier for this designer type
    fn designer_type(&self) -> DesignerType;

    /// Human-readable name for display
    fn name(&self) -> &str;

    /// Show the designer UI
    fn show(&mut self, ui: &mut Ui);

    /// Generate NOVA DSL code from the designer state
    fn generate_nova(&self) -> String;

    /// Check if the designer has unsaved changes
    fn is_dirty(&self) -> bool;

    /// Mark the designer as clean (saved)
    fn mark_clean(&mut self);

    /// Load state from a NOVA project file
    fn load_from_file(&mut self, path: &std::path::Path) -> anyhow::Result<()>;

    /// Save state to a NOVA project file
    fn save_to_file(&self, path: &std::path::Path) -> anyhow::Result<()>;

    /// Validate the current configuration
    fn validate(&self) -> ValidationResult;

    /// Reset to default state
    fn reset(&mut self);

    /// Get a clone of the current state for serialization
    fn get_state(&self) -> DesignerState;
}

/// Enum identifying designer types
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum DesignerType {
    Item,
    Block,
    Entity,
    Biome,
    Dimension,
    Particle,
    Sound,
    Recipe,
    Loot,
    Advancement,
    Structure,
    Tag,
    Data,
    Function,
    Predicate,
    Damage,
    Enchantment,
    Potion,
    Villager,
    Command,
    Event,
    Mod,
}

impl DesignerType {
    pub fn all() -> &'static [DesignerType] {
        &[
            DesignerType::Item,
            DesignerType::Block,
            DesignerType::Entity,
            DesignerType::Biome,
            DesignerType::Dimension,
            DesignerType::Particle,
            DesignerType::Sound,
            DesignerType::Recipe,
            DesignerType::Loot,
            DesignerType::Advancement,
            DesignerType::Structure,
            DesignerType::Tag,
            DesignerType::Data,
            DesignerType::Function,
            DesignerType::Predicate,
            DesignerType::Damage,
            DesignerType::Enchantment,
            DesignerType::Potion,
            DesignerType::Villager,
            DesignerType::Command,
            DesignerType::Event,
            DesignerType::Mod,
        ]
    }

    pub fn as_str(&self) -> &'static str {
        match self {
            DesignerType::Item => "Item",
            DesignerType::Block => "Block",
            DesignerType::Entity => "Entity",
            DesignerType::Biome => "Biome",
            DesignerType::Dimension => "Dimension",
            DesignerType::Particle => "Particle",
            DesignerType::Sound => "Sound",
            DesignerType::Recipe => "Recipe",
            DesignerType::Loot => "Loot Table",
            DesignerType::Advancement => "Advancement",
            DesignerType::Structure => "Structure",
            DesignerType::Tag => "Tag",
            DesignerType::Data => "Data Component",
            DesignerType::Function => "Function",
            DesignerType::Predicate => "Predicate",
            DesignerType::Damage => "Damage Type",
            DesignerType::Enchantment => "Enchantment",
            DesignerType::Potion => "Potion",
            DesignerType::Villager => "Villager",
            DesignerType::Command => "Command",
            DesignerType::Event => "Event",
            DesignerType::Mod => "Mod",
        }
    }

    pub fn icon(&self) -> &'static str {
        match self {
            DesignerType::Item => "📦",
            DesignerType::Block => "🧱",
            DesignerType::Entity => "🐛",
            DesignerType::Biome => "🌲",
            DesignerType::Dimension => "🌍",
            DesignerType::Particle => "✨",
            DesignerType::Sound => "🔊",
            DesignerType::Recipe => "📋",
            DesignerType::Loot => "🎁",
            DesignerType::Advancement => "🏆",
            DesignerType::Structure => "🏗️",
            DesignerType::Tag => "🏷️",
            DesignerType::Data => "📊",
            DesignerType::Function => "⚙️",
            DesignerType::Predicate => "🔍",
            DesignerType::Damage => "💥",
            DesignerType::Enchantment => "✨",
            DesignerType::Potion => "🧪",
            DesignerType::Villager => "👨‍🌾",
            DesignerType::Command => "⌨️",
            DesignerType::Event => "⚡",
            DesignerType::Mod => "📦",
        }
    }
}

impl std::fmt::Display for DesignerType {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        write!(f, "{}", self.as_str())
    }
}

/// Validation result for designer configurations
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct ValidationResult {
    pub is_valid: bool,
    pub errors: Vec<ValidationError>,
    pub warnings: Vec<ValidationWarning>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ValidationError {
    pub field: String,
    pub message: String,
    pub code: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ValidationWarning {
    pub field: String,
    pub message: String,
    pub code: Option<String>,
}

impl ValidationResult {
    pub fn valid() -> Self {
        Self {
            is_valid: true,
            errors: Vec::new(),
            warnings: Vec::new(),
        }
    }

    pub fn add_error(mut self, field: impl Into<String>, message: impl Into<String>) -> Self {
        self.is_valid = false;
        self.errors.push(ValidationError {
            field: field.into(),
            message: message.into(),
            code: None,
        });
        self
    }

    pub fn add_warning(mut self, field: impl Into<String>, message: impl Into<String>) -> Self {
        self.warnings.push(ValidationWarning {
            field: field.into(),
            message: message.into(),
            code: None,
        });
        self
    }

    pub fn add_error_with_code(mut self, field: impl Into<String>, message: impl Into<String>, code: impl Into<String>) -> Self {
        self.is_valid = false;
        self.errors.push(ValidationError {
            field: field.into(),
            message: message.into(),
            code: Some(code.into()),
        });
        self
    }

    pub fn add_warning_with_code(mut self, field: impl Into<String>, message: impl Into<String>, code: impl Into<String>) -> Self {
        self.warnings.push(ValidationWarning {
            field: field.into(),
            message: message.into(),
            code: Some(code.into()),
        });
        self
    }
}

/// Generic state wrapper for designer serialization
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DesignerState {
    pub designer_type: DesignerType,
    pub version: u32,
    pub data: serde_json::Value,
    pub dirty: bool,
}

impl DesignerState {
    pub fn new<T: Serialize>(designer_type: DesignerType, data: &T) -> anyhow::Result<Self> {
        Ok(Self {
            designer_type,
            version: 1,
            data: serde_json::to_value(data)?,
            dirty: false,
        })
    }

    pub fn deserialize<T: for<'de> Deserialize<'de>>(&self) -> anyhow::Result<T> {
        Ok(serde_json::from_value(self.data.clone())?)
    }
}

/// Base state that all designers can use
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BaseDesignerState {
    pub dirty: bool,
}

impl Default for BaseDesignerState {
    fn default() -> Self {
        Self { dirty: false }
    }
}

/// Factory for creating designer instances
pub struct DesignerFactory;

impl DesignerFactory {
    /// Create a new designer instance by type
    pub fn create(designer_type: DesignerType) -> Option<Box<dyn Designer>> {
        match designer_type {
            DesignerType::Item => Some(Box::new(crate::item_designer::ItemDesigner::new())),
            DesignerType::Block => Some(Box::new(crate::block_designer::BlockDesigner::new())),
            // TODO: Implement Designer trait for remaining designers
            _ => None,
        }
    }

    /// Create a designer from saved state
    pub fn create_from_state(state: &DesignerState) -> anyhow::Result<Option<Box<dyn Designer>>> {
        if let Some(mut designer) = Self::create(state.designer_type) {
            designer.load_from_state(state)?;
            Ok(Some(designer))
        } else {
            Ok(None)
        }
    }

    /// Check if a designer type is implemented
    pub fn is_implemented(designer_type: DesignerType) -> bool {
        matches!(designer_type, DesignerType::Item | DesignerType::Block)
    }
}

/// Extension trait for Designer to support state loading/saving
pub trait DesignerExt: Designer {
    fn load_from_state(&mut self, _state: &DesignerState) -> anyhow::Result<()> {
        // Default implementation - can be overridden by specific designers
        Ok(())
    }
}

impl<T: Designer + ?Sized> DesignerExt for T {}

// Re-export commonly used UI helpers
pub mod ui_helpers {
    use eframe::egui;
    use egui::Ui;

    pub fn show_property_field(ui: &mut Ui, label: &str, value: &mut String) -> bool {
        let mut changed = false;
        ui.horizontal(|ui| {
            ui.label(label);
            changed = ui.text_edit_singleline(value).changed();
        });
        changed
    }

    pub fn show_drag_value<T: egui::emath::Numeric>(ui: &mut Ui, label: &str, value: &mut T, range: std::ops::RangeInclusive<T>) -> bool {
        let mut changed = false;
        ui.horizontal(|ui| {
            ui.label(label);
            changed = ui.add(egui::DragValue::new(value).range(range)).changed();
        });
        changed
    }

    pub fn show_checkbox(ui: &mut Ui, label: &str, value: &mut bool) -> bool {
        let mut changed = false;
        ui.horizontal(|ui| {
            changed = ui.checkbox(value, label).changed();
        });
        changed
    }

    pub fn show_combo_box(ui: &mut Ui, label: &str, selected: &mut String, options: &[&str]) -> bool {
        let mut changed = false;
        ui.horizontal(|ui| {
            ui.label(label);
            egui::ComboBox::from_label("")
                .selected_text(selected.as_str())
                .show_ui(ui, |ui| {
                    for option in options {
                        if ui.selectable_value(selected, option.to_string(), *option).changed() {
                            changed = true;
                        }
                    }
                });
        });
        changed
    }

    pub fn section_header(ui: &mut Ui, title: &str) {
        ui.heading(title);
        ui.separator();
        ui.add_space(8.0);
    }

    pub fn add_button(ui: &mut Ui, text: &str) -> bool {
        ui.button(text).clicked()
    }

    pub fn remove_button(ui: &mut Ui) -> bool {
        ui.button("✕").clicked()
    }
}