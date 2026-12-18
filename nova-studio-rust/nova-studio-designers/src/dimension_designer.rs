//! Dimension Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Color32};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DimensionDesignerState {
    pub dimension: DimensionConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DimensionConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub dimension_type: DimensionType,
    pub biome_source: BiomeSource,
    pub chunk_generator: ChunkGenerator,
    pub effects: DimensionEffects,
    pub logical_height: i32,
    pub min_y: i32,
    pub height: i32,
    pub coordinate_scale: f64,
    pub ultrawarm: bool,
    pub natural: bool,
    pub bed_works: bool,
    pub respawn_anchor_works: bool,
    pub has_skylight: bool,
    pub has_ceiling: bool,
    pub ambient_light: f32,
    pub piglin_safe: bool,
    pub has_raids: bool,
    pub monster_spawn_light_level: i32,
    pub monster_spawn_block_light_limit: i32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum DimensionType {
    Overworld,
    TheNether,
    TheEnd,
    Custom,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BiomeSource {
    pub source_type: String,
    pub biomes: Vec<BiomeEntry>,
    pub parameters: HashMap<String, serde_json::Value>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BiomeEntry {
    pub biome: String,
    pub weight: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ChunkGenerator {
    pub generator_type: String,
    pub settings: HashMap<String, serde_json::Value>,
    pub biome_source: Option<BiomeSource>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DimensionEffects {
    pub sky_color: u32,
    pub fog_color: u32,
    pub water_color: u32,
    pub water_fog_color: u32,
    pub foliage_color: Option<u32>,
    pub grass_color: Option<u32>,
    pub sky_type: SkyType,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SkyType {
    Normal,
    Nether,
    End,
}

impl Default for DimensionDesignerState {
    fn default() -> Self {
        Self {
            dimension: DimensionConfig::default(),
            dirty: false,
        }
    }
}

impl Default for DimensionConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            dimension_type: DimensionType::Custom,
            biome_source: BiomeSource::default(),
            chunk_generator: ChunkGenerator::default(),
            effects: DimensionEffects::default(),
            logical_height: 256,
            min_y: 0,
            height: 256,
            coordinate_scale: 1.0,
            ultrawarm: false,
            natural: true,
            bed_works: true,
            respawn_anchor_works: false,
            has_skylight: true,
            has_ceiling: false,
            ambient_light: 0.5,
            piglin_safe: false,
            has_raids: true,
            monster_spawn_light_level: 0,
            monster_spawn_block_light_limit: 15,
        }
    }
}

impl Default for BiomeSource {
    fn default() -> Self {
        Self {
            source_type: "minecraft:multi_noise".to_string(),
            biomes: Vec::new(),
            parameters: HashMap::new(),
        }
    }
}

impl Default for ChunkGenerator {
    fn default() -> Self {
        Self {
            generator_type: "minecraft:noise".to_string(),
            settings: HashMap::new(),
            biome_source: None,
        }
    }
}

impl Default for DimensionEffects {
    fn default() -> Self {
        Self {
            sky_color: 0xFF0000FF,
            fog_color: 0xFF808080,
            water_color: 0xFF3F76E4,
            water_fog_color: 0xFF050533,
            foliage_color: Some(0xFF00FF00),
            grass_color: Some(0xFF00FF00),
            sky_type: SkyType::Normal,
        }
    }
}

pub struct DimensionDesigner {
    state: Arc<RwLock<DimensionDesignerState>>,
}

impl DimensionDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(DimensionDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Dimension Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_dimension_properties(ui);
            ui.add_space(16.0);

            self.show_biome_source(ui);
            ui.add_space(16.0);

            self.show_chunk_generator(ui);
            ui.add_space(16.0);

            self.show_effects(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Dimension ID:");
            ui.text_edit_singleline(&mut state.dimension.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.dimension.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.dimension.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Dimension Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.dimension.dimension_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.dimension.dimension_type, DimensionType::Overworld, "Overworld");
                    ui.selectable_value(&mut state.dimension.dimension_type, DimensionType::TheNether, "The Nether");
                    ui.selectable_value(&mut state.dimension.dimension_type, DimensionType::TheEnd, "The End");
                    ui.selectable_value(&mut state.dimension.dimension_type, DimensionType::Custom, "Custom");
                });
        });

        state.dirty = true;
    }

    fn show_dimension_properties(&mut self, ui: &mut Ui) {
        ui.heading("Dimension Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Logical Height:");
            ui.add(egui::DragValue::new(&mut state.dimension.logical_height).range(1..=4096));
        });

        ui.horizontal(|ui| {
            ui.label("Min Y:");
            ui.add(egui::DragValue::new(&mut state.dimension.min_y).range(-2048..=2048));
        });

        ui.horizontal(|ui| {
            ui.label("Height:");
            ui.add(egui::DragValue::new(&mut state.dimension.height).range(1..=4096));
        });

        ui.horizontal(|ui| {
            ui.label("Coordinate Scale:");
            ui.add(egui::DragValue::new(&mut state.dimension.coordinate_scale).speed(0.01).range(0.001..=1000.0));
        });

        ui.horizontal(|ui| {
            ui.label("Ambient Light:");
            ui.add(egui::DragValue::new(&mut state.dimension.ambient_light).speed(0.01).range(0.0..=1.0));
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.dimension.ultrawarm, "Ultrawarm (Nether-like)");
            ui.checkbox(&mut state.dimension.natural, "Natural");
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.dimension.bed_works, "Bed Works");
            ui.checkbox(&mut state.dimension.respawn_anchor_works, "Respawn Anchor Works");
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.dimension.has_skylight, "Has Skylight");
            ui.checkbox(&mut state.dimension.has_ceiling, "Has Ceiling");
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.dimension.piglin_safe, "Piglin Safe");
            ui.checkbox(&mut state.dimension.has_raids, "Has Raids");
        });

        ui.horizontal(|ui| {
            ui.label("Monster Spawn Light Level:");
            ui.add(egui::DragValue::new(&mut state.dimension.monster_spawn_light_level).range(0..=15));
            ui.label("Monster Spawn Block Light Limit:");
            ui.add(egui::DragValue::new(&mut state.dimension.monster_spawn_block_light_limit).range(0..=15));
        });

        state.dirty = true;
    }

    fn show_biome_source(&mut self, ui: &mut Ui) {
        ui.heading("Biome Source");
        ui.separator();

        let mut state = self.state.write();
        let source = &mut state.dimension.biome_source;

        ui.horizontal(|ui| {
            ui.label("Source Type:");
            ui.text_edit_singleline(&mut source.source_type);
        });

        if ui.button("Add Biome").clicked() {
            source.biomes.push(BiomeEntry {
                biome: String::new(),
                weight: 1,
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, biome) in source.biomes.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Biome {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Biome:");
                    ui.text_edit_singleline(&mut biome.biome);
                    ui.label("Weight:");
                    ui.add(egui::DragValue::new(&mut biome.weight).range(1..=1000));
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            source.biomes.remove(idx);
        }

        state.dirty = true;
    }

    fn show_chunk_generator(&mut self, ui: &mut Ui) {
        ui.heading("Chunk Generator");
        ui.separator();

        let mut state = self.state.write();
        let gen = &mut state.dimension.chunk_generator;

        ui.horizontal(|ui| {
            ui.label("Generator Type:");
            ui.text_edit_singleline(&mut gen.generator_type);
        });

        ui.label("Settings (JSON):");
        let mut settings_json = serde_json::to_string_pretty(&gen.settings).unwrap_or_default();
        ui.text_edit_multiline(&mut settings_json);
        if let Ok(parsed) = serde_json::from_str(&settings_json) {
            gen.settings = parsed;
        }

        state.dirty = true;
    }

    fn show_effects(&mut self, ui: &mut Ui) {
        ui.heading("Effects");
        ui.separator();

        let mut state = self.state.write();
        let effects = &mut state.dimension.effects;

        ui.horizontal(|ui| {
            ui.label("Sky Color:");
            ui.color_edit_button_srgba(&mut Color32::from_rgba_unmultiplied(
                ((effects.sky_color >> 16) & 0xFF) as u8,
                ((effects.sky_color >> 8) & 0xFF) as u8,
                (effects.sky_color & 0xFF) as u8,
                255,
            ));
        });

        ui.horizontal(|ui| {
            ui.label("Fog Color:");
            ui.color_edit_button_srgba(&mut Color32::from_rgba_unmultiplied(
                ((effects.fog_color >> 16) & 0xFF) as u8,
                ((effects.fog_color >> 8) & 0xFF) as u8,
                (effects.fog_color & 0xFF) as u8,
                255,
            ));
        });

        ui.horizontal(|ui| {
            ui.label("Water Color:");
            ui.color_edit_button_srgba(&mut Color32::from_rgba_unmultiplied(
                ((effects.water_color >> 16) & 0xFF) as u8,
                ((effects.water_color >> 8) & 0xFF) as u8,
                (effects.water_color & 0xFF) as u8,
                255,
            ));
        });

        ui.horizontal(|ui| {
            ui.label("Water Fog Color:");
            ui.color_edit_button_srgba(&mut Color32::from_rgba_unmultiplied(
                ((effects.water_fog_color >> 16) & 0xFF) as u8,
                ((effects.water_fog_color >> 8) & 0xFF) as u8,
                (effects.water_fog_color & 0xFF) as u8,
                255,
            ));
        });

        ui.horizontal(|ui| {
            ui.label("Sky Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", effects.sky_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut effects.sky_type, SkyType::Normal, "Normal");
                    ui.selectable_value(&mut effects.sky_type, SkyType::Nether, "Nether");
                    ui.selectable_value(&mut effects.sky_type, SkyType::End, "End");
                });
        });

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let dim = &state.dimension;

        let mut result = format!(
            r#"dimension {} {{
    display_name = "{}"
    dimension_type = {:?}
    logical_height = {}
    min_y = {}
    height = {}
    coordinate_scale = {}
    ultrawarm = {}
    natural = {}
    bed_works = {}
    respawn_anchor_works = {}
    has_skylight = {}
    has_ceiling = {}
    ambient_light = {}
    piglin_safe = {}
    has_raids = {}
    monster_spawn_light_level = {}
    monster_spawn_block_light_limit = {}
"#,
            dim.id, dim.display_name, dim.dimension_type,
            dim.logical_height, dim.min_y, dim.height,
            dim.coordinate_scale, dim.ultrawarm, dim.natural,
            dim.bed_works, dim.respawn_anchor_works,
            dim.has_skylight, dim.has_ceiling, dim.ambient_light,
            dim.piglin_safe, dim.has_raids,
            dim.monster_spawn_light_level, dim.monster_spawn_block_light_limit
        );

        result.push_str("    biome_source = {\n");
        result.push_str(&format!("        type = \"{}\"\n", dim.biome_source.source_type));
        if !dim.biome_source.biomes.is_empty() {
            result.push_str("        biomes = [\n");
            for biome in &dim.biome_source.biomes {
                result.push_str(&format!("            {{ biome = \"{}\", weight = {} }},\n", biome.biome, biome.weight));
            }
            result.push_str("        ]\n");
        }
        result.push_str("    }\n");

        result.push_str("    chunk_generator = {\n");
        result.push_str(&format!("        type = \"{}\"\n", dim.chunk_generator.generator_type));
        result.push_str("    }\n");

        result.push_str("    effects = {\n");
        let eff = &dim.effects;
        result.push_str(&format!("        sky_color = #{:06X}\n", eff.sky_color & 0xFFFFFF));
        result.push_str(&format!("        fog_color = #{:06X}\n", eff.fog_color & 0xFFFFFF));
        result.push_str(&format!("        water_color = #{:06X}\n", eff.water_color & 0xFFFFFF));
        result.push_str(&format!("        water_fog_color = #{:06X}\n", eff.water_fog_color & 0xFFFFFF));
        if let Some(c) = eff.foliage_color { result.push_str(&format!("        foliage_color = #{:06X}\n", c & 0xFFFFFF)); }
        if let Some(c) = eff.grass_color { result.push_str(&format!("        grass_color = #{:06X}\n", c & 0xFFFFFF)); }
        result.push_str(&format!("        sky_type = {:?}\n", eff.sky_type));
        result.push_str("    }\n");

        result.push_str("}\n");
        result
    }
}

impl Default for DimensionDesigner {
    fn default() -> Self {
        Self::new()
    }
}