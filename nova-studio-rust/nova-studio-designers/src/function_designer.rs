//! Function Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FunctionDesignerState {
    pub function: FunctionConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FunctionConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub description: String,
    pub commands: Vec<FunctionCommand>,
    pub tags: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FunctionCommand {
    pub command: String,
    pub conditional: bool,
    pub run_as: Option<String>,
    pub at: Option<String>,
    pub anchored: Option<String>,
    pub facing: Option<String>,
    pub in_dimension: Option<String>,
}

impl Default for FunctionDesignerState {
    fn default() -> Self {
        Self {
            function: FunctionConfig::default(),
            dirty: false,
        }
    }
}

impl Default for FunctionConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            description: String::new(),
            commands: Vec::new(),
            tags: Vec::new(),
        }
    }
}

pub struct FunctionDesigner {
    state: Arc<RwLock<FunctionDesignerState>>,
}

impl FunctionDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(FunctionDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Function Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_commands(ui);
            ui.add_space(16.0);

            self.show_tags(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Function ID:");
            ui.text_edit_singleline(&mut state.function.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.function.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.function.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Description:");
            ui.text_edit_multiline(&mut state.function.description);
        });

        state.dirty = true;
    }

    fn show_commands(&mut self, ui: &mut Ui) {
        ui.heading("Commands");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Command").clicked() {
            state.function.commands.push(FunctionCommand {
                command: String::new(),
                conditional: false,
                run_as: None,
                at: None,
                anchored: None,
                facing: None,
                in_dimension: None,
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, cmd) in state.function.commands.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Command {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Command:");
                    ui.text_edit_singleline(&mut cmd.command);
                });

                ui.horizontal(|ui| {
                    ui.checkbox(&mut cmd.conditional, "Conditional (execute if)");
                });

                ui.horizontal(|ui| {
                    ui.label("Run As:");
                    ui.text_edit_singleline(cmd.run_as.get_or_insert_with(String::new));
                    ui.label("At:");
                    ui.text_edit_singleline(cmd.at.get_or_insert_with(String::new));
                });

                ui.horizontal(|ui| {
                    ui.label("Anchored:");
                    ui.text_edit_singleline(cmd.anchored.get_or_insert_with(String::new));
                    ui.label("Facing:");
                    ui.text_edit_singleline(cmd.facing.get_or_insert_with(String::new));
                });

                ui.horizontal(|ui| {
                    ui.label("In Dimension:");
                    ui.text_edit_singleline(cmd.in_dimension.get_or_insert_with(String::new));
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.function.commands.remove(idx);
        }

        state.dirty = true;
    }

    fn show_tags(&mut self, ui: &mut Ui) {
        ui.heading("Tags");
        ui.separator();

        let mut state = self.state.write();

        ui.label("Function tags (e.g., minecraft:tick, minecraft:load):");

        if ui.button("Add Tag").clicked() {
            state.function.tags.push(String::new());
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, tag) in state.function.tags.iter_mut().enumerate() {
            ui.horizontal(|ui| {
                ui.label(format!("Tag {}:", idx + 1));
                if ui.button("✕").clicked() {
                    to_remove = Some(idx);
                }
                ui.text_edit_singleline(tag);
            });
        }

        if let Some(idx) = to_remove {
            state.function.tags.remove(idx);
        }

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let func = &state.function;

        let mut result = format!(
            r#"function {} {{
    display_name = "{}"
    description = "{}"
"#,
            func.id, func.display_name, func.description
        );

        if !func.tags.is_empty() {
            result.push_str(&format!("    tags = [{}]\n", func.tags.iter().map(|t| format!("\"{}\"", t)).collect::<Vec<_>>().join(", ")));
        }

        if !func.commands.is_empty() {
            result.push_str("    commands = [\n");
            for cmd in &func.commands {
                let mut cmd_str = format!("        \"{}\"", cmd.command);
                if cmd.conditional {
                    cmd_str.push_str(" (conditional)");
                }
                if let Some(ra) = &cmd.run_as { cmd_str.push_str(&format!(" run_as={}", ra)); }
                if let Some(at) = &cmd.at { cmd_str.push_str(&format!(" at={}", at)); }
                if let Some(an) = &cmd.anchored { cmd_str.push_str(&format!(" anchored={}", an)); }
                if let Some(fa) = &cmd.facing { cmd_str.push_str(&format!(" facing={}", fa)); }
                if let Some(dim) = &cmd.in_dimension { cmd_str.push_str(&format!(" in={}", dim)); }
                result.push_str(&format!("{},\n", cmd_str));
            }
            result.push_str("    ]\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for FunctionDesigner {
    fn default() -> Self {
        Self::new()
    }
}