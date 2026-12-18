//! Enchantment Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EnchantmentDesignerState {
    pub enchantment: EnchantmentConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EnchantmentConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub description: String,
    pub enchantment_type: EnchantmentType,
    pub category: EnchantmentCategory,
    pub max_level: i32,
    pub min_cost: CostFormula,
    pub max_cost: CostFormula,
    pub anvil_cost: i32,
    pub weight: i32,
    pub treasure: bool,
    pub curse: bool,
    pub tradeable: bool,
    pub discoverable: bool,
    pub supported_items: Vec<String>,
    pub primary_items: Vec<String>,
    pub exclusive_set: Vec<String>,
    pub effects: Vec<EnchantmentEffect>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EnchantmentType {
    Normal,
    Curse,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EnchantmentCategory {
    Armor,
    ArmorFeet,
    ArmorLegs,
    ArmorChest,
    ArmorHead,
    Weapon,
    Tool,
    Bow,
    Crossbow,
    Trident,
    FishingRod,
    Shears,
    Wearable,
    Breakable,
    Vanishable,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CostFormula {
    pub base: i32,
    pub per_level: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EnchantmentEffect {
    pub effect_type: String,
    pub target: String,
    pub parameters: HashMap<String, serde_json::Value>,
}

impl Default for EnchantmentDesignerState {
    fn default() -> Self {
        Self {
            enchantment: EnchantmentConfig::default(),
            dirty: false,
        }
    }
}

impl Default for EnchantmentConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            description: String::new(),
            enchantment_type: EnchantmentType::Normal,
            category: EnchantmentCategory::Tool,
            max_level: 1,
            min_cost: CostFormula { base: 1, per_level: 11 },
            max_cost: CostFormula { base: 15, per_level: 11 },
            anvil_cost: 1,
            weight: 1,
            treasure: false,
            curse: false,
            tradeable: true,
            discoverable: true,
            supported_items: Vec::new(),
            primary_items: Vec::new(),
            exclusive_set: Vec::new(),
            effects: Vec::new(),
        }
    }
}

pub struct EnchantmentDesigner {
    state: Arc<RwLock<EnchantmentDesignerState>>,
}

