//! Command Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CommandDesignerState {
    pub command: CommandConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CommandConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub description: String,
    pub usage: String,
    pub permission: String,
    pub aliases: Vec<String>,
    pub arguments: Vec<CommandArgument>,
    pub executor: CommandExecutor,
    pub tab_completer: Option<String>,
    pub redirect_target: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CommandArgument {
    pub name: String,
    pub argument_type: ArgumentType,
    pub required: bool,
    pub default: Option<String>,
    pub suggestions: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ArgumentType {
    String,
    Integer,
    Float,
    Boolean,
    Entity,
    Player,
    BlockPos,
    Vec3,
    Vec2,
    ItemStack,
    BlockState,
    Biome,
    Dimension,
    NbtTag,
    NbtPath,
    ScoreHolder,
    Objective,
    Team,
    Particle,
    SoundEvent,
    Function,
    ResourceLocation,
    Time,
    Angle,
    Rotation,
    Color,
    Uuid,
    Component,
    Message,
    Literal,
    GreedyString,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CommandExecutor {
    pub executor_type: ExecutorType,
    pub function: Option<String>,
    pub script: Option<String>,
    pub conditions: Vec<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ExecutorType {
    Function,
    Script,
    BuiltIn,
    Redirect,
}

impl Default for CommandDesignerState {
    fn default() -> Self {
        Self {
            command: CommandConfig::default(),
            dirty: false,
        }
    }
}

impl Default for CommandConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            description: String::new(),
            usage: String::new(),
            permission: "nova.command.default".to_string(),
            aliases: Vec::new(),
            arguments: Vec::new(),
            executor: CommandExecutor::default(),
            tab_completer: None,
            redirect_target: None,
        }
    }
}

impl Default for CommandExecutor {
    fn default() -> Self {
        Self {
            executor_type: ExecutorType::Function,
            function: None,
            script: None,
            conditions: Vec::new(),
        }
    }
}

pub struct CommandDesigner {
    state: Arc<RwLock<CommandDesignerState>>,
}

