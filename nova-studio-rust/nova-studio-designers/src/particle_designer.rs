//! Particle Designer for NOVA Studio

use std::collections::HashMap;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ParticleDesignerState {
    pub particle: ParticleConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ParticleConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub particle_type: ParticleType,
    pub texture: String,
    pub lifetime: f32,
    pub size: f32,
    pub size_scale: f32,
    pub color: ParticleColor,
    pub alpha: f32,
    pub alpha_fade: AlphaFade,
    pub gravity: f32,
    pub velocity: ParticleVelocity,
    pub rotation: ParticleRotation,
    pub collision: bool,
    pub lighting: bool,
    pub render_type: RenderType,
    pub parameters: HashMap<String, serde_json::Value>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ParticleType {
    TextureSheet,
    BlockDust,
    ItemTexture,
    BlockTexture,
    EntityEffect,
    Custom,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ParticleColor {
    pub r: f32,
    pub g: f32,
    pub b: f32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AlphaFade {
    None,
    In,
    Out,
    InOut,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ParticleVelocity {
    pub x: f32,
    pub y: f32,
    pub z: f32,
    pub random: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ParticleRotation {
    pub min: f32,
    pub max: f32,
    pub speed: f32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RenderType {
    Translucent,
    Additive,
    Opaque,
}

impl Default for ParticleDesignerState {
    fn default() -> Self {
        Self {
            particle: ParticleConfig::default(),
            dirty: false,
        }
    }
}

impl Default for ParticleConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            particle_type: ParticleType::TextureSheet,
            texture: "minecraft:particle".to_string(),
            lifetime: 1.0,
            size: 0.25,
            size_scale: 1.0,
            color: ParticleColor { r: 1.0, g: 1.0, b: 1.0 },
            alpha: 1.0,
            alpha_fade: AlphaFade::Out,
            gravity: 0.0,
            velocity: ParticleVelocity { x: 0.0, y: 0.0, z: 0.0, random: false },
            rotation: ParticleRotation { min: 0.0, max: 360.0, speed: 0.0 },
            collision: false,
            lighting: false,
            render_type: RenderType::Translucent,
            parameters: HashMap::new(),
        }
    }
}

pub struct ParticleDesigner {
    state: Arc<RwLock<ParticleDesignerState>>,
}

impl ParticleDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(ParticleDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Particle Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_appearance(ui);
            ui.add_space(16.0);

            self.show_motion(ui);
            ui.add_space(16.0);

            self.show_behavior(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Particle ID:");
            ui.text_edit_singleline(&mut state.particle.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.particle.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.particle.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Particle Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.particle.particle_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.particle.particle_type, ParticleType::TextureSheet, "Texture Sheet");
                    ui.selectable_value(&mut state.particle.particle_type, ParticleType::BlockDust, "Block Dust");
                    ui.selectable_value(&mut state.particle.particle_type, ParticleType::ItemTexture, "Item Texture");
                    ui.selectable_value(&mut state.particle.particle_type, ParticleType::BlockTexture, "Block Texture");
                    ui.selectable_value(&mut state.particle.particle_type, ParticleType::EntityEffect, "Entity Effect");
                    ui.selectable_value(&mut state.particle.particle_type, ParticleType::Custom, "Custom");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Texture:");
            ui.text_edit_singleline(&mut state.particle.texture);
        });

        state.dirty = true;
    }

    fn show_appearance(&mut self, ui: &mut Ui) {
        ui.heading("Appearance");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Lifetime (seconds):");
            ui.add(egui::DragValue::new(&mut state.particle.lifetime).speed(0.01).range(0.01..=60.0));
        });

        ui.horizontal(|ui| {
            ui.label("Size:");
            ui.add(egui::DragValue::new(&mut state.particle.size).speed(0.01).range(0.01..=10.0));
        });

        ui.horizontal(|ui| {
            ui.label("Size Scale:");
            ui.add(egui::DragValue::new(&mut state.particle.size_scale).speed(0.01).range(0.01..=10.0));
        });

        ui.horizontal(|ui| {
            ui.label("Color:");
            ui.color_edit_button_rgb(&mut [state.particle.color.r, state.particle.color.g, state.particle.color.b]);
        });

        ui.horizontal(|ui| {
            ui.label("Alpha:");
            ui.add(egui::DragValue::new(&mut state.particle.alpha).speed(0.01).range(0.0..=1.0));
        });

        ui.horizontal(|ui| {
            ui.label("Alpha Fade:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.particle.alpha_fade))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.particle.alpha_fade, AlphaFade::None, "None");
                    ui.selectable_value(&mut state.particle.alpha_fade, AlphaFade::In, "Fade In");
                    ui.selectable_value(&mut state.particle.alpha_fade, AlphaFade::Out, "Fade Out");
                    ui.selectable_value(&mut state.particle.alpha_fade, AlphaFade::InOut, "Fade In/Out");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Render Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.particle.render_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.particle.render_type, RenderType::Translucent, "Translucent");
                    ui.selectable_value(&mut state.particle.render_type, RenderType::Additive, "Additive");
                    ui.selectable_value(&mut state.particle.render_type, RenderType::Opaque, "Opaque");
                });
        });

        state.dirty = true;
    }

    fn show_motion(&mut self, ui: &mut Ui) {
        ui.heading("Motion");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Gravity:");
            ui.add(egui::DragValue::new(&mut state.particle.gravity).speed(0.01).range(-1.0..=1.0));
        });

        ui.horizontal(|ui| {
            ui.label("Velocity X:");
            ui.add(egui::DragValue::new(&mut state.particle.velocity.x).speed(0.01).range(-10.0..=10.0));
            ui.label("Y:");
            ui.add(egui::DragValue::new(&mut state.particle.velocity.y).speed(0.01).range(-10.0..=10.0));
            ui.label("Z:");
            ui.add(egui::DragValue::new(&mut state.particle.velocity.z).speed(0.01).range(-10.0..=10.0));
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.particle.velocity.random, "Random Velocity");
        });

        ui.horizontal(|ui| {
            ui.label("Rotation Min:");
            ui.add(egui::DragValue::new(&mut state.particle.rotation.min).speed(1.0).range(-360.0..=360.0));
            ui.label("Max:");
            ui.add(egui::DragValue::new(&mut state.particle.rotation.max).speed(1.0).range(-360.0..=360.0));
            ui.label("Speed:");
            ui.add(egui::DragValue::new(&mut state.particle.rotation.speed).speed(0.1).range(-360.0..=360.0));
        });

        state.dirty = true;
    }

    fn show_behavior(&mut self, ui: &mut Ui) {
        ui.heading("Behavior");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.particle.collision, "Collision");
            ui.checkbox(&mut state.particle.lighting, "Lighting");
        });

        ui.label("Custom Parameters (JSON):");
        let mut params_json = serde_json::to_string_pretty(&state.particle.parameters).unwrap_or_default();
        ui.text_edit_multiline(&mut params_json);
        if let Ok(parsed) = serde_json::from_str(&params_json) {
            state.particle.parameters = parsed;
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let p = &state.particle;

        let mut result = format!(
            r#"particle {} {{
    display_name = "{}"
    particle_type = {:?}
    texture = "{}"
    lifetime = {}
    size = {}
    size_scale = {}
    color = {{ r = {}, g = {}, b = {} }}
    alpha = {}
    alpha_fade = {:?}
    gravity = {}
    velocity = {{ x = {}, y = {}, z = {}, random = {} }}
    rotation = {{ min = {}, max = {}, speed = {} }}
    collision = {}
    lighting = {}
    render_type = {:?}
"#,
            p.id, p.display_name, p.particle_type, p.texture,
            p.lifetime, p.size, p.size_scale,
            p.color.r, p.color.g, p.color.b,
            p.alpha, p.alpha_fade,
            p.gravity,
            p.velocity.x, p.velocity.y, p.velocity.z, p.velocity.random,
            p.rotation.min, p.rotation.max, p.rotation.speed,
            p.collision, p.lighting, p.render_type
        );

        result.push_str("}\n");
        result
    }
}

impl Default for ParticleDesigner {
    fn default() -> Self {
        Self::new()
    }
}