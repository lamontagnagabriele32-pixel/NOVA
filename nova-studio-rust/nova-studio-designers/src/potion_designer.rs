//! Potion Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Color32};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PotionDesignerState {
    pub potion: PotionConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PotionConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub description: String,
    pub effects: Vec<PotionEffect>,
    pub ingredients: Vec<PotionIngredient>,
    pub base_potion: Option<String>,
    pub splash: bool,
    pub lingering: bool,
    pub extendable: bool,
    pub enhanced: bool,
    pub color: u32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PotionEffect {
    pub effect: String,
    pub duration: i32,
    pub amplifier: i32,
    pub ambient: bool,
    pub show_particles: bool,
    pub show_icon: bool,
    pub hidden_effect: Option<Box<PotionEffect>>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PotionIngredient {
    pub item: String,
    pub count: i32,
    pub slot: i32,
}

impl Default for PotionDesignerState {
    fn default() -> Self {
        Self {
            potion: PotionConfig::default(),
            dirty: false,
        }
    }
}

impl Default for PotionConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            description: String::new(),
            effects: Vec::new(),
            ingredients: Vec::new(),
            base_potion: Some("minecraft:water".to_string()),
            splash: false,
            lingering: false,
            extendable: true,
            enhanced: true,
            color: 0xFF0000FF,
        }
    }
}

impl Default for PotionEffect {
    fn default() -> Self {
        Self {
            effect: String::new(),
            duration: 600,
            amplifier: 0,
            ambient: false,
            show_particles: true,
            show_icon: true,
            hidden_effect: None,
        }
    }
}

impl Default for PotionIngredient {
    fn default() -> Self {
        Self { item: String::new(), count: 1, slot: 0 }
    }
}

pub struct PotionDesigner {
    state: Arc<RwLock<PotionDesignerState>>,
}

impl PotionDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(PotionDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Potion Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_effects(ui);
            ui.add_space(16.0);

            self.show_brewing(ui);
            ui.add_space(16.0);

            self.show_variants(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Potion ID:");
            ui.text_edit_singleline(&mut state.potion.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.potion.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.potion.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Description:");
            ui.text_edit_multiline(&mut state.potion.description);
        });

        ui.horizontal(|ui| {
            ui.label("Color:");
            ui.color_edit_button_srgba(&mut Color32::from_rgba_unmultiplied(
                ((state.potion.color >> 16) & 0xFF) as u8,
                ((state.potion.color >> 8) & 0xFF) as u8,
                (state.potion.color & 0xFF) as u8,
                255,
            ));
        });

        ui.horizontal(|ui| {
            ui.label("Base Potion:");
            ui.text_edit_singleline(state.potion.base_potion.get_or_insert_with(String::new));
        });

        state.dirty = true;
    }

    fn show_effects(&mut self, ui: &mut Ui) {
        ui.heading("Effects");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Effect").clicked() {
            state.potion.effects.push(PotionEffect::default());
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, effect) in state.potion.effects.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Effect {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Effect:");
                    egui::ComboBox::from_label("")
                        .selected_text(&effect.effect)
                        .show_ui(ui, |ui| {
                            for e in COMMON_EFFECTS {
                                ui.selectable_value(&mut effect.effect, e.to_string(), *e);
                            }
                        });
                });

                ui.horizontal(|ui| {
                    ui.label("Duration (ticks):");
                    ui.add(egui::DragValue::new(&mut effect.duration).range(1..=1000000));
                    ui.label("Amplifier:");
                    ui.add(egui::DragValue::new(&mut effect.amplifier).range(0..=100));
                });

                ui.horizontal(|ui| {
                    ui.checkbox(&mut effect.ambient, "Ambient");
                    ui.checkbox(&mut effect.show_particles, "Show Particles");
                    ui.checkbox(&mut effect.show_icon, "Show Icon");
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.potion.effects.remove(idx);
        }

        state.dirty = true;
    }

    fn show_brewing(&mut self, ui: &mut Ui) {
        ui.heading("Brewing Recipe");
        ui.separator();

        let mut state = self.state.write();

        ui.label("Ingredients:");

        if ui.button("Add Ingredient").clicked() {
            state.potion.ingredients.push(PotionIngredient::default());
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, ing) in state.potion.ingredients.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Ingredient {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Item:");
                    ui.text_edit_singleline(&mut ing.item);
                    ui.label("Count:");
                    ui.add(egui::DragValue::new(&mut ing.count).range(1..=64));
                    ui.label("Slot:");
                    ui.add(egui::DragValue::new(&mut ing.slot).range(0..=2));
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.potion.ingredients.remove(idx);
        }

        state.dirty = true;
    }

    fn show_variants(&mut self, ui: &mut Ui) {
        ui.heading("Variants");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.potion.splash, "Splash Potion");
            ui.checkbox(&mut state.potion.lingering, "Lingering Potion");
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.potion.extendable, "Extendable (Redstone)");
            ui.checkbox(&mut state.potion.enhanced, "Enhanceable (Glowstone)");
        });

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let p = &state.potion;

        let mut result = format!(
            r#"potion {} {{
    display_name = "{}"
    description = "{}"
    color = #{:06X}
    base_potion = "{}"
    splash = {}
    lingering = {}
    extendable = {}
    enhanced = {}
"#,
            p.id, p.display_name, p.description, p.color & 0xFFFFFF,
            p.base_potion.as_deref().unwrap_or("minecraft:water"),
            p.splash, p.lingering, p.extendable, p.enhanced
        );

        if !p.effects.is_empty() {
            result.push_str("    effects = [\n");
            for eff in &p.effects {
                result.push_str(&format!(
                    "        {{ effect = \"{}\", duration = {}, amplifier = {}, ambient = {}, show_particles = {}, show_icon = {} }},\n",
                    eff.effect, eff.duration, eff.amplifier, eff.ambient, eff.show_particles, eff.show_icon
                ));
            }
            result.push_str("    ]\n");
        }

        if !p.ingredients.is_empty() {
            result.push_str("    ingredients = [\n");
            for ing in &p.ingredients {
                result.push_str(&format!("        {{ item = \"{}\", count = {}, slot = {} }},\n", ing.item, ing.count, ing.slot));
            }
            result.push_str("    ]\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for PotionDesigner {
    fn default() -> Self {
        Self::new()
    }
}

const COMMON_EFFECTS: &[&str] = &[
    "SPEED", "SLOWNESS", "HASTE", "MINING_FATIGUE", "STRENGTH", "WEAKNESS",
    "INSTANT_HEALTH", "INSTANT_DAMAGE", "JUMP_BOOST", "NAUSEA", "REGENERATION",
    "RESISTANCE", "FIRE_RESISTANCE", "WATER_BREATHING", "INVISIBILITY", "BLINDNESS",
    "NIGHT_VISION", "HUNGER", "POISON", "WITHER", "HEALTH_BOOST", "ABSORPTION",
    "SATURATION", "GLOWING", "LEVITATION", "LUCK", "UNLUCK", "SLOW_FALLING",
    "CONDUIT_POWER", "DOLPHINS_GRACE", "BAD_OMEN", "HERO_OF_THE_VILLAGE",
    "DARKNESS", "TRIAL_OMEN", "RAID_OMEN",
];