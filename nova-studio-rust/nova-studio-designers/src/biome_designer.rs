//! Biome Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Color32};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BiomeDesignerState {
    pub biome: BiomeConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BiomeConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub category: BiomeCategory,
    pub temperature: f32,
    pub downfall: f32,
    pub precipitation: PrecipitationType,
    pub depth: f32,
    pub scale: f32,
    pub surface_builder: String,
    pub carvers: Vec<String>,
    pub features: Vec<String>,
    pub spawners: Vec<BiomeSpawner>,
    pub effects: BiomeEffects,
    pub particle: Option<String>,
    pub ambient_sound: Option<String>,
    pub music: Option<String>,
    pub additions_sound: Option<String>,
    pub mood_sound: Option<MoodSound>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum BiomeCategory {
    Ocean,
    Plains,
    Desert,
    Forest,
    ExtremeHills,
    Taiga,
    Swamp,
    River,
    Nether,
    TheEnd,
    Frozen,
    Mushroom,
    Beach,
    Jungle,
    Mesa,
    Savanna,
    None,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PrecipitationType {
    None,
    Rain,
    Snow,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BiomeSpawner {
    pub entity_type: String,
    pub weight: i32,
    pub min_count: i32,
    pub max_count: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BiomeEffects {
    pub sky_color: u32,
    pub fog_color: u32,
    pub water_color: u32,
    pub water_fog_color: u32,
    pub foliage_color: Option<u32>,
    pub grass_color: Option<u32>,
    pub grass_color_modifier: Option<String>,
    pub ambient_sound: Option<String>,
    pub additions_sound: Option<AdditionsSound>,
    pub mood_sound: Option<MoodSound>,
    pub music: Option<MusicConfig>,
    pub particle: Option<ParticleConfig>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AdditionsSound {
    pub sound: String,
    pub tick_chance: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MoodSound {
    pub sound: String,
    pub tick_delay: i32,
    pub block_search_extent: i32,
    pub offset: f32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MusicConfig {
    pub sound: String,
    pub min_delay: i32,
    pub max_delay: i32,
    pub replace_current_music: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ParticleConfig {
    pub options: ParticleOptions,
    pub probability: f32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ParticleOptions {
    pub particle_type: String,
    pub parameters: HashMap<String, serde_json::Value>,
}

impl Default for BiomeDesignerState {
    fn default() -> Self {
        Self {
            biome: BiomeConfig::default(),
            dirty: false,
        }
    }
}

impl Default for BiomeConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            category: BiomeCategory::Plains,
            temperature: 0.8,
            downfall: 0.4,
            precipitation: PrecipitationType::Rain,
            depth: 0.1,
            scale: 0.2,
            surface_builder: "minecraft:overworld".to_string(),
            carvers: Vec::new(),
            features: Vec::new(),
            spawners: Vec::new(),
            effects: BiomeEffects::default(),
            particle: None,
            ambient_sound: None,
            music: None,
            additions_sound: None,
            mood_sound: None,
        }
    }
}

impl Default for BiomeEffects {
    fn default() -> Self {
        Self {
            sky_color: 0xFF0000FF,
            fog_color: 0xFF808080,
            water_color: 0xFF3F76E4,
            water_fog_color: 0xFF050533,
            foliage_color: None,
            grass_color: None,
            grass_color_modifier: None,
            ambient_sound: None,
            additions_sound: None,
            mood_sound: None,
            music: None,
            particle: None,
        }
    }
}

pub struct BiomeDesigner {
    state: Arc<RwLock<BiomeDesignerState>>,
}

impl BiomeDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(BiomeDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Biome Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_climate(ui);
            ui.add_space(16.0);

            self.show_generation(ui);
            ui.add_space(16.0);

            self.show_spawners(ui);
            ui.add_space(16.0);

            self.show_effects(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Biome ID:");
            ui.text_edit_singleline(&mut state.biome.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.biome.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.biome.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Category:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.biome.category))
                .show_ui(ui, |ui| {
                    for cat in [
                        BiomeCategory::Ocean, BiomeCategory::Plains, BiomeCategory::Desert,
                        BiomeCategory::Forest, BiomeCategory::ExtremeHills, BiomeCategory::Taiga,
                        BiomeCategory::Swamp, BiomeCategory::River, BiomeCategory::Nether,
                        BiomeCategory::TheEnd, BiomeCategory::Frozen, BiomeCategory::Mushroom,
                        BiomeCategory::Beach, BiomeCategory::Jungle, BiomeCategory::Mesa,
                        BiomeCategory::Savanna, BiomeCategory::None,
                    ] {
                        ui.selectable_value(&mut state.biome.category, cat, format!("{:?}", cat));
                    }
                });
        });

        state.dirty = true;
    }

    fn show_climate(&mut self, ui: &mut Ui) {
        ui.heading("Climate");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Temperature:");
            ui.add(egui::DragValue::new(&mut state.biome.temperature).speed(0.01).range(-2.0..=2.0));
        });

        ui.horizontal(|ui| {
            ui.label("Downfall:");
            ui.add(egui::DragValue::new(&mut state.biome.downfall).speed(0.01).range(0.0..=1.0));
        });

        ui.horizontal(|ui| {
            ui.label("Precipitation:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.biome.precipitation))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.biome.precipitation, PrecipitationType::None, "None");
                    ui.selectable_value(&mut state.biome.precipitation, PrecipitationType::Rain, "Rain");
                    ui.selectable_value(&mut state.biome.precipitation, PrecipitationType::Snow, "Snow");
                });
        });

        state.dirty = true;
    }

    fn show_generation(&mut self, ui: &mut Ui) {
        ui.heading("Generation");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Depth:");
            ui.add(egui::DragValue::new(&mut state.biome.depth).speed(0.01).range(-2.0..=2.0));
        });

        ui.horizontal(|ui| {
            ui.label("Scale:");
            ui.add(egui::DragValue::new(&mut state.biome.scale).speed(0.01).range(-2.0..=2.0));
        });

        ui.horizontal(|ui| {
            ui.label("Surface Builder:");
            ui.text_edit_singleline(&mut state.biome.surface_builder);
        });

        ui.label("Carvers (comma-separated):");
        ui.text_edit_singleline(&mut state.biome.carvers.join(", "));

        ui.label("Features (comma-separated):");
        ui.text_edit_singleline(&mut state.biome.features.join(", "));

        state.dirty = true;
    }

    fn show_spawners(&mut self, ui: &mut Ui) {
        ui.heading("Mob Spawners");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Spawner").clicked() {
            state.biome.spawners.push(BiomeSpawner {
                entity_type: String::new(),
                weight: 10,
                min_count: 1,
                max_count: 4,
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, spawner) in state.biome.spawners.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Spawner {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Entity Type:");
                    ui.text_edit_singleline(&mut spawner.entity_type);
                });

                ui.horizontal(|ui| {
                    ui.label("Weight:");
                    ui.add(egui::DragValue::new(&mut spawner.weight).range(1..=1000));
                    ui.label("Min Count:");
                    ui.add(egui::DragValue::new(&mut spawner.min_count).range(1..=100));
                    ui.label("Max Count:");
                    ui.add(egui::DragValue::new(&mut spawner.max_count).range(1..=100));
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.biome.spawners.remove(idx);
        }

        state.dirty = true;
    }

    fn show_effects(&mut self, ui: &mut Ui) {
        ui.heading("Visual Effects");
        ui.separator();

        let mut state = self.state.write();
        let effects = &mut state.biome.effects;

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

        if effects.foliage_color.is_none() {
            effects.foliage_color = Some(0xFF00FF00);
        }
        ui.horizontal(|ui| {
            ui.label("Foliage Color:");
            ui.color_edit_button_srgba(&mut Color32::from_rgba_unmultiplied(
                ((effects.foliage_color.unwrap() >> 16) & 0xFF) as u8,
                ((effects.foliage_color.unwrap() >> 8) & 0xFF) as u8,
                (effects.foliage_color.unwrap() & 0xFF) as u8,
                255,
            ));
        });

        if effects.grass_color.is_none() {
            effects.grass_color = Some(0xFF00FF00);
        }
        ui.horizontal(|ui| {
            ui.label("Grass Color:");
            ui.color_edit_button_srgba(&mut Color32::from_rgba_unmultiplied(
                ((effects.grass_color.unwrap() >> 16) & 0xFF) as u8,
                ((effects.grass_color.unwrap() >> 8) & 0xFF) as u8,
                (effects.grass_color.unwrap() & 0xFF) as u8,
                255,
            ));
        });

        ui.horizontal(|ui| {
            ui.label("Grass Color Modifier:");
            egui::ComboBox::from_label("")
                .selected_text(effects.grass_color_modifier.as_deref().unwrap_or("none"))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut effects.grass_color_modifier, Some("dark_forest".to_string()), "Dark Forest");
                    ui.selectable_value(&mut effects.grass_color_modifier, Some("swamp".to_string()), "Swamp");
                    ui.selectable_value(&mut effects.grass_color_modifier, None, "None");
                });
        });

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let biome = &state.biome;

        let mut result = format!(
            r#"biome {} {{
    display_name = "{}"
    category = {:?}
    temperature = {}
    downfall = {}
    precipitation = {:?}
    depth = {}
    scale = {}
    surface_builder = "{}"
"#,
            biome.id, biome.display_name, biome.category,
            biome.temperature, biome.downfall, biome.precipitation,
            biome.depth, biome.scale, biome.surface_builder
        );

        if !biome.carvers.is_empty() {
            result.push_str(&format!("    carvers = [{}]\n", biome.carvers.iter().map(|s| format!("\"{}\"", s)).collect::<Vec<_>>().join(", ")));
        }

        if !biome.features.is_empty() {
            result.push_str(&format!("    features = [{}]\n", biome.features.iter().map(|s| format!("\"{}\"", s)).collect::<Vec<_>>().join(", ")));
        }

        if !biome.spawners.is_empty() {
            result.push_str("    spawners = [\n");
            for spawner in &biome.spawners {
                result.push_str(&format!(
                    "        {{ entity = \"{}\", weight = {}, min_count = {}, max_count = {} }},\n",
                    spawner.entity_type, spawner.weight, spawner.min_count, spawner.max_count
                ));
            }
            result.push_str("    ]\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for BiomeDesigner {
    fn default() -> Self {
        Self::new()
    }
}