impl CommandDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(CommandDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Command Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_arguments(ui);
            ui.add_space(16.0);

            self.show_executor(ui);
            ui.add_space(16.0);

            self.show_advanced(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Command ID:");
            ui.text_edit_singleline(&mut state.command.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.command.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.command.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Description:");
            ui.text_edit_multiline(&mut state.command.description);
        });

        ui.horizontal(|ui| {
            ui.label("Usage:");
            ui.text_edit_singleline(&mut state.command.usage);
        });

        ui.horizontal(|ui| {
            ui.label("Permission:");
            ui.text_edit_singleline(&mut state.command.permission);
        });

        ui.label("Aliases (comma-separated):");
        ui.text_edit_singleline(&mut state.command.aliases.join(", "));

        state.dirty = true;
    }

    fn show_arguments(&mut self, ui: &mut Ui) {
        ui.heading("Arguments");
        ui.separator();

        let mut state = self.state.write();

        if ui.button("Add Argument").clicked() {
            state.command.arguments.push(CommandArgument {
                name: String::new(),
                argument_type: ArgumentType::String,
                required: true,
                default: None,
                suggestions: None,
            });
        }

        ui.add_space(8.0);

        let mut to_remove = None;
        for (idx, arg) in state.command.arguments.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Argument {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Name:");
                    ui.text_edit_singleline(&mut arg.name);
                });

                ui.horizontal(|ui| {
                    ui.label("Type:");
                    egui::ComboBox::from_label("")
                        .selected_text(format!("{:?}", arg.argument_type))
                        .show_ui(ui, |ui| {
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::String, "String");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::Integer, "Integer");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::Float, "Float");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::Boolean, "Boolean");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::Entity, "Entity");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::Player, "Player");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::BlockPos, "BlockPos");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::ItemStack, "ItemStack");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::ResourceLocation, "ResourceLocation");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::Function, "Function");
                            ui.selectable_value(&mut arg.argument_type, ArgumentType::GreedyString, "GreedyString");
                        });
                });

                ui.horizontal(|ui| {
                    ui.checkbox(&mut arg.required, "Required");
                });

                ui.horizontal(|ui| {
                    ui.label("Default:");
                    ui.text_edit_singleline(arg.default.get_or_insert_with(String::new));
                    ui.label("Suggestions:");
                    ui.text_edit_singleline(arg.suggestions.get_or_insert_with(String::new));
                });
            });
            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.command.arguments.remove(idx);
        }

        state.dirty = true;
    }

    fn show_executor(&mut self, ui: &mut Ui) {
        ui.heading("Executor");
        ui.separator();

        // Handle executor type selection
        {
            let mut state = self.state.write();
            ui.horizontal(|ui| {
                ui.label("Executor Type:");
                egui::ComboBox::from_label("")
                    .selected_text(format!("{:?}", state.command.executor.executor_type))
                    .show_ui(ui, |ui| {
                        ui.selectable_value(&mut state.command.executor.executor_type, ExecutorType::Function, "Function");
                        ui.selectable_value(&mut state.command.executor.executor_type, ExecutorType::Script, "Script");
                        ui.selectable_value(&mut state.command.executor.executor_type, ExecutorType::BuiltIn, "Built-in");
                        ui.selectable_value(&mut state.command.executor.executor_type, ExecutorType::Redirect, "Redirect");
                    });
            });
        }

        // Handle executor-specific fields
        let exec_type = {
            let state = self.state.read();
            state.command.executor.executor_type
        };

        match exec_type {
            ExecutorType::Function => {
                let mut state = self.state.write();
                ui.horizontal(|ui| {
                    ui.label("Function:");
                    ui.text_edit_singleline(state.command.executor.function.get_or_insert_with(String::new));
                });
            },
            ExecutorType::Script => {
                let mut state = self.state.write();
                ui.label("Script:");
                ui.text_edit_multiline(state.command.executor.script.get_or_insert_with(String::new));
            },
            ExecutorType::Redirect => {
                let mut state = self.state.write();
                ui.horizontal(|ui| {
                    ui.label("Redirect Target:");
                    ui.text_edit_singleline(state.command.redirect_target.get_or_insert_with(String::new));
                });
            },
            _ => {}
        }

        // Handle conditions
        {
            let mut state = self.state.write();
            ui.label("Conditions (one per line):");
            let mut cond_str = state.command.executor.conditions.join("\n");
            ui.text_edit_multiline(&mut cond_str);
            state.command.executor.conditions = cond_str.lines().map(|s| s.to_string()).collect();
            state.dirty = true;
        }
    }

    fn show_advanced(&mut self, ui: &mut Ui) {
        ui.heading("Advanced");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Tab Completer:");
            ui.text_edit_singleline(state.command.tab_completer.get_or_insert_with(String::new));
        });

        state.dirty = true;
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let cmd = &state.command;

        let mut result = format!(
            r#"command {} {{
    display_name = "{}"
    description = "{}"
    usage = "{}"
    permission = "{}"
"#,
            cmd.id, cmd.display_name, cmd.description, cmd.usage, cmd.permission
        );

        if !cmd.aliases.is_empty() {
            result.push_str(&format!("    aliases = [{}]\n", cmd.aliases.iter().map(|a| format!("\"{}\"", a)).collect::<Vec<_>>().join(", ")));
        }

        if !cmd.arguments.is_empty() {
            result.push_str("    arguments = [\n");
            for arg in &cmd.arguments {
                result.push_str(&format!(
                    "        {{ name = \"{}\", type = {:?}, required = {} }},\n",
                    arg.name, arg.argument_type, arg.required
                ));
            }
            result.push_str("    ]\n");
        }

        let exec = &cmd.executor;
        result.push_str(&format!("    executor = {{ type = {:?} }}\n", exec.executor_type));

        if let Some(func) = &exec.function {
            if !func.is_empty() {
                result.push_str(&format!("    executor_function = \"{}\"\n", func));
            }
        }

        if let Some(script) = &exec.script {
            if !script.is_empty() {
                result.push_str(&format!("    executor_script = \"{}\"\n", script));
            }
        }

        if let Some(target) = &cmd.redirect_target {
            if !target.is_empty() {
                result.push_str(&format!("    redirect_target = \"{}\"\n", target));
            }
        }

        if let Some(completer) = &cmd.tab_completer {
            if !completer.is_empty() {
                result.push_str(&format!("    tab_completer = \"{}\"\n", completer));
            }
        }

        result.push_str("}\n");
        result
    }
}

impl Default for CommandDesigner {
    fn default() -> Self {
        Self::new()
    }
}