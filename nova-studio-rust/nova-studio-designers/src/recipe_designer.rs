//! Recipe Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct RecipeDesignerState {
    pub recipe: RecipeConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct RecipeConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub recipe_type: RecipeType,
    pub category: String,
    pub group: Option<String>,
    pub ingredients: Vec<RecipeIngredient>,
    pub result: RecipeResult,
    pub pattern: Vec<String>,
    pub key: HashMap<String, RecipeIngredient>,
    pub experience: f32,
    pub cooking_time: i32,
    pub show_notification: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RecipeType {
    CraftingShaped,
    CraftingShapeless,
    Smelting,
    Blasting,
    Smoking,
    CampfireCooking,
    Stonecutting,
    Smithing,
    Custom,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct RecipeIngredient {
    pub item: String,
    pub tag: Option<String>,
    pub count: i32,
    pub nbt: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct RecipeResult {
    pub item: String,
    pub count: i32,
    pub nbt: Option<String>,
}

impl Default for RecipeDesignerState {
    fn default() -> Self {
        Self {
            recipe: RecipeConfig::default(),
            dirty: false,
        }
    }
}

impl Default for RecipeConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            recipe_type: RecipeType::CraftingShaped,
            category: "misc".to_string(),
            group: None,
            ingredients: Vec::new(),
            result: RecipeResult::default(),
            pattern: Vec::new(),
            key: HashMap::new(),
            experience: 0.0,
            cooking_time: 200,
            show_notification: true,
        }
    }
}

impl Default for RecipeIngredient {
    fn default() -> Self {
        Self {
            item: String::new(),
            tag: None,
            count: 1,
            nbt: None,
        }
    }
}

impl Default for RecipeResult {
    fn default() -> Self {
        Self {
            item: String::new(),
            count: 1,
            nbt: None,
        }
    }
}

pub struct RecipeDesigner {
    state: Arc<RwLock<RecipeDesignerState>>,
}

