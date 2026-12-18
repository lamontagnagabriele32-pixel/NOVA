//! Advancement Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AdvancementDesignerState {
    pub advancement: AdvancementConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AdvancementConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub description: String,
    pub icon: String,
    pub frame: AdvancementFrame,
    pub show_toast: bool,
    pub announce_to_chat: bool,
    pub hidden: bool,
    pub parent: Option<String>,
    pub criteria: Vec<AdvancementCriterion>,
    pub requirements: Vec<Vec<String>>,
    pub rewards: AdvancementRewards,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AdvancementFrame {
    Task,
    Challenge,
    Goal,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AdvancementCriterion {
    pub name: String,
    pub trigger: String,
    pub conditions: HashMap<String, serde_json::Value>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AdvancementRewards {
    pub experience: i32,
    pub loot: Vec<String>,
    pub recipes: Vec<String>,
    pub function: Option<String>,
}

impl Default for AdvancementDesignerState {
    fn default() -> Self {
        Self {
            advancement: AdvancementConfig::default(),
            dirty: false,
        }
    }
}

impl Default for AdvancementConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            description: String::new(),
            icon: "minecraft:diamond".to_string(),
            frame: AdvancementFrame::Task,
            show_toast: true,
            announce_to_chat: true,
            hidden: false,
            parent: None,
            criteria: Vec::new(),
            requirements: Vec::new(),
            rewards: AdvancementRewards::default(),
        }
    }
}

impl Default for AdvancementRewards {
    fn default() -> Self {
        Self {
            experience: 0,
            loot: Vec::new(),
            recipes: Vec::new(),
            function: None,
        }
    }
}

pub struct AdvancementDesigner {
    state: Arc<RwLock<AdvancementDesignerState>>,
}

