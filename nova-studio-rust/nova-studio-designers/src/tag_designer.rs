//! Tag Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TagDesignerState {
    pub tag: TagConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TagConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub tag_type: TagType,
    pub values: Vec<TagEntry>,
    pub replace: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum TagType {
    Block,
    Item,
    EntityType,
    Fluid,
    GameEvent,
    Biome,
    DamageType,
    Enchantment,
    Function,
    Instrument,
    MobEffect,
    PaintingVariant,
    PointOfInterestType,
    Structure,
    WorldgenBiome,
    WorldgenCarver,
    WorldgenFeature,
    WorldgenStructure,
    WorldgenSurfaceBuilder,
    WorldgenTreeDecorator,
    WorldgenTrunkPlacer,
    WorldgenFoliagePlacer,
    WorldgenRootPlacer,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TagEntry {
    pub id: String,
    pub required: bool,
}

impl Default for TagDesignerState {
    fn default() -> Self {
        Self {
            tag: TagConfig::default(),
            dirty: false,
        }
    }
}

impl Default for TagConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            tag_type: TagType::Item,
            values: Vec::new(),
            replace: false,
        }
    }
}

pub struct TagDesigner {
    state: Arc<RwLock<TagDesignerState>>,
}

impl TagDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(TagDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Tag Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_entries(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Tag ID:");
            ui.text_edit_singleline(&mut state.tag.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.tag.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.tag.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Tag Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.tag.tag_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.tag.tag_type, TagType::Block, "Block");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::Item, "Item");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::EntityType, "Entity Type");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::Fluid, "Fluid");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::GameEvent, "Game Event");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::Biome, "Biome");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::DamageType, "Damage Type");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::Enchantment, "Enchantment");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::Function, "Function");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::Instrument, "Instrument");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::MobEffect, "Mob Effect");
                    ui.selectable_value(&mut state.tag.tag_type, TagType::Structure, "Structure");
                    // Add more as needed
                });
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.tag.replace, "Replace (instead of append)");
        });

        state.dirty = true;
    }

    fn show_entries(&mut self, ui: &mut Ui) {
        ui.heading("Tag Entries");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Entry").clicked() {
            state.tag.values.push(TagEntry {
                id: String::new(),
                required: true,
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, entry) in state.tag.values.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Entry {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("ID:");
                    ui.text_edit_singleline(&mut entry.id);
                    ui.checkbox(&mut entry.required, "Required");
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.tag.values.remove(idx);
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let tag = &state.tag;

        let mut result = format!(
            r#"tag {} {{
    display_name = "{}"
    type = {:?}
    replace = {}
    values = [
"#,
            tag.id, tag.display_name, tag.tag_type, tag.replace
        );

        for entry in &tag.values {
            result.push_str(&format!("        {{ id = \"{}\", required = {} }},\n", entry.id, entry.required));
        }

        result.push_str("    ]\n");
        result.push_str("}\n");
        result
    }
}

impl Default for TagDesigner {
    fn default() -> Self {
        Self::new()
    }
}