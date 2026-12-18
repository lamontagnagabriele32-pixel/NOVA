//! Block Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};
use crate::{constants::*, traits::*, traits::ui_helpers};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BlockDesignerState {
    pub block: BlockConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BlockConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub material: String,
    pub hardness: f32,
    pub resistance: f32,
    pub light_level: u8,
    pub harvest_tool: String,
    pub harvest_level: u8,
    pub opaque: bool,
    pub full_cube: bool,
    pub collision: bool,
    pub replaceable: bool,
    pub requires_tool: bool,
    pub slipperiness: f32,
    pub speed_factor: f32,
    pub jump_factor: f32,
    pub random_tick: bool,
    pub sound_type: SoundType,
    pub loot_table: Option<String>,
    pub properties: Vec<BlockProperty>,
    pub models: BlockModels,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SoundType {
    Stone,
    Wood,
    Grass,
    Gravel,
    Sand,
    Glass,
    Wool,
    Metal,
    Netherrack,
    SoulSand,
    Slime,
    Honey,
    WetGrass,
    Coral,
    Bamboo,
    Scaffold,
    Crop,
    HardenedClay,
    Ladder,
    Lantern,
    Amethyst,
    Chain,
    ChorusPlant,
    Deepslate,
    Dirt,
    Froglight,
    Frogspawn,
    GrassBlock,
    HangingRoots,
    Mud,
    MudBricks,
    PackedMud,
    PowderSnow,
    RootedDirt,
    Sculk,
    SculkCatalyst,
    SculkSensor,
    SculkShrieker,
    SculkVein,
    SporeBlossom,
    StoneBricks,
    SuspiciousSand,
    Tuff,
    Vines,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BlockProperty {
    pub name: String,
    pub property_type: PropertyType,
    pub values: Vec<String>,
    pub default: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PropertyType {
    Boolean,
    Integer,
    Enum,
    Direction,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BlockModels {
    pub block: Option<String>,
    pub item: Option<String>,
    pub particle: Option<String>,
}

impl Default for BlockDesignerState {
    fn default() -> Self {
        Self {
            block: BlockConfig::default(),
            dirty: false,
        }
    }
}

impl Default for BlockConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            material: "STONE".to_string(),
            hardness: 1.5,
            resistance: 6.0,
            light_level: 0,
            harvest_tool: "PICKAXE".to_string(),
            harvest_level: 0,
            opaque: true,
            full_cube: true,
            collision: true,
            replaceable: false,
            requires_tool: true,
            slipperiness: 0.6,
            speed_factor: 1.0,
            jump_factor: 1.0,
            random_tick: false,
            sound_type: SoundType::Stone,
            loot_table: None,
            properties: Vec::new(),
            models: BlockModels::default(),
        }
    }
}

impl Default for BlockModels {
    fn default() -> Self {
        Self {
            block: None,
            item: None,
            particle: None,
        }
    }
}

pub struct BlockDesigner {
    state: Arc<RwLock<BlockDesignerState>>,
}

impl BlockDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(BlockDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui_helpers::section_header(ui, "Block Designer");

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_physics(ui);
            ui.add_space(16.0);

            self.show_appearance(ui);
            ui.add_space(16.0);

            self.show_properties(ui);
            ui.add_space(16.0);

            self.show_models(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Basic Properties");

        let mut state = self.state.write();

        ui_helpers::show_property_field(ui, "Block ID:", &mut state.block.id);
        ui_helpers::show_property_field(ui, "Name:", &mut state.block.name);
        ui_helpers::show_property_field(ui, "Display Name:", &mut state.block.display_name);

        ui_helpers::show_combo_box(ui, "Material:", &mut state.block.material, BLOCK_MATERIALS);

        ui.horizontal(|ui| {
            ui.label("Sound Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.block.sound_type))
                .show_ui(ui, |ui| {
                    for s in ALL_SOUND_TYPES_STR {
                        ui.selectable_value(&mut state.block.sound_type, match *s {
                            "STONE" => SoundType::Stone,
                            "WOOD" => SoundType::Wood,
                            "GRASS" => SoundType::Grass,
                            "GRAVEL" => SoundType::Gravel,
                            "SAND" => SoundType::Sand,
                            "GLASS" => SoundType::Glass,
                            "WOOL" => SoundType::Wool,
                            "METAL" => SoundType::Metal,
                            "NETHERRACK" => SoundType::Netherrack,
                            "SOUL_SAND" => SoundType::SoulSand,
                            "SLIME" => SoundType::Slime,
                            "HONEY" => SoundType::Honey,
                            "WET_GRASS" => SoundType::WetGrass,
                            "CORAL" => SoundType::Coral,
                            "BAMBOO" => SoundType::Bamboo,
                            "SCAFFOLD" => SoundType::Scaffold,
                            "CROP" => SoundType::Crop,
                            "HARDENED_CLAY" => SoundType::HardenedClay,
                            "LADDER" => SoundType::Ladder,
                            "LANTERN" => SoundType::Lantern,
                            "AMETHYST" => SoundType::Amethyst,
                            "CHAIN" => SoundType::Chain,
                            "CHORUS_PLANT" => SoundType::ChorusPlant,
                            "DEEPSLATE" => SoundType::Deepslate,
                            "DIRT" => SoundType::Dirt,
                            "FROGLIGHT" => SoundType::Froglight,
                            "FROGSPAWN" => SoundType::Frogspawn,
                            "GRASS_BLOCK" => SoundType::GrassBlock,
                            "HANGING_ROOTS" => SoundType::HangingRoots,
                            "MUD" => SoundType::Mud,
                            "MUD_BRICKS" => SoundType::MudBricks,
                            "PACKED_MUD" => SoundType::PackedMud,
                            "POWDER_SNOW" => SoundType::PowderSnow,
                            "ROOTED_DIRT" => SoundType::RootedDirt,
                            "SCULK" => SoundType::Sculk,
                            "SCULK_CATALYST" => SoundType::SculkCatalyst,
                            "SCULK_SENSOR" => SoundType::SculkSensor,
                            "SCULK_SHRIEKER" => SoundType::SculkShrieker,
                            "SCULK_VEIN" => SoundType::SculkVein,
                            "SPORE_BLOSSOM" => SoundType::SporeBlossom,
                            "STONE_BRICKS" => SoundType::StoneBricks,
                            "SUSPICIOUS_SAND" => SoundType::SuspiciousSand,
                            "TUFF" => SoundType::Tuff,
                            "VINES" => SoundType::Vines,
                            _ => SoundType::Stone,
                        }, *s);
                    }
                });
        });

        state.dirty = true;
    }

    fn show_physics(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Physics & Behavior");

        let mut state = self.state.write();

        ui_helpers::show_drag_value(ui, "Hardness:", &mut state.block.hardness, 0.0..=50.0);
        ui_helpers::show_drag_value(ui, "Resistance:", &mut state.block.resistance, 0.0..=3600000.0);
        ui_helpers::show_drag_value(ui, "Light Level:", &mut state.block.light_level, 0..=15);

        ui_helpers::show_combo_box(ui, "Harvest Tool:", &mut state.block.harvest_tool, HARVEST_TOOLS);

        ui_helpers::show_drag_value(ui, "Harvest Level:", &mut state.block.harvest_level, 0..=5);

        ui.horizontal(|ui| {
            ui_helpers::show_checkbox(ui, "Opaque", &mut state.block.opaque);
            ui_helpers::show_checkbox(ui, "Full Cube", &mut state.block.full_cube);
            ui_helpers::show_checkbox(ui, "Collision", &mut state.block.collision);
        });

        ui.horizontal(|ui| {
            ui_helpers::show_checkbox(ui, "Replaceable", &mut state.block.replaceable);
            ui_helpers::show_checkbox(ui, "Requires Tool", &mut state.block.requires_tool);
            ui_helpers::show_checkbox(ui, "Random Tick", &mut state.block.random_tick);
        });

        ui_helpers::show_drag_value(ui, "Slipperiness:", &mut state.block.slipperiness, 0.0..=1.0);
        ui_helpers::show_drag_value(ui, "Speed Factor:", &mut state.block.speed_factor, 0.0..=10.0);
        ui_helpers::show_drag_value(ui, "Jump Factor:", &mut state.block.jump_factor, 0.0..=10.0);

        ui_helpers::show_property_field(ui, "Loot Table:", state.block.loot_table.get_or_insert_with(String::new));

        state.dirty = true;
    }

    fn show_appearance(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Appearance");

        let _state = self.state.read();
        ui.label("Texture and color settings would go here");
        ui.label("Block state models and particle effects configured in Models tab");
    }

    fn show_properties(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Block States / Properties");

        let mut state = self.state.write();

        if ui_helpers::add_button(ui, "Add Property") {
            state.block.properties.push(BlockProperty {
                name: String::new(),
                property_type: PropertyType::Boolean,
                values: vec!["true".to_string(), "false".to_string()],
                default: "false".to_string(),
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, prop) in state.block.properties.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Property {}", idx + 1));
                    if ui_helpers::remove_button(ui) {
                        to_remove = Some(idx);
                    }
                });

                ui_helpers::show_property_field(ui, "Name:", &mut prop.name);

                ui.horizontal(|ui| {
                    ui.label("Type:");
                    egui::ComboBox::from_label("")
                        .selected_text(format!("{:?}", prop.property_type))
                        .show_ui(ui, |ui| {
                            ui.selectable_value(&mut prop.property_type, PropertyType::Boolean, "Boolean");
                            ui.selectable_value(&mut prop.property_type, PropertyType::Integer, "Integer");
                            ui.selectable_value(&mut prop.property_type, PropertyType::Enum, "Enum");
                            ui.selectable_value(&mut prop.property_type, PropertyType::Direction, "Direction");
                        });
                });

                if prop.property_type == PropertyType::Enum || prop.property_type == PropertyType::Integer {
                    ui.horizontal(|ui| {
                        ui.label("Values (comma-separated):");
                        let values_str = prop.values.join(", ");
                        let mut new_values = values_str;
                        if ui.text_edit_singleline(&mut new_values).changed() {
                            prop.values = new_values.split(',').map(|s| s.trim().to_string()).collect();
                        }
                    });
                }

                ui_helpers::show_property_field(ui, "Default:", &mut prop.default);
            });

            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.block.properties.remove(idx);
        }

        state.dirty = true;
    }

    fn show_models(&mut self, ui: &mut Ui) {
        ui_helpers::section_header(ui, "Models");

        let mut state = self.state.write();

        ui_helpers::show_property_field(ui, "Block Model:", state.block.models.block.get_or_insert_with(String::new));
        ui_helpers::show_property_field(ui, "Item Model:", state.block.models.item.get_or_insert_with(String::new));
        ui_helpers::show_property_field(ui, "Particle Texture:", state.block.models.particle.get_or_insert_with(String::new));

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let block = &state.block;

        let mut result = format!(
            r#"block {} {{
    display_name = "{}"
    material = {}
    hardness = {}
    resistance = {}
    light_level = {}
    harvest_tool = {}
    harvest_level = {}
    opaque = {}
    full_cube = {}
    collision = {}
    replaceable = {}
    requires_tool = {}
    slipperiness = {}
    speed_factor = {}
    jump_factor = {}
    random_tick = {}
    sound_type = {:?}
"#,
            block.id, block.display_name, block.material, block.hardness, block.resistance,
            block.light_level, block.harvest_tool, block.harvest_level,
            block.opaque, block.full_cube, block.collision, block.replaceable,
            block.requires_tool, block.slipperiness, block.speed_factor,
            block.jump_factor, block.random_tick, block.sound_type
        );

        if let Some(loot) = &block.loot_table {
            if !loot.is_empty() {
                result.push_str(&format!("    loot_table = \"{}\"\n", loot));
            }
        }

        if !block.properties.is_empty() {
            result.push_str("    properties = [\n");
            for prop in &block.properties {
                result.push_str(&format!(
                    "        {{ name = \"{}\", type = {:?}, values = [{}] }},\n",
                    prop.name,
                    prop.property_type,
                    prop.values.iter().map(|v| format!("\"{}\"", v)).collect::<Vec<_>>().join(", ")
                ));
            }
            result.push_str("    ]\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Designer for BlockDesigner {
    fn designer_type(&self) -> DesignerType {
        DesignerType::Block
    }

    fn name(&self) -> &str {
        "Block Designer"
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
        let state: BlockDesignerState = serde_json::from_str(&content)?;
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
        let block = &state.block;
        let mut result = ValidationResult::valid();

        if block.id.is_empty() {
            result = result.add_error("id", "Block ID is required");
        } else if !block.id.chars().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || c == '_') {
            result = result.add_error("id", "Block ID must be lowercase with underscores only");
        }

        if block.name.is_empty() {
            result = result.add_warning("name", "Block name is empty");
        }

        if block.display_name.is_empty() {
            result = result.add_warning("display_name", "Display name is empty");
        }

        if block.hardness < 0.0 {
            result = result.add_error("hardness", "Hardness cannot be negative");
        }

        if block.resistance < 0.0 {
            result = result.add_error("resistance", "Resistance cannot be negative");
        }

        if block.light_level > 15 {
            result = result.add_error("light_level", "Light level must be between 0 and 15");
        }

        if block.harvest_level > 5 {
            result = result.add_warning("harvest_level", "Harvest level > 5 may not work in all Minecraft versions");
        }

        if block.slipperiness < 0.0 || block.slipperiness > 1.0 {
            result = result.add_error("slipperiness", "Slipperiness must be between 0.0 and 1.0");
        }

        if block.speed_factor < 0.0 {
            result = result.add_error("speed_factor", "Speed factor cannot be negative");
        }

        if block.jump_factor < 0.0 {
            result = result.add_error("jump_factor", "Jump factor cannot be negative");
        }

        for (idx, prop) in block.properties.iter().enumerate() {
            if prop.name.is_empty() {
                result = result.add_error(&format!("properties[{idx}]"), "Property name is required");
            }
            if prop.values.is_empty() && (prop.property_type == PropertyType::Enum || prop.property_type == PropertyType::Integer) {
                result = result.add_error(&format!("properties[{idx}].values"), "Enum/Integer properties must have at least one value");
            }
            if prop.default.is_empty() {
                result = result.add_warning(&format!("properties[{idx}].default"), "Default value is empty");
            }
        }

        result
    }

    fn reset(&mut self) {
        *self.state.write() = BlockDesignerState::default();
    }

    fn get_state(&self) -> DesignerState {
        DesignerState::new(self.designer_type(), &*self.state.read()).unwrap()
    }
}

impl Default for BlockDesigner {
    fn default() -> Self {
        Self::new()
    }
}