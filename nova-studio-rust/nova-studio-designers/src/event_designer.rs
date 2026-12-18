//! Event Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EventDesignerState {
    pub event: EventConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EventConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub description: String,
    pub event_type: EventType,
    pub priority: EventPriority,
    pub conditions: Vec<EventCondition>,
    pub actions: Vec<EventAction>,
    pub cancelable: bool,
    pub async_execution: bool,
    pub cooldown: i32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EventType {
    BlockBreak,
    BlockPlace,
    BlockInteract,
    EntityInteract,
    EntityDamage,
    EntityDeath,
    EntitySpawn,
    PlayerJoin,
    PlayerQuit,
    PlayerChat,
    PlayerCommand,
    PlayerInteract,
    PlayerMove,
    InventoryClick,
    InventoryClose,
    InventoryOpen,
    CropGrow,
    CropHarvest,
    EntityBreed,
    EntityTame,
    ProjectileLaunch,
    ProjectileHit,
    Explosion,
    FireSpread,
    LiquidFlow,
    RedstoneChange,
    Custom,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EventPriority {
    Lowest,
    Low,
    Normal,
    High,
    Highest,
    Monitor,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EventCondition {
    pub condition_type: String,
    pub parameters: HashMap<String, serde_json::Value>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EventAction {
    pub action_type: ActionType,
    pub target: String,
    pub parameters: HashMap<String, serde_json::Value>,
    pub delay: i32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ActionType {
    RunCommand,
    RunFunction,
    SendMessage,
    PlaySound,
    SpawnParticle,
    GiveItem,
    SetBlock,
    DamageEntity,
    HealEntity,
    TeleportEntity,
    AddEffect,
    RemoveEffect,
    SetGameRule,
    TriggerAdvancement,
    ModifyScoreboard,
    Custom,
}

impl Default for EventDesignerState {
    fn default() -> Self {
        Self {
            event: EventConfig::default(),
            dirty: false,
        }
    }
}

impl Default for EventConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            description: String::new(),
            event_type: EventType::Custom,
            priority: EventPriority::Normal,
            conditions: Vec::new(),
            actions: Vec::new(),
            cancelable: false,
            async_execution: false,
            cooldown: 0,
        }
    }
}

pub struct EventDesigner {
    state: Arc<RwLock<EventDesignerState>>,
}

impl EventDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(EventDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Event Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_conditions(ui);
            ui.add_space(16.0);

            self.show_actions(ui);
            ui.add_space(16.0);

            self.show_settings(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Event ID:");
            ui.text_edit_singleline(&mut state.event.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.event.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.event.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Description:");
            ui.text_edit_multiline(&mut state.event.description);
        });

        ui.horizontal(|ui| {
            ui.label("Event Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.event.event_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.event.event_type, EventType::BlockBreak, "Block Break");
                    ui.selectable_value(&mut state.event.event_type, EventType::BlockPlace, "Block Place");
                    ui.selectable_value(&mut state.event.event_type, EventType::BlockInteract, "Block Interact");
                    ui.selectable_value(&mut state.event.event_type, EventType::EntityInteract, "Entity Interact");
                    ui.selectable_value(&mut state.event.event_type, EventType::EntityDamage, "Entity Damage");
                    ui.selectable_value(&mut state.event.event_type, EventType::EntityDeath, "Entity Death");
                    ui.selectable_value(&mut state.event.event_type, EventType::EntitySpawn, "Entity Spawn");
                    ui.selectable_value(&mut state.event.event_type, EventType::PlayerJoin, "Player Join");
                    ui.selectable_value(&mut state.event.event_type, EventType::PlayerQuit, "Player Quit");
                    ui.selectable_value(&mut state.event.event_type, EventType::PlayerChat, "Player Chat");
                    ui.selectable_value(&mut state.event.event_type, EventType::PlayerCommand, "Player Command");
                    ui.selectable_value(&mut state.event.event_type, EventType::PlayerInteract, "Player Interact");
                    ui.selectable_value(&mut state.event.event_type, EventType::PlayerMove, "Player Move");
                    ui.selectable_value(&mut state.event.event_type, EventType::InventoryClick, "Inventory Click");
                    ui.selectable_value(&mut state.event.event_type, EventType::CropGrow, "Crop Grow");
                    ui.selectable_value(&mut state.event.event_type, EventType::EntityBreed, "Entity Breed");
                    ui.selectable_value(&mut state.event.event_type, EventType::ProjectileLaunch, "Projectile Launch");
                    ui.selectable_value(&mut state.event.event_type, EventType::Explosion, "Explosion");
                    ui.selectable_value(&mut state.event.event_type, EventType::Custom, "Custom");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Priority:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.event.priority))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.event.priority, EventPriority::Lowest, "Lowest");
                    ui.selectable_value(&mut state.event.priority, EventPriority::Low, "Low");
                    ui.selectable_value(&mut state.event.priority, EventPriority::Normal, "Normal");
                    ui.selectable_value(&mut state.event.priority, EventPriority::High, "High");
                    ui.selectable_value(&mut state.event.priority, EventPriority::Highest, "Highest");
                    ui.selectable_value(&mut state.event.priority, EventPriority::Monitor, "Monitor");
                });
        });

        state.dirty = true;
    }

    fn show_conditions(&mut self, ui: &mut Ui) {
        ui.heading("Conditions");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Condition").clicked() {
            state.event.conditions.push(EventCondition {
                condition_type: "minecraft:entity_properties".to_string(),
                parameters: HashMap::new(),
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, condition) in state.event.conditions.iter_mut().enumerate() {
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
            state.event.conditions.remove(idx);
        }

        state.dirty = true;
    }

    fn show_actions(&mut self, ui: &mut Ui) {
        ui.heading("Actions");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Action").clicked() {
            state.event.actions.push(EventAction {
                action_type: ActionType::RunCommand,
                target: String::new(),
                parameters: HashMap::new(),
                delay: 0,
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, action) in state.event.actions.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Action {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Action Type:");
                    egui::ComboBox::from_label("")
                        .selected_text(format!("{:?}", action.action_type))
                        .show_ui(ui, |ui| {
                            ui.selectable_value(&mut action.action_type, ActionType::RunCommand, "Run Command");
                            ui.selectable_value(&mut action.action_type, ActionType::RunFunction, "Run Function");
                            ui.selectable_value(&mut action.action_type, ActionType::SendMessage, "Send Message");
                            ui.selectable_value(&mut action.action_type, ActionType::PlaySound, "Play Sound");
                            ui.selectable_value(&mut action.action_type, ActionType::SpawnParticle, "Spawn Particle");
                            ui.selectable_value(&mut action.action_type, ActionType::GiveItem, "Give Item");
                            ui.selectable_value(&mut action.action_type, ActionType::SetBlock, "Set Block");
                            ui.selectable_value(&mut action.action_type, ActionType::DamageEntity, "Damage Entity");
                            ui.selectable_value(&mut action.action_type, ActionType::HealEntity, "Heal Entity");
                            ui.selectable_value(&mut action.action_type, ActionType::TeleportEntity, "Teleport Entity");
                            ui.selectable_value(&mut action.action_type, ActionType::AddEffect, "Add Effect");
                            ui.selectable_value(&mut action.action_type, ActionType::RemoveEffect, "Remove Effect");
                            ui.selectable_value(&mut action.action_type, ActionType::TriggerAdvancement, "Trigger Advancement");
                            ui.selectable_value(&mut action.action_type, ActionType::Custom, "Custom");
                        });
                });

                ui.horizontal(|ui| {
                    ui.label("Target:");
                    ui.text_edit_singleline(&mut action.target);
                    ui.label("Delay (ticks):");
                    ui.add(egui::DragValue::new(&mut action.delay).range(0..=10000));
                });

                ui.label("Parameters (JSON):");
                let mut params_json = serde_json::to_string_pretty(&action.parameters).unwrap_or_default();
                ui.text_edit_multiline(&mut params_json);
                if let Ok(parsed) = serde_json::from_str(&params_json) {
                    action.parameters = parsed;
                }
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.event.actions.remove(idx);
        }

        state.dirty = true;
    }

    fn show_settings(&mut self, ui: &mut Ui) {
        ui.heading("Settings");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.event.cancelable, "Cancelable");
            ui.checkbox(&mut state.event.async_execution, "Async Execution");
        });

        ui.horizontal(|ui| {
            ui.label("Cooldown (ticks):");
            ui.add(egui::DragValue::new(&mut state.event.cooldown).range(0..=10000));
        });

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let e = &state.event;

        let mut result = format!(
            r#"event {} {{
    display_name = "{}"
    description = "{}"
    type = {:?}
    priority = {:?}
    cancelable = {}
    async_execution = {}
    cooldown = {}
"#,
            e.id, e.display_name, e.description, e.event_type, e.priority,
            e.cancelable, e.async_execution, e.cooldown
        );

        if !e.conditions.is_empty() {
            result.push_str("    conditions = [\n");
            for cond in &e.conditions {
                result.push_str(&format!("        {{ type = \"{}\" }},\n", cond.condition_type));
            }
            result.push_str("    ]\n");
        }

        if !e.actions.is_empty() {
            result.push_str("    actions = [\n");
            for action in &e.actions {
                result.push_str(&format!(
                    "        {{ type = {:?}, target = \"{}\", delay = {} }},\n",
                    action.action_type, action.target, action.delay
                ));
            }
            result.push_str("    ]\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for EventDesigner {
    fn default() -> Self {
        Self::new()
    }
}