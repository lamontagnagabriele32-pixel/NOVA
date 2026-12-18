//! Predicate Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PredicateDesignerState {
    pub predicate: PredicateConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PredicateConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub predicate_type: PredicateType,
    pub conditions: Vec<PredicateCondition>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PredicateType {
    Block,
    Entity,
    Item,
    Player,
    Damage,
    Loot,
    Advancement,
    Recipe,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PredicateCondition {
    pub condition_type: String,
    pub parameters: HashMap<String, serde_json::Value>,
    pub inverted: bool,
}

impl Default for PredicateDesignerState {
    fn default() -> Self {
        Self {
            predicate: PredicateConfig::default(),
            dirty: false,
        }
    }
}

impl Default for PredicateConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            predicate_type: PredicateType::Entity,
            conditions: Vec::new(),
        }
    }
}

pub struct PredicateDesigner {
    state: Arc<RwLock<PredicateDesignerState>>,
}

impl PredicateDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(PredicateDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Predicate Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_conditions(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Predicate ID:");
            ui.text_edit_singleline(&mut state.predicate.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.predicate.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.predicate.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Predicate Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.predicate.predicate_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.predicate.predicate_type, PredicateType::Block, "Block");
                    ui.selectable_value(&mut state.predicate.predicate_type, PredicateType::Entity, "Entity");
                    ui.selectable_value(&mut state.predicate.predicate_type, PredicateType::Item, "Item");
                    ui.selectable_value(&mut state.predicate.predicate_type, PredicateType::Player, "Player");
                    ui.selectable_value(&mut state.predicate.predicate_type, PredicateType::Damage, "Damage");
                    ui.selectable_value(&mut state.predicate.predicate_type, PredicateType::Loot, "Loot");
                    ui.selectable_value(&mut state.predicate.predicate_type, PredicateType::Advancement, "Advancement");
                    ui.selectable_value(&mut state.predicate.predicate_type, PredicateType::Recipe, "Recipe");
                });
        });

        state.dirty = true;
    }

    fn show_conditions(&mut self, ui: &mut Ui) {
        ui.heading("Conditions");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Condition").clicked() {
            state.predicate.conditions.push(PredicateCondition {
                condition_type: "minecraft:entity_properties".to_string(),
                parameters: HashMap::new(),
                inverted: false,
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, condition) in state.predicate.conditions.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Condition {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Condition Type:");
                    ui.text_edit_singleline(&mut condition.condition_type);
                });

                ui.horizontal(|ui| {
                    ui.checkbox(&mut condition.inverted, "Inverted");
                });

                ui.label("Parameters (JSON):");
                let mut params_json = serde_json::to_string_pretty(&condition.parameters).unwrap_or_default();
                ui.text_edit_multiline(&mut params_json);
                if let Ok(parsed) = serde_json::from_str(&params_json) {
                    condition.parameters = parsed;
                }
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.predicate.conditions.remove(idx);
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let pred = &state.predicate;

        let mut result = format!(
            r#"predicate {} {{
    display_name = "{}"
    type = {:?}
    conditions = [
"#,
            pred.id, pred.display_name, pred.predicate_type
        );

        for condition in &pred.conditions {
            result.push_str(&format!(
                "        {{ type = \"{}\", inverted = {} }},\n",
                condition.condition_type, condition.inverted
            ));
        }

        result.push_str("    ]\n");
        result.push_str("}\n");
        result
    }
}

impl Default for PredicateDesigner {
    fn default() -> Self {
        Self::new()
    }
}