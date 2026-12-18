//! Data Component Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DataDesignerState {
    pub data_component: DataComponentConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DataComponentConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub data_type: DataType,
    pub fields: Vec<DataField>,
    pub network_sync: bool,
    pub save: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum DataType {
    Entity,
    BlockEntity,
    ItemStack,
    Player,
    Level,
    Chunk,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DataField {
    pub name: String,
    pub field_type: FieldType,
    pub default_value: String,
    pub description: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum FieldType {
    Byte,
    Short,
    Int,
    Long,
    Float,
    Double,
    Boolean,
    String,
    ByteArray,
    IntArray,
    LongArray,
    List,
    Compound,
    UUID,
    BlockPos,
    Vec3,
    Vec2,
    Quaternion,
    Custom(String),
}

impl Default for DataDesignerState {
    fn default() -> Self {
        Self {
            data_component: DataComponentConfig::default(),
            dirty: false,
        }
    }
}

impl Default for DataComponentConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            data_type: DataType::Entity,
            fields: Vec::new(),
            network_sync: true,
            save: true,
        }
    }
}

pub struct DataDesigner {
    state: Arc<RwLock<DataDesignerState>>,
}

impl DataDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(DataDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Data Component Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_fields(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Component ID:");
            ui.text_edit_singleline(&mut state.data_component.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.data_component.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.data_component.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Data Type:");
            egui::ComboBox::from_label("")
                .selected_text(format!("{:?}", state.data_component.data_type))
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut state.data_component.data_type, DataType::Entity, "Entity");
                    ui.selectable_value(&mut state.data_component.data_type, DataType::BlockEntity, "Block Entity");
                    ui.selectable_value(&mut state.data_component.data_type, DataType::ItemStack, "Item Stack");
                    ui.selectable_value(&mut state.data_component.data_type, DataType::Player, "Player");
                    ui.selectable_value(&mut state.data_component.data_type, DataType::Level, "Level");
                    ui.selectable_value(&mut state.data_component.data_type, DataType::Chunk, "Chunk");
                });
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.data_component.network_sync, "Network Sync");
            ui.checkbox(&mut state.data_component.save, "Save to Disk");
        });

        state.dirty = true;
    }

    fn show_fields(&mut self, ui: &mut Ui) {
        ui.heading("Fields");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Field").clicked() {
            state.data_component.fields.push(DataField {
                name: String::new(),
                field_type: FieldType::Int,
                default_value: "0".to_string(),
                description: String::new(),
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, field) in state.data_component.fields.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Field {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Name:");
                    ui.text_edit_singleline(&mut field.name);
                });

                ui.horizontal(|ui| {
                    ui.label("Type:");
                    let type_str = match &field.field_type {
                        FieldType::Custom(s) => s.clone(),
                        _ => format!("{:?}", field.field_type),
                    };
                    egui::ComboBox::from_label("")
                        .selected_text(type_str)
                        .show_ui(ui, |ui| {
                            ui.selectable_value(&mut field.field_type, FieldType::Byte, "Byte");
                            ui.selectable_value(&mut field.field_type, FieldType::Short, "Short");
                            ui.selectable_value(&mut field.field_type, FieldType::Int, "Int");
                            ui.selectable_value(&mut field.field_type, FieldType::Long, "Long");
                            ui.selectable_value(&mut field.field_type, FieldType::Float, "Float");
                            ui.selectable_value(&mut field.field_type, FieldType::Double, "Double");
                            ui.selectable_value(&mut field.field_type, FieldType::Boolean, "Boolean");
                            ui.selectable_value(&mut field.field_type, FieldType::String, "String");
                            ui.selectable_value(&mut field.field_type, FieldType::ByteArray, "Byte Array");
                            ui.selectable_value(&mut field.field_type, FieldType::IntArray, "Int Array");
                            ui.selectable_value(&mut field.field_type, FieldType::LongArray, "Long Array");
                            ui.selectable_value(&mut field.field_type, FieldType::List, "List");
                            ui.selectable_value(&mut field.field_type, FieldType::Compound, "Compound");
                            ui.selectable_value(&mut field.field_type, FieldType::UUID, "UUID");
                            ui.selectable_value(&mut field.field_type, FieldType::BlockPos, "BlockPos");
                            ui.selectable_value(&mut field.field_type, FieldType::Vec3, "Vec3");
                            ui.selectable_value(&mut field.field_type, FieldType::Vec2, "Vec2");
                            ui.selectable_value(&mut field.field_type, FieldType::Quaternion, "Quaternion");
                        });
                });

                ui.horizontal(|ui| {
                    ui.label("Default Value:");
                    ui.text_edit_singleline(&mut field.default_value);
                });

                ui.horizontal(|ui| {
                    ui.label("Description:");
                    ui.text_edit_singleline(&mut field.description);
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.data_component.fields.remove(idx);
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let dc = &state.data_component;

        let mut result = format!(
            r#"data_component {} {{
    display_name = "{}"
    type = {:?}
    network_sync = {}
    save = {}
    fields = [
"#,
            dc.id, dc.display_name, dc.data_type, dc.network_sync, dc.save
        );

        for field in &dc.fields {
            let type_str = match &field.field_type {
                FieldType::Custom(s) => format!("Custom(\"{}\")", s),
                _ => format!("{:?}", field.field_type),
            };
            result.push_str(&format!(
                "        {{ name = \"{}\", type = {}, default = \"{}\", description = \"{}\" }},\n",
                field.name, type_str, field.default_value, field.description
            ));
        }

        result.push_str("    ]\n");
        result.push_str("}\n");
        result
    }
}

impl Default for DataDesigner {
    fn default() -> Self {
        Self::new()
    }
}