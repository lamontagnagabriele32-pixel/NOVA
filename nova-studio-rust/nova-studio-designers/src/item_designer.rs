//! Item Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};
use crate::{constants::*, traits::*};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ItemDesignerState {
    pub item: ItemConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ItemConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub material: String,
    pub max_stack_size: i32,
    pub max_damage: Option<i32>,
    pub unbreakable: bool,
    pub creative_tab: String,
    pub rarity: ItemRarity,
    pub lore: Vec<String>,
    pub enchantments: Vec<EnchantmentEntry>,
    pub attributes: Vec<AttributeEntry>,
    pub custom_model_data: Option<i32>,
    pub fire_resistant: bool,
    pub food: Option<FoodConfig>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ItemRarity {
    Common,
    Uncommon,
    Rare,
    Epic,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EnchantmentEntry {
    pub enchantment: String,
    pub level: i32,
    pub treasure: bool,
    pub curse: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AttributeEntry {
    pub attribute: String,
    pub name: String,
    pub amount: f64,
    pub operation: AttributeOperation,
    pub slot: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AttributeOperation {
    AddNumber,
    AddPercentage,
    MultiplyBase,
    MultiplyTotal,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
pub struct FoodConfig {
    pub nutrition: i32,
    pub saturation: f32,
    pub can_always_eat: bool,
    pub eat_speed: f32,
    pub effects: Vec<FoodEffect>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FoodEffect {
    pub effect: String,
    pub duration: i32,
    pub amplifier: i32,
    pub probability: f32,
}

impl Default for ItemDesignerState {
    fn default() -> Self {
        Self {
            item: ItemConfig::default(),
            dirty: false,
        }
    }
}

impl Default for ItemConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            material: "DIAMOND".to_string(),
            max_stack_size: 64,
            max_damage: None,
            unbreakable: false,
            creative_tab: "TOOLS".to_string(),
            rarity: ItemRarity::Common,
            lore: Vec::new(),
            enchantments: Vec::new(),
            attributes: Vec::new(),
            custom_model_data: None,
            fire_resistant: false,
            food: None,
        }
    }
}

pub struct ItemDesigner {
    state: Arc<RwLock<ItemDesignerState>>,
}

impl ItemDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(ItemDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui_helpers::section_header(ui, "Item Designer");

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_appearance(ui);
            ui.add_space(16.0);

            self.show_enchantments(ui);
            ui.add_space(16.0);

            self.show_attributes(ui);
            ui.add_space(16.0);

            self.show_food_properties(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Basic Properties");

        let mut state = self.state.write();

        ui_helpers::show_property_field(ui, "Item ID:", &mut state.item.id);
        ui_helpers::show_property_field(ui, "Name:", &mut state.item.name);
        ui_helpers::show_property_field(ui, "Display Name:", &mut state.item.display_name);

        ui_helpers::show_combo_box(ui, "Material:", &mut state.item.material, COMMON_MATERIALS);

        ui_helpers::show_drag_value(ui, "Max Stack Size:", &mut state.item.max_stack_size, 1..=64);

        ui_helpers::show_checkbox(ui, "Unbreakable", &mut state.item.unbreakable);

        if !state.item.unbreakable {
            let mut damage = state.item.max_damage.unwrap_or(0);
            if ui_helpers::show_drag_value(ui, "Max Damage:", &mut damage, 0..=10000) {
                state.item.max_damage = if damage > 0 { Some(damage) } else { None };
            }
        }

        ui_helpers::show_combo_box(ui, "Creative Tab:", &mut state.item.creative_tab, CREATIVE_TABS);

        ui.horizontal(|ui| {
            ui.label("Rarity:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.item.rarity))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.item.rarity, ItemRarity::Common, "Common");
                    ui.selectable_value(&mut state.item.rarity, ItemRarity::Uncommon, "Uncommon");
                    ui.selectable_value(&mut state.item.rarity, ItemRarity::Rare, "Rare");
                    ui.selectable_value(&mut state.item.rarity, ItemRarity::Epic, "Epic");
                });
        });

        ui_helpers::show_checkbox(ui, "Fire Resistant", &mut state.item.fire_resistant);

        state.dirty = true;
    }

    fn show_appearance(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Appearance");

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Lore:");
            ui.text_edit_multiline(&mut state.item.lore.join("\n"));
        });

        let mut cmd = state.item.custom_model_data.unwrap_or(0);
        if ui_helpers::show_drag_value(ui, "Custom Model Data:", &mut cmd, 0..=1000000) {
            state.item.custom_model_data = if cmd > 0 { Some(cmd) } else { None };
        }

        state.dirty = true;
    }

    fn show_enchantments(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Enchantments");

        let mut state = self.state.write();

        if ui_helpers::add_button(ui, "Add Enchantment") {
            state.item.enchantments.push(EnchantmentEntry {
                enchantment: String::new(),
                level: 1,
                treasure: false,
                curse: false,
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, ench) in state.item.enchantments.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Enchantment {}", idx + 1));
                    if ui_helpers::remove_button(ui) {
                        to_remove = Some(idx);
                    }
                });

                ui_helpers::show_combo_box(ui, "Enchantment:", &mut ench.enchantment, COMMON_ENCHANTMENTS);

                ui.horizontal(|ui| {
                    ui_helpers::show_drag_value(ui, "Level:", &mut ench.level, 1..=10);
                    ui_helpers::show_checkbox(ui, "Treasure", &mut ench.treasure);
                    ui_helpers::show_checkbox(ui, "Curse", &mut ench.curse);
                });
            });

            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.item.enchantments.remove(idx);
        }

        state.dirty = true;
    }

    fn show_attributes(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Attributes");

        let mut state = self.state.write();

        if ui_helpers::add_button(ui, "Add Attribute") {
            state.item.attributes.push(AttributeEntry {
                attribute: String::new(),
                name: String::new(),
                amount: 0.0,
                operation: AttributeOperation::AddNumber,
                slot: "MAINHAND".to_string(),
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, attr) in state.item.attributes.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Attribute {}", idx + 1));
                    if ui_helpers::remove_button(ui) {
                        to_remove = Some(idx);
                    }
                });

                ui_helpers::show_combo_box(ui, "Attribute:", &mut attr.attribute, COMMON_ATTRIBUTES);
                ui_helpers::show_property_field(ui, "Name:", &mut attr.name);

                ui_helpers::show_drag_value(ui, "Amount:", &mut attr.amount, f64::NEG_INFINITY..=f64::INFINITY);

                ui.horizontal(|ui| {
                    ui.label("Operation:");
                    egui::ComboBox::from_label("")
                        .selected_text(format!("{:?}", attr.operation))
                        .show_ui(ui, |ui| {
                            ui.selectable_value(&mut attr.operation, AttributeOperation::AddNumber, "Add Number");
                            ui.selectable_value(&mut attr.operation, AttributeOperation::AddPercentage, "Add Percentage");
                            ui.selectable_value(&mut attr.operation, AttributeOperation::MultiplyBase, "Multiply Base");
                            ui.selectable_value(&mut attr.operation, AttributeOperation::MultiplyTotal, "Multiply Total");
                        });
                });

                ui_helpers::show_combo_box(ui, "Slot:", &mut attr.slot, EQUIPMENT_SLOTS);
            });

            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.item.attributes.remove(idx);
        }

        state.dirty = true;
    }

    fn show_food_properties(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Food Properties");

        let mut state = self.state.write();

        let has_food = state.item.food.is_some();
        let mut new_has_food = has_food;

        ui_helpers::show_checkbox(ui, "Is Food Item", &mut new_has_food);

        if new_has_food != has_food {
            if new_has_food {
                state.item.food = Some(FoodConfig::default());
            } else {
                state.item.food = None;
            }
        }

        if let Some(food) = &mut state.item.food {
            ui.add_space(8.0);

            ui_helpers::show_drag_value(ui, "Nutrition (hunger points):", &mut food.nutrition, 0..=20);
            ui_helpers::show_drag_value(ui, "Saturation:", &mut food.saturation, 0.0..=20.0);
            ui_helpers::show_checkbox(ui, "Can Always Eat", &mut food.can_always_eat);
            ui_helpers::show_drag_value(ui, "Eat Speed:", &mut food.eat_speed, 0.1..=10.0);

            if ui_helpers::add_button(ui, "Add Food Effect") {
                food.effects.push(FoodEffect {
                    effect: String::new(),
                    duration: 100,
                    amplifier: 0,
                    probability: 1.0,
                });
            }

            let mut to_remove = None;
            for (idx, effect) in food.effects.iter_mut().enumerate() {
                ui.group(|ui| {
                    ui.horizontal(|ui| {
                        ui.label(format!("Effect {}", idx + 1));
                        if ui_helpers::remove_button(ui) {
                            to_remove = Some(idx);
                        }
                    });

                    ui_helpers::show_combo_box(ui, "Effect:", &mut effect.effect, COMMON_EFFECTS);

                    ui.horizontal(|ui| {
                        ui_helpers::show_drag_value(ui, "Duration (ticks):", &mut effect.duration, 1..=1000000);
                        ui_helpers::show_drag_value(ui, "Amplifier:", &mut effect.amplifier, 0..=100);
                        ui_helpers::show_drag_value(ui, "Probability:", &mut effect.probability, 0.0..=1.0);
                    });
                });

                ui.add_space(8.0);
            }

            if let Some(idx) = to_remove {
                food.effects.remove(idx);
            }
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let item = &state.item;

        let mut result = format!(
            r#"item {} {{
    display_name = "{}"
    material = {}
    max_stack_size = {}
"#,
            item.id, item.display_name, item.material, item.max_stack_size
        );

        if let Some(damage) = item.max_damage {
            result.push_str(&format!("    max_damage = {}\n", damage));
        }

        if item.unbreakable {
            result.push_str("    unbreakable = true\n");
        }

        result.push_str(&format!("    creative_tab = {}\n", item.creative_tab));
        result.push_str(&format!("    rarity = {:?}\n", item.rarity));

        if !item.lore.is_empty() {
            result.push_str("    lore = [\n");
            for line in &item.lore {
                result.push_str(&format!("        \"{}\",\n", line));
            }
            result.push_str("    ]\n");
        }

        if !item.enchantments.is_empty() {
            result.push_str("    enchantments = [\n");
            for ench in &item.enchantments {
                result.push_str(&format!(
                    "        {{ enchantment = {}, level = {} }},\n",
                    ench.enchantment, ench.level
                ));
            }
            result.push_str("    ]\n");
        }

        if !item.attributes.is_empty() {
            result.push_str("    attributes = [\n");
            for attr in &item.attributes {
                result.push_str(&format!(
                    "        {{ attribute = {}, name = \"{}\", amount = {}, operation = {:?}, slot = {} }},\n",
                    attr.attribute, attr.name, attr.amount, attr.operation, attr.slot
                ));
            }
            result.push_str("    ]\n");
        }

        if let Some(food) = &item.food {
            result.push_str(&format!(
                r#"    food = {{
        nutrition = {}
        saturation = {}
        can_always_eat = {}
        eat_speed = {}
"#,
                food.nutrition, food.saturation, food.can_always_eat, food.eat_speed
            ));

            if !food.effects.is_empty() {
                result.push_str("        effects = [\n");
                for effect in &food.effects {
                    result.push_str(&format!(
                        "            {{ effect = {}, duration = {}, amplifier = {}, probability = {} }},\n",
                        effect.effect, effect.duration, effect.amplifier, effect.probability
                    ));
                }
                result.push_str("        ]\n");
            }

            result.push_str("    }\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Designer for ItemDesigner {
    fn designer_type(&self) -> DesignerType {
        DesignerType::Item
    }

    fn name(&self) -> &str {
        "Item Designer"
    }

    fn show(&mut self, ui: &mut Ui) {
        self.show(ui);
    }

    fn generate_nova(&self) -> String {
        self.generate_nova()
    }

    fn is_dirty(&self) -> bool {
        self.state.read().dirty
    }

    fn mark_clean(&mut self) {
        self.state.write().dirty = false;
    }

    fn load_from_file(&mut self, path: &std::path::Path) -> anyhow::Result<()> {
        let content = std::fs::read_to_string(path)?;
        let state: ItemDesignerState = serde_json::from_str(&content)?;
        *self.state.write() = state;
        Ok(())
    }

    fn save_to_file(&self, path: &std::path::Path) -> anyhow::Result<()> {
        let content = serde_json::to_string_pretty(&*self.state.read())?;
        std::fs::write(path, content)?;
        Ok(())
    }

    fn validate(&self) -> ValidationResult {
        let state = self.state.read();
        let item = &state.item;
        let mut result = ValidationResult::valid();

        if item.id.is_empty() {
            result = result.add_error("id", "Item ID is required");
        } else if !item.id.chars().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || c == '_') {
            result = result.add_error("id", "Item ID must be lowercase with underscores only");
        }

        if item.name.is_empty() {
            result = result.add_warning("name", "Item name is empty");
        }

        if item.display_name.is_empty() {
            result = result.add_warning("display_name", "Display name is empty");
        }

        if item.max_stack_size < 1 || item.max_stack_size > 64 {
            result = result.add_error("max_stack_size", "Max stack size must be between 1 and 64");
        }

        if let Some(damage) = item.max_damage {
            if damage <= 0 {
                result = result.add_error("max_damage", "Max damage must be positive");
            }
        }

        for (idx, ench) in item.enchantments.iter().enumerate() {
            if ench.enchantment.is_empty() {
                result = result.add_error(&format!("enchantments[{idx}]"), "Enchantment name is required");
            }
            if ench.level < 1 {
                result = result.add_error(&format!("enchantments[{idx}].level"), "Enchantment level must be at least 1");
            }
        }

        for (idx, attr) in item.attributes.iter().enumerate() {
            if attr.attribute.is_empty() {
                result = result.add_error(&format!("attributes[{idx}]"), "Attribute name is required");
            }
            if attr.name.is_empty() {
                result = result.add_warning(&format!("attributes[{idx}].name"), "Attribute modifier name is empty");
            }
        }

        if let Some(food) = &item.food {
            if food.nutrition < 0 {
                result = result.add_error("food.nutrition", "Nutrition cannot be negative");
            }
            if food.saturation < 0.0 {
                result = result.add_error("food.saturation", "Saturation cannot be negative");
            }
            if food.eat_speed <= 0.0 {
                result = result.add_error("food.eat_speed", "Eat speed must be positive");
            }
            for (idx, effect) in food.effects.iter().enumerate() {
                if effect.effect.is_empty() {
                    result = result.add_error(&format!("food.effects[{idx}]"), "Effect name is required");
                }
                if effect.duration <= 0 {
                    result = result.add_error(&format!("food.effects[{idx}].duration"), "Duration must be positive");
                }
                if effect.probability < 0.0 || effect.probability > 1.0 {
                    result = result.add_error(&format!("food.effects[{idx}].probability"), "Probability must be between 0.0 and 1.0");
                }
            }
        }

        result
    }

    fn reset(&mut self) {
        *self.state.write() = ItemDesignerState::default();
    }

    fn get_state(&self) -> DesignerState {
        DesignerState::new(self.designer_type(), &*self.state.read()).unwrap()
    }
}

impl Default for ItemDesigner {
    fn default() -> Self {
        Self::new()
    }
}