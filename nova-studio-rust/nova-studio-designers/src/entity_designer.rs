//! Entity Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EntityDesignerState {
    pub entity: EntityConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EntityConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub entity_type: EntityType,
    pub width: f32,
    pub height: f32,
    pub health: f32,
    pub movement_speed: f32,
    pub attack_damage: f32,
    pub armor: f32,
    pub armor_toughness: f32,
    pub knockback_resistance: f32,
    pub follow_range: f32,
    pub spawn_egg: Option<SpawnEggConfig>,
    pub loot_table: Option<String>,
    pub attributes: Vec<EntityAttribute>,
    pub goals: Vec<AIGoal>,
    pub spawn_conditions: SpawnConditions,
    pub sounds: EntitySounds,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EntityType {
    Monster,
    Animal,
    WaterAnimal,
    Ambient,
    Misc,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SpawnEggConfig {
    pub primary_color: u32,
    pub secondary_color: u32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EntityAttribute {
    pub attribute: String,
    pub name: String,
    pub value: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AIGoal {
    pub priority: i32,
    pub goal_type: String,
    pub parameters: HashMap<String, serde_json::Value>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SpawnConditions {
    pub biome_categories: Vec<String>,
    pub min_light_level: i32,
    pub max_light_level: i32,
    pub min_y: i32,
    pub max_y: i32,
    pub spawn_weight: i32,
    pub min_group_size: i32,
    pub max_group_size: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct EntitySounds {
    pub ambient: Option<String>,
    pub hurt: Option<String>,
    pub death: Option<String>,
    pub step: Option<String>,
}

impl Default for EntityDesignerState {
    fn default() -> Self {
        Self {
            entity: EntityConfig::default(),
            dirty: false,
        }
    }
}

impl Default for EntityConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            entity_type: EntityType::Monster,
            width: 0.6,
            height: 1.8,
            health: 20.0,
            movement_speed: 0.25,
            attack_damage: 2.0,
            armor: 0.0,
            armor_toughness: 0.0,
            knockback_resistance: 0.0,
            follow_range: 32.0,
            spawn_egg: Some(SpawnEggConfig::default()),
            loot_table: None,
            attributes: Vec::new(),
            goals: Vec::new(),
            spawn_conditions: SpawnConditions::default(),
            sounds: EntitySounds::default(),
        }
    }
}

impl Default for SpawnEggConfig {
    fn default() -> Self {
        Self {
            primary_color: 0xFF0000,
            secondary_color: 0x00FF00,
        }
    }
}

impl Default for SpawnConditions {
    fn default() -> Self {
        Self {
            biome_categories: Vec::new(),
            min_light_level: 0,
            max_light_level: 15,
            min_y: 0,
            max_y: 256,
            spawn_weight: 10,
            min_group_size: 1,
            max_group_size: 4,
        }
    }
}

impl Default for EntitySounds {
    fn default() -> Self {
        Self {
            ambient: None,
            hurt: None,
            death: None,
            step: None,
        }
    }
}

pub struct EntityDesigner {
    state: Arc<RwLock<EntityDesignerState>>,
}

impl EntityDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(EntityDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Entity Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_dimensions(ui);
            ui.add_space(16.0);

            self.show_combat(ui);
            ui.add_space(16.0);

            self.show_ai_goals(ui);
            ui.add_space(16.0);

            self.show_spawn_conditions(ui);
            ui.add_space(16.0);

            self.show_sounds(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Entity ID:");
            ui.text_edit_singleline(&mut state.entity.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.entity.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.entity.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Entity Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.entity.entity_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.entity.entity_type, EntityType::Monster, "Monster");
                    ui.selectable_value(&mut state.entity.entity_type, EntityType::Animal, "Animal");
                    ui.selectable_value(&mut state.entity.entity_type, EntityType::WaterAnimal, "Water Animal");
                    ui.selectable_value(&mut state.entity.entity_type, EntityType::Ambient, "Ambient");
                    ui.selectable_value(&mut state.entity.entity_type, EntityType::Misc, "Misc");
                });
        });

        if let Some(egg) = &mut state.entity.spawn_egg {
            ui.horizontal(|ui| {
                ui.label("Spawn Egg Primary Color:");
                ui.color_edit_button_srgba(&mut egui::Color32::from_rgba_unmultiplied(
                    ((egg.primary_color >> 16) & 0xFF) as u8,
                    ((egg.primary_color >> 8) & 0xFF) as u8,
                    (egg.primary_color & 0xFF) as u8,
                    255,
                ));
            });

            ui.horizontal(|ui| {
                ui.label("Spawn Egg Secondary Color:");
                ui.color_edit_button_srgba(&mut egui::Color32::from_rgba_unmultiplied(
                    ((egg.secondary_color >> 16) & 0xFF) as u8,
                    ((egg.secondary_color >> 8) & 0xFF) as u8,
                    (egg.secondary_color & 0xFF) as u8,
                    255,
                ));
            });
        }

        ui.horizontal(|ui| {
            ui.label("Loot Table:");
            ui.text_edit_singleline(state.entity.loot_table.get_or_insert_with(String::new));
        });

        state.dirty = true;
    }

    fn show_dimensions(&mut self, ui: &mut Ui) {
        ui.heading("Dimensions & Movement");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Width:");
            ui.add(egui::DragValue::new(&mut state.entity.width).speed(0.01).range(0.01..=10.0));
        });

        ui.horizontal(|ui| {
            ui.label("Height:");
            ui.add(egui::DragValue::new(&mut state.entity.height).speed(0.01).range(0.01..=10.0));
        });

        ui.horizontal(|ui| {
            ui.label("Movement Speed:");
            ui.add(egui::DragValue::new(&mut state.entity.movement_speed).speed(0.01).range(0.0..=2.0));
        });

        ui.horizontal(|ui| {
            ui.label("Follow Range:");
            ui.add(egui::DragValue::new(&mut state.entity.follow_range).speed(0.1).range(0.0..=100.0));
        });

        state.dirty = true;
    }

    fn show_combat(&mut self, ui: &mut Ui) {
        ui.heading("Combat Stats");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Health:");
            ui.add(egui::DragValue::new(&mut state.entity.health).speed(0.1).range(0.0..=1000.0));
        });

        ui.horizontal(|ui| {
            ui.label("Attack Damage:");
            ui.add(egui::DragValue::new(&mut state.entity.attack_damage).speed(0.1).range(0.0..=100.0));
        });

        ui.horizontal(|ui| {
            ui.label("Armor:");
            ui.add(egui::DragValue::new(&mut state.entity.armor).speed(0.1).range(0.0..=100.0));
        });

        ui.horizontal(|ui| {
            ui.label("Armor Toughness:");
            ui.add(egui::DragValue::new(&mut state.entity.armor_toughness).speed(0.1).range(0.0..=100.0));
        });

        ui.horizontal(|ui| {
            ui.label("Knockback Resistance:");
            ui.add(egui::DragValue::new(&mut state.entity.knockback_resistance).speed(0.01).range(0.0..=1.0));
        });

        // Attributes
        if ui.button("Add Attribute").clicked() {
            state.entity.attributes.push(EntityAttribute {
                attribute: "generic.max_health".to_string(),
                name: "Health".to_string(),
                value: 0.0,
            });
        }

        let mut to_remove = None;
        for (idx, attr) in state.entity.attributes.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Attribute {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Attribute:");
                    egui::ComboBox::from_label("")
                        .selected_text(&attr.attribute)
                        .show_ui(ui, |ui| {
                            for a in ENTITY_ATTRIBUTES {
                                ui.selectable_value(&mut attr.attribute, a.to_string(), *a);
                            }
                        });
                });

                ui.horizontal(|ui| {
                    ui.label("Name:");
                    ui.text_edit_singleline(&mut attr.name);
                    ui.label("Value:");
                    ui.add(egui::DragValue::new(&mut attr.value).speed(0.1));
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.entity.attributes.remove(idx);
        }

        state.dirty = true;
    }

    fn show_ai_goals(&mut self, ui: &mut Ui) {
        ui.heading("AI Goals");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add AI Goal").clicked() {
            state.entity.goals.push(AIGoal {
                priority: 0,
                goal_type: String::new(),
                parameters: HashMap::new(),
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, goal) in state.entity.goals.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Goal {} (Priority: {})", idx + 1, goal.priority));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Priority:");
                    ui.add(egui::DragValue::new(&mut goal.priority).range(0..=10));
                });

                ui.horizontal(|ui| {
                    ui.label("Goal Type:");
                    egui::ComboBox::from_label("")
                        .selected_text(&goal.goal_type)
                        .show_ui(ui, |ui| {
                            for g in AI_GOAL_TYPES {
                                ui.selectable_value(&mut goal.goal_type, g.to_string(), *g);
                            }
                        });
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.entity.goals.remove(idx);
        }

        state.dirty = true;
    }

    fn show_spawn_conditions(&mut self, ui: &mut Ui) {
        ui.heading("Spawn Conditions");
        ui.separator();

        let mut state = self.state.write();
        let spawn = &mut state.entity.spawn_conditions;

        ui.horizontal(|ui| {
            ui.label("Biome Categories (comma-separated):");
            ui.text_edit_singleline(&mut spawn.biome_categories.join(", "));
        });

        ui.horizontal(|ui| {
            ui.label("Min Light Level:");
            ui.add(egui::DragValue::new(&mut spawn.min_light_level).range(0..=15));
            ui.label("Max Light Level:");
            ui.add(egui::DragValue::new(&mut spawn.max_light_level).range(0..=15));
        });

        ui.horizontal(|ui| {
            ui.label("Min Y:");
            ui.add(egui::DragValue::new(&mut spawn.min_y).range(-64..=320));
            ui.label("Max Y:");
            ui.add(egui::DragValue::new(&mut spawn.max_y).range(-64..=320));
        });

        ui.horizontal(|ui| {
            ui.label("Spawn Weight:");
            ui.add(egui::DragValue::new(&mut spawn.spawn_weight).range(1..=1000));
        });

        ui.horizontal(|ui| {
            ui.label("Min Group Size:");
            ui.add(egui::DragValue::new(&mut spawn.min_group_size).range(1..=100));
            ui.label("Max Group Size:");
            ui.add(egui::DragValue::new(&mut spawn.max_group_size).range(1..=100));
        });

        state.dirty = true;
    }

    fn show_sounds(&mut self, ui: &mut Ui) {
        ui.heading("Sounds");
        ui.separator();

        let mut state = self.state.write();
        let sounds = &mut state.entity.sounds;

        ui.horizontal(|ui| {
            ui.label("Ambient:");
            ui.text_edit_singleline(sounds.ambient.get_or_insert_with(String::new));
        });

        ui.horizontal(|ui| {
            ui.label("Hurt:");
            ui.text_edit_singleline(sounds.hurt.get_or_insert_with(String::new));
        });

        ui.horizontal(|ui| {
            ui.label("Death:");
            ui.text_edit_singleline(sounds.death.get_or_insert_with(String::new));
        });

        ui.horizontal(|ui| {
            ui.label("Step:");
            ui.text_edit_singleline(sounds.step.get_or_insert_with(String::new));
        });

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let entity = &state.entity;

        let mut result = format!(
            r#"entity {} {{
    display_name = "{}"
    entity_type = {:?}
    width = {}
    height = {}
    health = {}
    movement_speed = {}
    attack_damage = {}
    armor = {}
    armor_toughness = {}
    knockback_resistance = {}
    follow_range = {}
"#,
            entity.id, entity.display_name, entity.entity_type,
            entity.width, entity.height, entity.health,
            entity.movement_speed, entity.attack_damage,
            entity.armor, entity.armor_toughness, entity.knockback_resistance,
            entity.follow_range
        );

        if let Some(egg) = &entity.spawn_egg {
            result.push_str(&format!(
                r#"    spawn_egg = {{
        primary_color = #{:06X}
        secondary_color = #{:06X}
    }}
"#,
                egg.primary_color, egg.secondary_color
            ));
        }

        if let Some(loot) = &entity.loot_table {
            if !loot.is_empty() {
                result.push_str(&format!("    loot_table = \"{}\"\n", loot));
            }
        }

        if !entity.attributes.is_empty() {
            result.push_str("    attributes = [\n");
            for attr in &entity.attributes {
                result.push_str(&format!(
                    "        {{ attribute = \"{}\", name = \"{}\", value = {} }},\n",
                    attr.attribute, attr.name, attr.value
                ));
            }
            result.push_str("    ]\n");
        }

        if !entity.goals.is_empty() {
            result.push_str("    ai_goals = [\n");
            for goal in &entity.goals {
                result.push_str(&format!(
                    "        {{ priority = {}, type = \"{}\" }},\n",
                    goal.priority, goal.goal_type
                ));
            }
            result.push_str("    ]\n");
        }

        result.push_str("    spawn_conditions = {\n");
        let spawn = &entity.spawn_conditions;
        result.push_str(&format!("        biome_categories = [{}]\n", spawn.biome_categories.iter().map(|s| format!("\"{}\"", s)).collect::<Vec<_>>().join(", ")));
        result.push_str(&format!("        min_light_level = {}\n", spawn.min_light_level));
        result.push_str(&format!("        max_light_level = {}\n", spawn.max_light_level));
        result.push_str(&format!("        min_y = {}\n", spawn.min_y));
        result.push_str(&format!("        max_y = {}\n", spawn.max_y));
        result.push_str(&format!("        spawn_weight = {}\n", spawn.spawn_weight));
        result.push_str(&format!("        min_group_size = {}\n", spawn.min_group_size));
        result.push_str(&format!("        max_group_size = {}\n", spawn.max_group_size));
        result.push_str("    }\n");

        let sounds = &entity.sounds;
        if sounds.ambient.is_some() || sounds.hurt.is_some() || sounds.death.is_some() || sounds.step.is_some() {
            result.push_str("    sounds = {\n");
            if let Some(s) = &sounds.ambient { result.push_str(&format!("        ambient = \"{}\"\n", s)); }
            if let Some(s) = &sounds.hurt { result.push_str(&format!("        hurt = \"{}\"\n", s)); }
            if let Some(s) = &sounds.death { result.push_str(&format!("        death = \"{}\"\n", s)); }
            if let Some(s) = &sounds.step { result.push_str(&format!("        step = \"{}\"\n", s)); }
            result.push_str("    }\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for EntityDesigner {
    fn default() -> Self {
        Self::new()
    }
}

const ENTITY_ATTRIBUTES: &[&str] = &[
    "generic.max_health",
    "generic.follow_range",
    "generic.knockback_resistance",
    "generic.movement_speed",
    "generic.attack_damage",
    "generic.attack_knockback",
    "generic.attack_speed",
    "generic.armor",
    "generic.armor_toughness",
    "generic.luck",
    "generic.flying_speed",
    "generic.max_absorption",
    "generic.scale",
    "generic.gravity",
    "generic.jump_strength",
    "generic.step_height",
];

const AI_GOAL_TYPES: &[&str] = &[
    "minecraft:melee_attack",
    "minecraft:random_stroll",
    "minecraft:look_at_player",
    "minecraft:hurt_by_target",
    "minecraft:nearest_attackable_target",
    "minecraft:avoid_entity",
    "minecraft:move_towards_target",
    "minecraft:breed",
    "minecraft:tempt",
    "minecraft:follow_parent",
    "minecraft:float",
    "minecraft:random_look_around",
    "minecraft:panic",
    "minecraft:move_through_village",
    "minecraft:restrict_sun",
    "minecraft:open_door",
    "minecraft:break_door",
    "minecraft:eat_grass",
    "minecraft:lay_egg",
    "minecraft:swim",
];