//! Damage Type Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Color32};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DamageDesignerState {
    pub damage_type: DamageTypeConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DamageTypeConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub description: String,
    pub exhaustion: f32,
    pub scaling: DamageScaling,
    pub effects: DamageEffects,
    pub death_message: DeathMessageConfig,
    pub armor_category: ArmorCategory,
    pub bypasses_armor: bool,
    pub bypasses_invulnerability: bool,
    pub bypasses_magic: bool,
    pub is_fire: bool,
    pub is_explosion: bool,
    pub is_projectile: bool,
    pub is_magic: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DamageScaling {
    pub base: f32,
    pub per_level: f32,
    pub max_level: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DamageEffects {
    pub hurt_sound: Option<String>,
    pub death_sound: Option<String>,
    pub particle: Option<String>,
    pub screen_flash_color: Option<u32>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DeathMessageConfig {
    pub translation_key: String,
    pub fallback: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ArmorCategory {
    None,
    Armor,
    Elytra,
    Shield,
}

impl Default for DamageDesignerState {
    fn default() -> Self {
        Self {
            damage_type: DamageTypeConfig::default(),
            dirty: false,
        }
    }
}

impl Default for DamageTypeConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            description: String::new(),
            exhaustion: 0.0,
            scaling: DamageScaling::default(),
            effects: DamageEffects::default(),
            death_message: DeathMessageConfig::default(),
            armor_category: ArmorCategory::None,
            bypasses_armor: false,
            bypasses_invulnerability: false,
            bypasses_magic: false,
            is_fire: false,
            is_explosion: false,
            is_projectile: false,
            is_magic: false,
        }
    }
}

impl Default for DamageScaling {
    fn default() -> Self {
        Self { base: 1.0, per_level: 0.0, max_level: 0 }
    }
}

impl Default for DamageEffects {
    fn default() -> Self {
        Self { hurt_sound: None, death_sound: None, particle: None, screen_flash_color: None }
    }
}

impl Default for DeathMessageConfig {
    fn default() -> Self {
        Self { translation_key: String::new(), fallback: String::new() }
    }
}

pub struct DamageDesigner {
    state: Arc<RwLock<DamageDesignerState>>,
}

