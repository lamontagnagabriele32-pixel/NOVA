//! Structure Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct StructureDesignerState {
    pub structure: StructureConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct StructureConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub structure_type: StructureType,
    pub template_pool: String,
    pub biomes: Vec<String>,
    pub spacing: i32,
    pub separation: i32,
    pub salt: i64,
    pub terrain_adaptation: TerrainAdaptation,
    pub projection: ProjectionType,
    pub size: StructureSize,
    pub start_pool: String,
    pub start_jigsaw_name: String,
    pub max_distance_from_center: i32,
    pub pieces: Vec<StructurePiece>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum StructureType {
    Jigsaw,
    SinglePiece,
    Feature,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum TerrainAdaptation {
    None,
    Bury,
    BeardThin,
    BeardBox,
    Encapsulate,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ProjectionType {
    Rigid,
    Flat,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct StructureSize {
    pub width: i32,
    pub height: i32,
    pub depth: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct StructurePiece {
    pub name: String,
    pub template: String,
    pub weight: i32,
    pub anchor: String,
    pub rotation: Rotation,
    pub mirror: Mirror,
    pub integrity: f32,
    pub processors: Vec<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Rotation {
    None,
    Clockwise90,
    Clockwise180,
    CounterClockwise90,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Mirror {
    None,
    LeftRight,
    FrontBack,
}

impl Default for StructureDesignerState {
    fn default() -> Self {
        Self {
            structure: StructureConfig::default(),
            dirty: false,
        }
    }
}

impl Default for StructureConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            structure_type: StructureType::Jigsaw,
            template_pool: String::new(),
            biomes: Vec::new(),
            spacing: 32,
            separation: 8,
            salt: 0,
            terrain_adaptation: TerrainAdaptation::None,
            projection: ProjectionType::Rigid,
            size: StructureSize::default(),
            start_pool: String::new(),
            start_jigsaw_name: "minecraft:empty".to_string(),
            max_distance_from_center: 80,
            pieces: Vec::new(),
        }
    }
}

impl Default for StructureSize {
    fn default() -> Self {
        Self { width: 7, height: 7, depth: 7 }
    }
}

impl Default for StructurePiece {
    fn default() -> Self {
        Self {
            name: String::new(),
            template: String::new(),
            weight: 1,
            anchor: "minecraft:empty".to_string(),
            rotation: Rotation::None,
            mirror: Mirror::None,
            integrity: 1.0,
            processors: Vec::new(),
        }
    }
}

pub struct StructureDesigner {
    state: Arc<RwLock<StructureDesignerState>>,
}

impl StructureDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(StructureDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Structure Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_generation(ui);
            ui.add_space(16.0);

            self.show_jigsaw(ui);
            ui.add_space(16.0);

            self.show_pieces(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Structure ID:");
            ui.text_edit_singleline(&mut state.structure.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.structure.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.structure.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Structure Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.structure.structure_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.structure.structure_type, StructureType::Jigsaw, "Jigsaw");
                    ui.selectable_value(&mut state.structure.structure_type, StructureType::SinglePiece, "Single Piece");
                    ui.selectable_value(&mut state.structure.structure_type, StructureType::Feature, "Feature");
                });
        });

        state.dirty = true;
    }

    fn show_generation(&mut self, ui: &mut Ui) {
        ui.heading("Generation");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Biomes (comma-separated):");
            ui.text_edit_singleline(&mut state.structure.biomes.join(", "));
        });

        ui.horizontal(|ui| {
            ui.label("Spacing:");
            ui.add(egui::DragValue::new(&mut state.structure.spacing).range(1..=1000));
            ui.label("Separation:");
            ui.add(egui::DragValue::new(&mut state.structure.separation).range(1..=1000));
        });

        ui.horizontal(|ui| {
            ui.label("Salt:");
            ui.add(egui::DragValue::new(&mut state.structure.salt).range(i64::MIN..=i64::MAX));
        });

        ui.horizontal(|ui| {
            ui.label("Terrain Adaptation:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.structure.terrain_adaptation))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.structure.terrain_adaptation, TerrainAdaptation::None, "None");
                    ui.selectable_value(&mut state.structure.terrain_adaptation, TerrainAdaptation::Bury, "Bury");
                    ui.selectable_value(&mut state.structure.terrain_adaptation, TerrainAdaptation::BeardThin, "Beard Thin");
                    ui.selectable_value(&mut state.structure.terrain_adaptation, TerrainAdaptation::BeardBox, "Beard Box");
                    ui.selectable_value(&mut state.structure.terrain_adaptation, TerrainAdaptation::Encapsulate, "Encapsulate");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Projection:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.structure.projection))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.structure.projection, ProjectionType::Rigid, "Rigid");
                    ui.selectable_value(&mut state.structure.projection, ProjectionType::Flat, "Flat");
                });
        });

        ui.horizontal(|ui| {
            ui.label("Size - Width:");
            ui.add(egui::DragValue::new(&mut state.structure.size.width).range(1..=100));
            ui.label("Height:");
            ui.add(egui::DragValue::new(&mut state.structure.size.height).range(1..=100));
            ui.label("Depth:");
            ui.add(egui::DragValue::new(&mut state.structure.size.depth).range(1..=100));
        });

        state.dirty = true;
    }

    fn show_jigsaw(&mut self, ui: &mut Ui) {
        ui.heading("Jigsaw Settings");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Template Pool:");
            ui.text_edit_singleline(&mut state.structure.template_pool);
        });

        ui.horizontal(|ui| {
            ui.label("Start Pool:");
            ui.text_edit_singleline(&mut state.structure.start_pool);
        });

        ui.horizontal(|ui| {
            ui.label("Start Jigsaw Name:");
            ui.text_edit_singleline(&mut state.structure.start_jigsaw_name);
        });

        ui.horizontal(|ui| {
            ui.label("Max Distance from Center:");
            ui.add(egui::DragValue::new(&mut state.structure.max_distance_from_center).range(1..=1000));
        });

        state.dirty = true;
    }

    fn show_pieces(&mut self, ui: &mut Ui) {
        ui.heading("Structure Pieces");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Piece").clicked() {
            state.structure.pieces.push(StructurePiece::default());
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, piece) in state.structure.pieces.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Piece {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Name:");
                    ui.text_edit_singleline(&mut piece.name);
                });

                ui.horizontal(|ui| {
                    ui.label("Template:");
                    ui.text_edit_singleline(&mut piece.template);
                });

                ui.horizontal(|ui| {
                    ui.label("Weight:");
                    ui.add(egui::DragValue::new(&mut piece.weight).range(1..=1000));
                });

                ui.horizontal(|ui| {
                    ui.label("Anchor:");
                    ui.text_edit_singleline(&mut piece.anchor);
                });

                ui.horizontal(|ui| {
                    ui.label("Rotation:");
                    egui::ComboBox::from_label("")
                        .selected_text(format!("{:?}", piece.rotation))
                        .show_ui(ui, |ui| {
                            ui.selectable_value(&mut piece.rotation, Rotation::None, "None");
                            ui.selectable_value(&mut piece.rotation, Rotation::Clockwise90, "90° CW");
                            ui.selectable_value(&mut piece.rotation, Rotation::Clockwise180, "180°");
                            ui.selectable_value(&mut piece.rotation, Rotation::CounterClockwise90, "90° CCW");
                        });
                });

                ui.horizontal(|ui| {
                    ui.label("Mirror:");
                    egui::ComboBox::from_label("")
                        .selected_text(format!("{:?}", piece.mirror))
                        .show_ui(ui, |ui| {
                            ui.selectable_value(&mut piece.mirror, Mirror::None, "None");
                            ui.selectable_value(&mut piece.mirror, Mirror::LeftRight, "Left-Right");
                            ui.selectable_value(&mut piece.mirror, Mirror::FrontBack, "Front-Back");
                        });
                });

                ui.horizontal(|ui| {
                    ui.label("Integrity:");
                    ui.add(egui::DragValue::new(&mut piece.integrity).speed(0.01).range(0.0..=1.0));
                });

                ui.label("Processors (comma-separated):");
                ui.text_edit_singleline(&mut piece.processors.join(", "));
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.structure.pieces.remove(idx);
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let s = &state.structure;

        let mut result = format!(
            r#"structure {} {{
    display_name = "{}"
    type = {:?}
    spacing = {}
    separation = {}
    salt = {}
    terrain_adaptation = {:?}
    projection = {:?}
    size = {{ width = {}, height = {}, depth = {} }}
"#,
            s.id, s.display_name, s.structure_type,
            s.spacing, s.separation, s.salt,
            s.terrain_adaptation, s.projection,
            s.size.width, s.size.height, s.size.depth
        );

        if !s.biomes.is_empty() {
            result.push_str(&format!("    biomes = [{}]\n", s.biomes.iter().map(|b| format!("\"{}\"", b)).collect::<Vec<_>>().join(", ")));
        }

        if !s.template_pool.is_empty() {
            result.push_str(&format!("    template_pool = \"{}\"\n", s.template_pool));
        }

        if !s.start_pool.is_empty() {
            result.push_str(&format!("    start_pool = \"{}\"\n", s.start_pool));
        }

        result.push_str(&format!("    start_jigsaw_name = \"{}\"\n", s.start_jigsaw_name));
        result.push_str(&format!("    max_distance_from_center = {}\n", s.max_distance_from_center));

        if !s.pieces.is_empty() {
            result.push_str("    pieces = [\n");
            for piece in &s.pieces {
                result.push_str(&format!(
                    "        {{ name = \"{}\", template = \"{}\", weight = {}, anchor = \"{}\", rotation = {:?}, mirror = {:?}, integrity = {} }},\n",
                    piece.name, piece.template, piece.weight, piece.anchor,
                    piece.rotation, piece.mirror, piece.integrity
                ));
            }
            result.push_str("    ]\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for StructureDesigner {
    fn default() -> Self {
        Self::new()
    }
}