impl EnchantmentDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(EnchantmentDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Enchantment Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_costs(ui);
            ui.add_space(16.0);

            self.show_compatibility(ui);
            ui.add_space(16.0);

            self.show_effects(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Enchantment ID:");
            ui.text_edit_singleline(&mut state.enchantment.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.enchantment.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.enchantment.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Description:");
            ui.text_edit_multiline(&mut state.enchantment.description);
        });

        ui.horizontal(|ui| {
            ui.label("Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.enchantment.enchantment_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.enchantment.enchantment_type, EnchantmentType::Normal, "Normal");
                    ui.selectable_value(&mut state.enchantment.enchantment_type, EnchantmentType::Curse, "Curse");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Category:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.enchantment.category))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Armor, "Armor");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::ArmorFeet, "Armor (Feet)");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::ArmorLegs, "Armor (Legs)");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::ArmorChest, "Armor (Chest)");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::ArmorHead, "Armor (Head)");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Weapon, "Weapon");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Tool, "Tool");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Bow, "Bow");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Crossbow, "Crossbow");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Trident, "Trident");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::FishingRod, "Fishing Rod");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Shears, "Shears");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Wearable, "Wearable");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Breakable, "Breakable");
                    ui.selectable_value(&mut state.enchantment.category, EnchantmentCategory::Vanishable, "Vanishable");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Max Level:");
            ui.add(egui::DragValue::new(&mut state.enchantment.max_level).range(1..=100));
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.enchantment.treasure, "Treasure Only");
            ui.checkbox(&mut state.enchantment.curse, "Curse");
            ui.checkbox(&mut state.enchantment.tradeable, "Tradeable");
            ui.checkbox(&mut state.enchantment.discoverable, "Discoverable");
        });

        state.dirty = true;
    }

    fn show_costs(&mut self, ui: &mut Ui) {
        ui.heading("Costs");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Min Cost Base:");
            ui.add(egui::DragValue::new(&mut state.enchantment.min_cost.base).range(0..=100));
            ui.label("Per Level:");
            ui.add(egui::DragValue::new(&mut state.enchantment.min_cost.per_level).range(0..=100));
        });

        ui.horizontal(|ui| {
            ui.label("Max Cost Base:");
            ui.add(egui::DragValue::new(&mut state.enchantment.max_cost.base).range(0..=100));
            ui.label("Per Level:");
            ui.add(egui::DragValue::new(&mut state.enchantment.max_cost.per_level).range(0..=100));
        });

        ui.horizontal(|ui| {
            ui.label("Anvil Cost:");
            ui.add(egui::DragValue::new(&mut state.enchantment.anvil_cost).range(0..=100));
        });

        ui.horizontal(|ui| {
            ui.label("Weight (rarity):");
            ui.add(egui::DragValue::new(&mut state.enchantment.weight).range(1..=1000));
        });

        state.dirty = true;
    }

    fn show_compatibility(&mut self, ui: &mut Ui) {
        ui.heading("Compatibility");
        ui.separator();

        let mut state = self.state.write();

        ui.label("Supported Items (comma-separated):");
        ui.text_edit_singleline(&mut state.enchantment.supported_items.join(", "));

        ui.label("Primary Items (comma-separated):");
        ui.text_edit_singleline(&mut state.enchantment.primary_items.join(", "));

        ui.label("Exclusive Set (comma-separated):");
        ui.text_edit_singleline(&mut state.enchantment.exclusive_set.join(", "));

        state.dirty = true;
    }

    fn show_effects(&mut self, ui: &mut Ui) {
        ui.heading("Effects");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Effect").clicked() {
            state.enchantment.effects.push(EnchantmentEffect {
                effect_type: "minecraft:post_attack".to_string(),
                target: "attacker".to_string(),
                parameters: HashMap::new(),
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, effect) in state.enchantment.effects.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Effect {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Effect Type:");
                    ui.text_edit_singleline(&mut effect.effect_type);
                });

                ui.horizontal(|ui| {
                    ui.label("Target:");
                    ui.text_edit_singleline(&mut effect.target);
                });

                ui.label("Parameters (JSON):");
                let mut params_json = serde_json::to_string_pretty(&effect.parameters).unwrap_or_default();
                ui.text_edit_multiline(&mut params_json);
                if let Ok(parsed) = serde_json::from_str(&params_json) {
                    effect.parameters = parsed;
                }
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.enchantment.effects.remove(idx);
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let e = &state.enchantment;

        let mut result = format!(
            r#"enchantment {} {{
    display_name = "{}"
    description = "{}"
    type = {:?}
    category = {:?}
    max_level = {}
    min_cost = {{ base = {}, per_level = {} }}
    max_cost = {{ base = {}, per_level = {} }}
    anvil_cost = {}
    weight = {}
    treasure = {}
    curse = {}
    tradeable = {}
    discoverable = {}
"#,
            e.id, e.display_name, e.description, e.enchantment_type, e.category,
            e.max_level, e.min_cost.base, e.min_cost.per_level,
            e.max_cost.base, e.max_cost.per_level,
            e.anvil_cost, e.weight,
            e.treasure, e.curse, e.tradeable, e.discoverable
        );

        if !e.supported_items.is_empty() {
            result.push_str(&format!("    supported_items = [{}]\n", e.supported_items.iter().map(|s| format!("\"{}\"", s)).collect::<Vec<_>>().join(", ")));
        }

        if !e.primary_items.is_empty() {
            result.push_str(&format!("    primary_items = [{}]\n", e.primary_items.iter().map(|s| format!("\"{}\"", s)).collect::<Vec<_>>().join(", ")));
        }

        if !e.exclusive_set.is_empty() {
            result.push_str(&format!("    exclusive_set = [{}]\n", e.exclusive_set.iter().map(|s| format!("\"{}\"", s)).collect::<Vec<_>>().join(", ")));
        }

        if !e.effects.is_empty() {
            result.push_str("    effects = [\n");
            for effect in &e.effects {
                result.push_str(&format!("        {{ type = \"{}\", target = \"{}\" }},\n", effect.effect_type, effect.target));
            }
            result.push_str("    ]\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for EnchantmentDesigner {
    fn default() -> Self {
        Self::new()
    }
}