impl DamageDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(DamageDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Damage Type Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_scaling(ui);
            ui.add_space(16.0);

            self.show_effects(ui);
            ui.add_space(16.0);

            self.show_flags(ui);
            ui.add_space(16.0);

            self.show_death_message(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Damage Type ID:");
            ui.text_edit_singleline(&mut state.damage_type.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.damage_type.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.damage_type.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Description:");
            ui.text_edit_multiline(&mut state.damage_type.description);
        });

        ui.horizontal(|ui| {
            ui.label("Exhaustion:");
            ui.add(egui::DragValue::new(&mut state.damage_type.exhaustion).speed(0.01).range(0.0..=1.0));
        });

        state.dirty = true;
    }

    fn show_scaling(&mut self, ui: &mut Ui) {
        ui.heading("Scaling");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Base Damage:");
            ui.add(egui::DragValue::new(&mut state.damage_type.scaling.base).speed(0.1).range(0.0..=1000.0));
        });

        ui.horizontal(|ui| {
            ui.label("Per Level:");
            ui.add(egui::DragValue::new(&mut state.damage_type.scaling.per_level).speed(0.1).range(0.0..=100.0));
        });

        ui.horizontal(|ui| {
            ui.label("Max Level:");
            ui.add(egui::DragValue::new(&mut state.damage_type.scaling.max_level).range(0..=100));
        });

        state.dirty = true;
    }

    fn show_effects(&mut self, ui: &mut Ui) {
        ui.heading("Effects");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Hurt Sound:");
            ui.text_edit_singleline(state.damage_type.effects.hurt_sound.get_or_insert_with(String::new));
        });

        ui.horizontal(|ui| {
            ui.label("Death Sound:");
            ui.text_edit_singleline(state.damage_type.effects.death_sound.get_or_insert_with(String::new));
        });

        ui.horizontal(|ui| {
            ui.label("Particle:");
            ui.text_edit_singleline(state.damage_type.effects.particle.get_or_insert_with(String::new));
        });

        ui.horizontal(|ui| {
            ui.label("Screen Flash Color:");
            if let Some(color) = state.damage_type.effects.screen_flash_color.as_mut() {
                ui.color_edit_button_srgba(&mut Color32::from_rgba_unmultiplied(
                    ((*color >> 16) & 0xFF) as u8,
                    ((*color >> 8) & 0xFF) as u8,
                    (*color & 0xFF) as u8,
                    255,
                ));
            } else if ui.button("Set Color").clicked() {
                state.damage_type.effects.screen_flash_color = Some(0xFFFF0000);
            }
        });

        state.dirty = true;
    }

    fn show_flags(&mut self, ui: &mut Ui) {
        ui.heading("Flags & Categories");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Armor Category:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.damage_type.armor_category))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.damage_type.armor_category, ArmorCategory::None, "None");
                    ui.selectable_value(&mut state.damage_type.armor_category, ArmorCategory::Armor, "Armor");
                    ui.selectable_value(&mut state.damage_type.armor_category, ArmorCategory::Elytra, "Elytra");
                    ui.selectable_value(&mut state.damage_type.armor_category, ArmorCategory::Shield, "Shield");
                });
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.damage_type.bypasses_armor, "Bypasses Armor");
            ui.checkbox(&mut state.damage_type.bypasses_invulnerability, "Bypasses Invulnerability");
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.damage_type.bypasses_magic, "Bypasses Magic Protection");
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.damage_type.is_fire, "Is Fire");
            ui.checkbox(&mut state.damage_type.is_explosion, "Is Explosion");
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.damage_type.is_projectile, "Is Projectile");
            ui.checkbox(&mut state.damage_type.is_magic, "Is Magic");
        });

        state.dirty = true;
    }

    fn show_death_message(&mut self, ui: &mut Ui) {
        ui.heading("Death Message");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Translation Key:");
            ui.text_edit_singleline(&mut state.damage_type.death_message.translation_key);
        });

        ui.horizontal(|ui| {
            ui.label("Fallback:");
            ui.text_edit_singleline(&mut state.damage_type.death_message.fallback);
        });

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let dt = &state.damage_type;

        let mut result = format!(
            r#"damage_type {} {{
    display_name = "{}"
    description = "{}"
    exhaustion = {}
    scaling = {{ base = {}, per_level = {}, max_level = {} }}
    armor_category = {:?}
    bypasses_armor = {}
    bypasses_invulnerability = {}
    bypasses_magic = {}
    is_fire = {}
    is_explosion = {}
    is_projectile = {}
    is_magic = {}
"#,
            dt.id, dt.display_name, dt.description, dt.exhaustion,
            dt.scaling.base, dt.scaling.per_level, dt.scaling.max_level,
            dt.armor_category,
            dt.bypasses_armor, dt.bypasses_invulnerability, dt.bypasses_magic,
            dt.is_fire, dt.is_explosion, dt.is_projectile, dt.is_magic
        );

        let eff = &dt.effects;
        if eff.hurt_sound.is_some() || eff.death_sound.is_some() || eff.particle.is_some() || eff.screen_flash_color.is_some() {
            result.push_str("    effects = {\n");
            if let Some(s) = &eff.hurt_sound { result.push_str(&format!("        hurt_sound = \"{}\"\n", s)); }
            if let Some(s) = &eff.death_sound { result.push_str(&format!("        death_sound = \"{}\"\n", s)); }
            if let Some(s) = &eff.particle { result.push_str(&format!("        particle = \"{}\"\n", s)); }
            if let Some(c) = eff.screen_flash_color { result.push_str(&format!("        screen_flash_color = #{:06X}\n", c & 0xFFFFFF)); }
            result.push_str("    }\n");
        }

        let dm = &dt.death_message;
        if !dm.translation_key.is_empty() || !dm.fallback.is_empty() {
            result.push_str("    death_message = {\n");
            if !dm.translation_key.is_empty() { result.push_str(&format!("        translation_key = \"{}\"\n", dm.translation_key)); }
            if !dm.fallback.is_empty() { result.push_str(&format!("        fallback = \"{}\"\n", dm.fallback)); }
            result.push_str("    }\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for DamageDesigner {
    fn default() -> Self {
        Self::new()
    }
}