//! Sound Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SoundDesignerState {
    pub sound: SoundConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SoundConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub sound_type: SoundType,
    pub category: SoundCategory,
    pub sounds: Vec<SoundEntry>,
    pub volume: f32,
    pub pitch: f32,
    pub weight: i32,
    pub stream: bool,
    pub preload: bool,
    pub attenuation: AttenuationType,
    pub distance: f32,
    pub subtitles: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SoundType {
    Event,
    Music,
    Record,
    Ambient,
    Voice,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SoundCategory {
    Master,
    Music,
    Record,
    Weather,
    Block,
    Hostile,
    Neutral,
    Player,
    Ambient,
    Voice,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SoundEntry {
    pub name: String,
    pub path: String,
    pub volume: f32,
    pub pitch: f32,
    pub weight: i32,
    pub stream: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AttenuationType {
    None,
    Linear,
    Exponential,
}

impl Default for SoundDesignerState {
    fn default() -> Self {
        Self {
            sound: SoundConfig::default(),
            dirty: false,
        }
    }
}

impl Default for SoundConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            sound_type: SoundType::Event,
            category: SoundCategory::Master,
            sounds: Vec::new(),
            volume: 1.0,
            pitch: 1.0,
            weight: 1,
            stream: false,
            preload: false,
            attenuation: AttenuationType::Linear,
            distance: 16.0,
            subtitles: None,
        }
    }
}

pub struct SoundDesigner {
    state: Arc<RwLock<SoundDesignerState>>,
}

impl SoundDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(SoundDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Sound Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_sound_entries(ui);
            ui.add_space(16.0);

            self.show_audio_settings(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Sound ID:");
            ui.text_edit_singleline(&mut state.sound.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.sound.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.sound.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Sound Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.sound.sound_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.sound.sound_type, SoundType::Event, "Event");
                    ui.selectable_value(&mut state.sound.sound_type, SoundType::Music, "Music");
                    ui.selectable_value(&mut state.sound.sound_type, SoundType::Record, "Record");
                    ui.selectable_value(&mut state.sound.sound_type, SoundType::Ambient, "Ambient");
                    ui.selectable_value(&mut state.sound.sound_type, SoundType::Voice, "Voice");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Category:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.sound.category))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Master, "Master");
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Music, "Music");
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Record, "Record");
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Weather, "Weather");
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Block, "Block");
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Hostile, "Hostile");
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Neutral, "Neutral");
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Player, "Player");
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Ambient, "Ambient");
                    ui.selectable_value(&mut state.sound.category, SoundCategory::Voice, "Voice");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Subtitles:");
            ui.text_edit_singleline(state.sound.subtitles.get_or_insert_with(String::new));
        });

        state.dirty = true;
    }

    fn show_sound_entries(&mut self, ui: &mut Ui) {
        ui.heading("Sound Entries");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Sound Entry").clicked() {
            state.sound.sounds.push(SoundEntry {
                name: String::new(),
                path: String::new(),
                volume: 1.0,
                pitch: 1.0,
                weight: 1,
                stream: false,
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, entry) in state.sound.sounds.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Entry {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Name:");
                    ui.text_edit_singleline(&mut entry.name);
                });

                ui.horizontal(|ui| {
                    ui.label("Path:");
                    ui.text_edit_singleline(&mut entry.path);
                });

                ui.horizontal(|ui| {
                    ui.label("Volume:");
                    ui.add(egui::DragValue::new(&mut entry.volume).speed(0.01).range(0.0..=10.0));
                    ui.label("Pitch:");
                    ui.add(egui::DragValue::new(&mut entry.pitch).speed(0.01).range(0.0..=2.0));
                    ui.label("Weight:");
                    ui.add(egui::DragValue::new(&mut entry.weight).range(1..=1000));
                });

                ui.horizontal(|ui| {
                    ui.checkbox(&mut entry.stream, "Stream");
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.sound.sounds.remove(idx);
        }

        state.dirty = true;
    }

    fn show_audio_settings(&mut self, ui: &mut Ui) {
        ui.heading("Audio Settings");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Volume:");
            ui.add(egui::DragValue::new(&mut state.sound.volume).speed(0.01).range(0.0..=10.0));
        });

        ui.horizontal(|ui| {
            ui.label("Pitch:");
            ui.add(egui::DragValue::new(&mut state.sound.pitch).speed(0.01).range(0.0..=2.0));
        });

        ui.horizontal(|ui| {
            ui.label("Weight:");
            ui.add(egui::DragValue::new(&mut state.sound.weight).range(1..=1000));
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.sound.stream, "Stream");
            ui.checkbox(&mut state.sound.preload, "Preload");
        });

        ui.horizontal(|ui| {
            ui.label("Attenuation:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.sound.attenuation))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.sound.attenuation, AttenuationType::None, "None");
                    ui.selectable_value(&mut state.sound.attenuation, AttenuationType::Linear, "Linear");
                    ui.selectable_value(&mut state.sound.attenuation, AttenuationType::Exponential, "Exponential");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Distance:");
            ui.add(egui::DragValue::new(&mut state.sound.distance).speed(0.1).range(0.0..=1000.0));
        });

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let s = &state.sound;

        let mut result = format!(
            r#"sound {} {{
    display_name = "{}"
    sound_type = {:?}
    category = {:?}
    volume = {}
    pitch = {}
    weight = {}
    stream = {}
    preload = {}
    attenuation = {:?}
    distance = {}
"#,
            s.id, s.display_name, s.sound_type, s.category,
            s.volume, s.pitch, s.weight, s.stream, s.preload,
            s.attenuation, s.distance
        );

        if let Some(sub) = &s.subtitles {
            if !sub.is_empty() {
                result.push_str(&format!("    subtitles = \"{}\"\n", sub));
            }
        }

        if !s.sounds.is_empty() {
            result.push_str("    sounds = [\n");
            for entry in &s.sounds {
                result.push_str(&format!(
                    "        {{ name = \"{}\", path = \"{}\", volume = {}, pitch = {}, weight = {}, stream = {} }},\n",
                    entry.name, entry.path, entry.volume, entry.pitch, entry.weight, entry.stream
                ));
            }
            result.push_str("    ]\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for SoundDesigner {
    fn default() -> Self {
        Self::new()
    }
}