impl AdvancementDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(AdvancementDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Advancement Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_display(ui);
            ui.add_space(16.0);

            self.show_criteria(ui);
            ui.add_space(16.0);

            self.show_requirements(ui);
            ui.add_space(16.0);

            self.show_rewards(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Advancement ID:");
            ui.text_edit_singleline(&mut state.advancement.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.advancement.name);
        });

        ui.horizontal(|ui| {
            ui.label("Parent (optional):");
            ui.text_edit_singleline(state.advancement.parent.get_or_insert_with(String::new));
        });

        state.dirty = true;
    }

    fn show_display(&mut self, ui: &mut Ui) {
        ui.heading("Display");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.advancement.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Description:");
            ui.text_edit_multiline(&mut state.advancement.description);
        });

        ui.horizontal(|ui| {
            ui.label("Icon:");
            ui.text_edit_singleline(&mut state.advancement.icon);
        });

        ui.horizontal(|ui| {
            ui.label("Frame:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.advancement.frame))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.advancement.frame, AdvancementFrame::Task, "Task");
                    ui.selectable_value(&mut state.advancement.frame, AdvancementFrame::Challenge, "Challenge");
                    ui.selectable_value(&mut state.advancement.frame, AdvancementFrame::Goal, "Goal");
                });
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.advancement.show_toast, "Show Toast");
            ui.checkbox(&mut state.advancement.announce_to_chat, "Announce to Chat");
            ui.checkbox(&mut state.advancement.hidden, "Hidden");
        });

        state.dirty = true;
    }

    fn show_criteria(&mut self, ui: &mut Ui) {
        ui.heading("Criteria");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Criterion").clicked() {
            state.advancement.criteria.push(AdvancementCriterion {
                name: String::new(),
                trigger: "minecraft:impossible".to_string(),
                conditions: HashMap::new(),
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, criterion) in state.advancement.criteria.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Criterion {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Name:");
                    ui.text_edit_singleline(&mut criterion.name);
                });

                ui.horizontal(|ui| {
                    ui.label("Trigger:");
                    ui.text_edit_singleline(&mut criterion.trigger);
                });

                ui.label("Conditions (JSON):");
                let mut cond_json = serde_json::to_string_pretty(&criterion.conditions).unwrap_or_default();
                ui.text_edit_multiline(&mut cond_json);
                if let Ok(parsed) = serde_json::from_str(&cond_json) {
                    criterion.conditions = parsed;
                }
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.advancement.criteria.remove(idx);
        }

        state.dirty = true;
    }

    fn show_requirements(&mut self, ui: &mut Ui) {
        ui.heading("Requirements");
        ui.separator();

        let mut state = self.state.write();

        ui.label("Requirements are arrays of criterion names that must all be met (AND logic). Each inner array is OR'd together.");

        if ui.button("Add Requirement Group").clicked() {
            state.advancement.requirements.push(Vec::new());
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, req_group) in state.advancement.requirements.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Requirement Group {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                let mut criterion_to_remove = None;
                for (crit_idx, crit_name) in req_group.iter_mut().enumerate() {
                    ui.horizontal(|ui| {
                        ui.label(format!("  Criterion {}:", crit_idx + 1));
                        if ui.button("✕").clicked() {
                            criterion_to_remove = Some(crit_idx);
                        }
                        ui.text_edit_singleline(crit_name);
                    });
                }

                if let Some(c_idx) = criterion_to_remove {
                    req_group.remove(c_idx);
                }

                if ui.button("Add Criterion").clicked() {
                    req_group.push(String::new());
                }
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.advancement.requirements.remove(idx);
        }

        state.dirty = true;
    }

    fn show_rewards(&mut self, ui: &mut Ui) {
        ui.heading("Rewards");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Experience:");
            ui.add(egui::DragValue::new(&mut state.advancement.rewards.experience).range(0..=10000));
        });

        ui.horizontal(|ui| {
            ui.label("Function (optional):");
            ui.text_edit_singleline(state.advancement.rewards.function.get_or_insert_with(String::new));
        });

        ui.label("Loot Tables:");
        if ui.button("Add Loot Table").clicked() {
            state.advancement.rewards.loot.push(String::new());
        }

        let mut loot_to_remove = None;
        for (idx, loot) in state.advancement.rewards.loot.iter_mut().enumerate() {
            ui.horizontal(|ui| {
                ui.label(format!("  {}", idx + 1));
                if ui.button("✕").clicked() {
                    loot_to_remove = Some(idx);
                }
                ui.text_edit_singleline(loot);
            });
        }
        if let Some(idx) = loot_to_remove {
            state.advancement.rewards.loot.remove(idx);
        }

        ui.label("Recipes:");
        if ui.button("Add Recipe").clicked() {
            state.advancement.rewards.recipes.push(String::new());
        }

        let mut recipe_to_remove = None;
        for (idx, recipe) in state.advancement.rewards.recipes.iter_mut().enumerate() {
            ui.horizontal(|ui| {
                ui.label(format!("  {}", idx + 1));
                if ui.button("✕").clicked() {
                    recipe_to_remove = Some(idx);
                }
                ui.text_edit_singleline(recipe);
            });
        }
        if let Some(idx) = recipe_to_remove {
            state.advancement.rewards.recipes.remove(idx);
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let a = &state.advancement;

        let mut result = format!(
            r#"advancement {} {{
    display_name = "{}"
    description = "{}"
    icon = "{}"
    frame = {:?}
    show_toast = {}
    announce_to_chat = {}
    hidden = {}
"#,
            a.id, a.display_name, a.description, a.icon, a.frame,
            a.show_toast, a.announce_to_chat, a.hidden
        );

        if let Some(parent) = &a.parent {
            if !parent.is_empty() {
                result.push_str(&format!("    parent = \"{}\"\n", parent));
            }
        }

        if !a.criteria.is_empty() {
            result.push_str("    criteria = [\n");
            for c in &a.criteria {
                result.push_str(&format!("        {{ name = \"{}\", trigger = \"{}\" }},\n", c.name, c.trigger));
            }
            result.push_str("    ]\n");
        }

        if !a.requirements.is_empty() {
            result.push_str("    requirements = [\n");
            for req in &a.requirements {
                result.push_str(&format!("        [{}]\n", req.iter().map(|s| format!("\"{}\"", s)).collect::<Vec<_>>().join(", ")));
            }
            result.push_str("    ]\n");
        }

        if a.rewards.experience > 0 || !a.rewards.loot.is_empty() || !a.rewards.recipes.is_empty() || a.rewards.function.is_some() {
            result.push_str("    rewards = {\n");
            if a.rewards.experience > 0 {
                result.push_str(&format!("        experience = {}\n", a.rewards.experience));
            }
            if !a.rewards.loot.is_empty() {
                result.push_str(&format!("        loot = [{}]\n", a.rewards.loot.iter().map(|s| format!("\"{}\"", s)).collect::<Vec<_>>().join(", ")));
            }
            if !a.rewards.recipes.is_empty() {
                result.push_str(&format!("        recipes = [{}]\n", a.rewards.recipes.iter().map(|s| format!("\"{}\"", s)).collect::<Vec<_>>().join(", ")));
            }
            if let Some(func) = &a.rewards.function {
                if !func.is_empty() {
                    result.push_str(&format!("        function = \"{}\"\n", func));
                }
            }
            result.push_str("    }\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for AdvancementDesigner {
    fn default() -> Self {
        Self::new()
    }
}