impl RecipeDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(RecipeDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Recipe Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_result(ui);
            ui.add_space(16.0);

            self.show_ingredients(ui);
            ui.add_space(16.0);

            if matches!(self.state.read().recipe.recipe_type, RecipeType::CraftingShaped) {
                self.show_pattern(ui);
                ui.add_space(16.0);
            }

            self.show_advanced(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Recipe ID:");
            ui.text_edit_singleline(&mut state.recipe.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.recipe.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.recipe.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Recipe Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.recipe.recipe_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.recipe.recipe_type, RecipeType::CraftingShaped, "Crafting Shaped");
                    ui.selectable_value(&mut state.recipe.recipe_type, RecipeType::CraftingShapeless, "Crafting Shapeless");
                    ui.selectable_value(&mut state.recipe.recipe_type, RecipeType::Smelting, "Smelting");
                    ui.selectable_value(&mut state.recipe.recipe_type, RecipeType::Blasting, "Blasting");
                    ui.selectable_value(&mut state.recipe.recipe_type, RecipeType::Smoking, "Smoking");
                    ui.selectable_value(&mut state.recipe.recipe_type, RecipeType::CampfireCooking, "Campfire Cooking");
                    ui.selectable_value(&mut state.recipe.recipe_type, RecipeType::Stonecutting, "Stonecutting");
                    ui.selectable_value(&mut state.recipe.recipe_type, RecipeType::Smithing, "Smithing");
                    ui.selectable_value(&mut state.recipe.recipe_type, RecipeType::Custom, "Custom");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Category:");
            ui.text_edit_singleline(&mut state.recipe.category);
        });

        ui.horizontal(|ui| {
            ui.label("Group (optional):");
            ui.text_edit_singleline(state.recipe.group.get_or_insert_with(String::new));
        });

        state.dirty = true;
    }

    fn show_result(&mut self, ui: &mut Ui) {
        ui.heading("Result");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Result Item:");
            ui.text_edit_singleline(&mut state.recipe.result.item);
        });

        ui.horizontal(|ui| {
            ui.label("Count:");
            ui.add(egui::DragValue::new(&mut state.recipe.result.count).range(1..=64));
        });

        ui.horizontal(|ui| {
            ui.label("NBT (optional):");
            ui.text_edit_singleline(state.recipe.result.nbt.get_or_insert_with(String::new));
        });

        state.dirty = true;
    }

    fn show_ingredients(&mut self, ui: &mut Ui) {
        ui.heading("Ingredients");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Ingredient").clicked() {
            state.recipe.ingredients.push(RecipeIngredient::default());
        }

        ui.add_space(8.0);

        let is_shaped = matches!(state.recipe.recipe_type, RecipeType::CraftingShaped);

        let mut to_remove = None;
        for (idx, ing) in state.recipe.ingredients.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Ingredient {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Item:");
                    ui.text_edit_singleline(&mut ing.item);
                });

                ui.horizontal(|ui| {
                    ui.label("Tag (optional):");
                    ui.text_edit_singleline(ing.tag.get_or_insert_with(String::new));
                });

                ui.horizontal(|ui| {
                    ui.label("Count:");
                    ui.add(egui::DragValue::new(&mut ing.count).range(1..=64));
                });

                if is_shaped {
                    ui.horizontal(|ui| {
                        ui.label("Pattern Key (single char):");
                        ui.text_edit_singleline(&mut ing.item); // Using item field as key for shaped
                    });
                }

                ui.horizontal(|ui| {
                    ui.label("NBT (optional):");
                    ui.text_edit_singleline(ing.nbt.get_or_insert_with(String::new));
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.recipe.ingredients.remove(idx);
        }

        state.dirty = true;
    }

    fn show_pattern(&mut self, ui: &mut Ui) {
        ui.heading("Crafting Pattern (3x3)");
        ui.separator();

        let mut state = self.state.write();

        ui.label("Enter pattern rows (use space for empty, key chars for ingredients):");

        // Ensure we have 3 rows
        while state.recipe.pattern.len() < 3 {
            state.recipe.pattern.push("   ".to_string());
        }

        let mut to_remove = None;
        for (idx, row) in state.recipe.pattern.iter_mut().enumerate() {
            ui.horizontal(|ui| {
                ui.label(format!("Row {}:", idx + 1));
                ui.text_edit_singleline(row);
                if ui.button("✕").clicked() {
                    to_remove = Some(idx);
                }
            });
        }

        if let Some(idx) = to_remove {
            state.recipe.pattern.remove(idx);
        }

        if state.recipe.pattern.len() < 3 {
            if ui.button("Add Row").clicked() {
                state.recipe.pattern.push("   ".to_string());
            }
        }

        ui.add_space(8.0);
        ui.label("Key Mapping:");

        // Show key mapping based on ingredients
        for (key_char, ing) in &state.recipe.key {
            ui.horizontal(|ui| {
                ui.label(format!("'{}' -> {}", key_char, ing.item));
            });
        }

        state.dirty = true;
    }

    fn show_advanced(&mut self, ui: &mut Ui) {
        ui.heading("Advanced");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Experience:");
            ui.add(egui::DragValue::new(&mut state.recipe.experience).speed(0.01).range(0.0..=100.0));
        });

        if matches!(state.recipe.recipe_type, RecipeType::Smelting | RecipeType::Blasting | RecipeType::Smoking | RecipeType::CampfireCooking) {
            ui.horizontal(|ui| {
                ui.label("Cooking Time (ticks):");
                ui.add(egui::DragValue::new(&mut state.recipe.cooking_time).range(1..=10000));
            });
        }

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.recipe.show_notification, "Show Notification");
        });

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let r = &state.recipe;

        let mut result = format!(
            r#"recipe {} {{
    display_name = "{}"
    type = {:?}
    category = "{}"
"#,
            r.id, r.display_name, r.recipe_type, r.category
        );

        if let Some(group) = &r.group {
            if !group.is_empty() {
                result.push_str(&format!("    group = \"{}\"\n", group));
            }
        }

        result.push_str(&format!("    result = {{ item = \"{}\", count = {} }}\n", r.result.item, r.result.count));

        if let Some(nbt) = &r.result.nbt {
            if !nbt.is_empty() {
                result.push_str(&format!("    result_nbt = \"{}\"\n", nbt));
            }
        }

        match r.recipe_type {
            RecipeType::CraftingShaped => {
                if !r.pattern.is_empty() {
                    result.push_str("    pattern = [\n");
                    for row in &r.pattern {
                        result.push_str(&format!("        \"{}\",\n", row));
                    }
                    result.push_str("    ]\n");
                }

                if !r.key.is_empty() {
                    result.push_str("    key = {\n");
                    for (key, ing) in &r.key {
                        result.push_str(&format!("        \"{}\" = {{ item = \"{}\" }},\n", key, ing.item));
                    }
                    result.push_str("    }\n");
                }
            },
            RecipeType::CraftingShapeless => {
                if !r.ingredients.is_empty() {
                    result.push_str("    ingredients = [\n");
                    for ing in &r.ingredients {
                        result.push_str(&format!("        {{ item = \"{}\", count = {} }},\n", ing.item, ing.count));
                    }
                    result.push_str("    ]\n");
                }
            },
            RecipeType::Smelting | RecipeType::Blasting | RecipeType::Smoking | RecipeType::CampfireCooking => {
                if !r.ingredients.is_empty() {
                    let ing = &r.ingredients[0];
                    result.push_str(&format!("    ingredient = {{ item = \"{}\" }}\n", ing.item));
                }
                result.push_str(&format!("    cooking_time = {}\n", r.cooking_time));
                result.push_str(&format!("    experience = {}\n", r.experience));
            },
            RecipeType::Stonecutting => {
                if !r.ingredients.is_empty() {
                    let ing = &r.ingredients[0];
                    result.push_str(&format!("    ingredient = {{ item = \"{}\" }}\n", ing.item));
                }
            },
            RecipeType::Smithing => {
                if r.ingredients.len() >= 2 {
                    result.push_str(&format!("    base = {{ item = \"{}\" }}\n", r.ingredients[0].item));
                    result.push_str(&format!("    addition = {{ item = \"{}\" }}\n", r.ingredients[1].item));
                    result.push_str(&format!("    template = {{ item = \"{}\" }}\n", r.ingredients.get(2).map(|i| i.item.as_str()).unwrap_or("")));
                }
            },
            _ => {}
        }

        result.push_str("}\n");
        result
    }
}

impl Default for RecipeDesigner {
    fn default() -> Self {
        Self::new()
    }
}