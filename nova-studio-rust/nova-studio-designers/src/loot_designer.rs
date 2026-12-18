//! Loot Table Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LootDesignerState {
    pub loot_table: LootTableConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LootTableConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub pool_type: LootPoolType,
    pub pools: Vec<LootPool>,
    pub functions: Vec<LootFunction>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum LootPoolType {
    Entity,
    Block,
    Chest,
    Fishing,
    Gift,
    Barter,
    Command,
    AdvancementReward,
    PiglinBarter,
    Shearing,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LootPool {
    pub name: String,
    pub rolls: RollRange,
    pub bonus_rolls: f32,
    pub entries: Vec<LootEntry>,
    pub conditions: Vec<LootCondition>,
    pub functions: Vec<LootFunction>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct RollRange {
    pub min: f32,
    pub max: f32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LootEntry {
    pub entry_type: LootEntryType,
    pub name: String,
    pub weight: i32,
    pub quality: i32,
    pub functions: Vec<LootFunction>,
    pub children: Vec<LootEntry>,
    pub conditions: Vec<LootCondition>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum LootEntryType {
    Item,
    LootTable,
    Sequence,
    Alternatives,
    Group,
    Empty,
    Dynamic,
    Tag,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LootCondition {
    pub condition_type: String,
    pub parameters: HashMap<String, serde_json::Value>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LootFunction {
    pub function_type: String,
    pub parameters: HashMap<String, serde_json::Value>,
}

impl Default for LootDesignerState {
    fn default() -> Self {
        Self {
            loot_table: LootTableConfig::default(),
            dirty: false,
        }
    }
}

impl Default for LootTableConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            pool_type: LootPoolType::Block,
            pools: Vec::new(),
            functions: Vec::new(),
        }
    }
}

impl Default for LootPool {
    fn default() -> Self {
        Self {
            name: String::new(),
            rolls: RollRange { min: 1.0, max: 1.0 },
            bonus_rolls: 0.0,
            entries: Vec::new(),
            conditions: Vec::new(),
            functions: Vec::new(),
        }
    }
}

impl Default for RollRange {
    fn default() -> Self {
        Self { min: 1.0, max: 1.0 }
    }
}

impl Default for LootEntry {
    fn default() -> Self {
        Self {
            entry_type: LootEntryType::Item,
            name: String::new(),
            weight: 1,
            quality: 0,
            functions: Vec::new(),
            children: Vec::new(),
            conditions: Vec::new(),
        }
    }
}

pub struct LootDesigner {
    state: Arc<RwLock<LootDesignerState>>,
}

impl LootDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(LootDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Loot Table Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_pools(ui);
            ui.add_space(16.0);

            self.show_global_functions(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Loot Table ID:");
            ui.text_edit_singleline(&mut state.loot_table.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.loot_table.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.loot_table.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Pool Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.loot_table.pool_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::Entity, "Entity");
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::Block, "Block");
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::Chest, "Chest");
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::Fishing, "Fishing");
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::Gift, "Gift");
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::Barter, "Barter");
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::Command, "Command");
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::AdvancementReward, "Advancement Reward");
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::PiglinBarter, "Piglin Barter");
                    ui.selectable_value(&mut state.loot_table.pool_type, LootPoolType::Shearing, "Shearing");
                });
        });

        state.dirty = true;
    }

    fn show_pools(&mut self, ui: &mut Ui) {
        ui.heading("Loot Pools");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Pool").clicked() {
            state.loot_table.pools.push(LootPool::default());
        }

        ui.add_space(8.0);

        let mut pool_to_remove = None;
        for (pool_idx, pool) in state.loot_table.pools.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.heading(format!("Pool {}", pool_idx + 1));
                    if ui.button("✕").clicked() {
                        pool_to_remove = Some(pool_idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Pool Name:");
                    ui.text_edit_singleline(&mut pool.name);
                });

                ui.horizontal(|ui| {
                    ui.label("Rolls Min:");
                    ui.add(egui::DragValue::new(&mut pool.rolls.min).speed(0.1).range(0.0..=100.0));
                    ui.label("Rolls Max:");
                    ui.add(egui::DragValue::new(&mut pool.rolls.max).speed(0.1).range(0.0..=100.0));
                    ui.label("Bonus Rolls:");
                    ui.add(egui::DragValue::new(&mut pool.bonus_rolls).speed(0.1).range(0.0..=100.0));
                });

                // Entries
                ui.separator();
                ui.label("Entries:");

                if ui.button("Add Entry").clicked() {
                    pool.entries.push(LootEntry::default());
                }

                let mut entry_to_remove = None;
                for (entry_idx, entry) in pool.entries.iter_mut().enumerate() {
                    ui.group(|ui| {
                        ui.horizontal(|ui| {
                            ui.label(format!("Entry {}", entry_idx + 1));
                            if ui.button("✕").clicked() {
                                entry_to_remove = Some(entry_idx);
                            }
                        });

                        ui.horizontal(|ui| {
                            ui.label("Entry Type:");
                            egui::ComboBox::from_label("")
                                .selected_text(format!("{:?}", entry.entry_type))
                                .show_ui(ui, |ui| {
                                    ui.selectable_value(&mut entry.entry_type, LootEntryType::Item, "Item");
                                    ui.selectable_value(&mut entry.entry_type, LootEntryType::LootTable, "Loot Table");
                                    ui.selectable_value(&mut entry.entry_type, LootEntryType::Sequence, "Sequence");
                                    ui.selectable_value(&mut entry.entry_type, LootEntryType::Alternatives, "Alternatives");
                                    ui.selectable_value(&mut entry.entry_type, LootEntryType::Group, "Group");
                                    ui.selectable_value(&mut entry.entry_type, LootEntryType::Empty, "Empty");
                                    ui.selectable_value(&mut entry.entry_type, LootEntryType::Dynamic, "Dynamic");
                                    ui.selectable_value(&mut entry.entry_type, LootEntryType::Tag, "Tag");
                                });
                        });

                        ui.horizontal(|ui| {
                            ui.label("Name/Item:");
                            ui.text_edit_singleline(&mut entry.name);
                        });

                        ui.horizontal(|ui| {
                            ui.label("Weight:");
                            ui.add(egui::DragValue::new(&mut entry.weight).range(1..=10000));
                            ui.label("Quality:");
                            ui.add(egui::DragValue::new(&mut entry.quality).range(-100..=100));
                        });
                    });
                    ui.add_space(8.0);
                }

                if let Some(idx) = entry_to_remove {
                    pool.entries.remove(idx);
                }

                // Pool conditions
                ui.separator();
                ui.label("Pool Conditions:");
                if ui.button("Add Condition").clicked() {
                    pool.conditions.push(LootCondition {
                        condition_type: "minecraft:random_chance".to_string(),
                        parameters: HashMap::new(),
                    });
                }

                let mut cond_to_remove = None;
                for (cond_idx, cond) in pool.conditions.iter_mut().enumerate() {
                    ui.horizontal(|ui| {
                        ui.label(format!("Condition {}:", cond_idx + 1));
                        if ui.button("✕").clicked() {
                            cond_to_remove = Some(cond_idx);
                        }
                        ui.text_edit_singleline(&mut cond.condition_type);
                    });
                }
                if let Some(idx) = cond_to_remove {
                    pool.conditions.remove(idx);
                }
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = pool_to_remove {
            state.loot_table.pools.remove(idx);
        }

        state.dirty = true;
    }

    fn show_global_functions(&mut self, ui: &mut Ui) {
        ui.heading("Global Functions");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Function").clicked() {
            state.loot_table.functions.push(LootFunction {
                function_type: "minecraft:set_count".to_string(),
                parameters: HashMap::new(),
            });
        }

        let mut func_to_remove = None;
        for (func_idx, func) in state.loot_table.functions.iter_mut().enumerate() {
            ui.horizontal(|ui| {
                ui.label(format!("Function {}:", func_idx + 1));
                if ui.button("✕").clicked() {
                    func_to_remove = Some(func_idx);
                }
                ui.text_edit_singleline(&mut func.function_type);
            });
        }

        if let Some(idx) = func_to_remove {
            state.loot_table.functions.remove(idx);
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let lt = &state.loot_table;

        let mut result = format!(
            r#"loot_table {} {{
    display_name = "{}"
    type = {:?}
"#,
            lt.id, lt.display_name, lt.pool_type
        );

        for pool in &lt.pools {
            result.push_str(&format!(
                r#"    pool {} {{
        rolls = {}..{}
        bonus_rolls = {}
"#,
                pool.name, pool.rolls.min, pool.rolls.max, pool.bonus_rolls
            ));

            if !pool.entries.is_empty() {
                result.push_str("        entries = [\n");
                for entry in &pool.entries {
                    result.push_str(&format!(
                        "            {{ type = {:?}, name = \"{}\", weight = {}, quality = {} }},\n",
                        entry.entry_type, entry.name, entry.weight, entry.quality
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

impl Default for LootDesigner {
    fn default() -> Self {
        Self::new()
    }
}