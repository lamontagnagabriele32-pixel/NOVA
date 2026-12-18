//! Command palette component for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Vec2, Color32, Stroke, Sense, Rect, Pos2, Align2, RichText, Id, TextStyle, Key, epaint::Shadow};
use nova_studio_core::{AppState, NovaSettings, NovaProject, ProjectManager, SettingsManager};
use crate::themes::Theme;
use crate::main_window::AppAction;

pub struct CommandPalette {
    pub query: String,
    pub selected_index: usize,
    pub commands: Vec<Command>,
    pub filtered_commands: Vec<usize>,
    pub show_recent: bool,
    pub recent_commands: Vec<String>,
}

#[derive(Clone)]
pub struct Command {
    pub id: String,
    pub title: String,
    pub description: String,
    pub category: CommandCategory,
    pub shortcut: Option<String>,
    pub action: CommandAction,
}

#[derive(Clone, PartialEq)]
pub enum CommandCategory {
    File,
    Edit,
    View,
    Project,
    Debug,
    Terminal,
    Extensions,
    Settings,
    Help,
    Nova,
}

#[derive(Clone)]
pub enum CommandAction {
    Builtin(BuiltinCommand),
}

#[derive(Clone, Copy, PartialEq)]
pub enum BuiltinCommand {
    NewProject,
    OpenProject,
    NewFile,
    SaveFile,
    SaveAllFiles,
    CloseFile,
    CloseAllFiles,
    Settings,
    CommandPalette,
    ToggleSidebar,
    TogglePanel,
    ToggleTheme,
    BuildProject,
    RunProject,
    ValidateProject,
    DoctorProject,
    InspectProject,
    StartDebugging,
    StopDebugging,
    RestartDebugging,
    ToggleBreakpoint,
    StepOver,
    StepInto,
    StepOut,
    Continue,
    NewTerminal,
    SplitTerminal,
    KillTerminal,
    ShowWelcome,
    ShowKeyboardShortcuts,
    ShowReleaseNotes,
    About,
    CreateMod,
    ValidateMod,
    ReloadMod,
    OpenDesigner,
    OpenWiki,
}

impl CommandPalette {
    pub fn new() -> Self {
        let commands = Self::build_commands();
        Self {
            query: String::new(),
            selected_index: 0,
            commands,
            filtered_commands: Vec::new(),
            show_recent: true,
            recent_commands: Vec::new(),
        }
    }

    fn build_commands() -> Vec<Command> {
        vec![
            // File commands
            Command {
                id: "file.newProject".to_string(),
                title: "New Project".to_string(),
                description: "Create a new NOVA mod project".to_string(),
                category: CommandCategory::File,
                shortcut: Some("Ctrl+Shift+N".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::NewProject),
            },
            Command {
                id: "file.openProject".to_string(),
                title: "Open Project".to_string(),
                description: "Open an existing NOVA mod project".to_string(),
                category: CommandCategory::File,
                shortcut: Some("Ctrl+O".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::OpenProject),
            },
            Command {
                id: "file.newFile".to_string(),
                title: "New File".to_string(),
                description: "Create a new file".to_string(),
                category: CommandCategory::File,
                shortcut: Some("Ctrl+N".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::NewFile),
            },
            Command {
                id: "file.save".to_string(),
                title: "Save".to_string(),
                description: "Save the active file".to_string(),
                category: CommandCategory::File,
                shortcut: Some("Ctrl+S".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::SaveFile),
            },
            Command {
                id: "file.saveAll".to_string(),
                title: "Save All".to_string(),
                description: "Save all open files".to_string(),
                category: CommandCategory::File,
                shortcut: Some("Ctrl+K S".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::SaveAllFiles),
            },
            Command {
                id: "file.closeFile".to_string(),
                title: "Close File".to_string(),
                description: "Close the active file".to_string(),
                category: CommandCategory::File,
                shortcut: Some("Ctrl+W".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::CloseFile),
            },
            Command {
                id: "file.closeAll".to_string(),
                title: "Close All Files".to_string(),
                description: "Close all open files".to_string(),
                category: CommandCategory::File,
                shortcut: Some("Ctrl+K W".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::CloseAllFiles),
            },

            // Edit commands
            Command {
                id: "edit.undo".to_string(),
                title: "Undo".to_string(),
                description: "Undo last action".to_string(),
                category: CommandCategory::Edit,
                shortcut: Some("Ctrl+Z".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::NewFile), // placeholder
            },
            Command {
                id: "edit.redo".to_string(),
                title: "Redo".to_string(),
                description: "Redo last undone action".to_string(),
                category: CommandCategory::Edit,
                shortcut: Some("Ctrl+Y".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::NewFile),
            },
            Command {
                id: "edit.find".to_string(),
                title: "Find".to_string(),
                description: "Find in current file".to_string(),
                category: CommandCategory::Edit,
                shortcut: Some("Ctrl+F".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::NewFile),
            },
            Command {
                id: "edit.replace".to_string(),
                title: "Replace".to_string(),
                description: "Replace in current file".to_string(),
                category: CommandCategory::Edit,
                shortcut: Some("Ctrl+H".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::NewFile),
            },
            Command {
                id: "edit.gotoLine".to_string(),
                title: "Go to Line".to_string(),
                description: "Go to a specific line number".to_string(),
                category: CommandCategory::Edit,
                shortcut: Some("Ctrl+G".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::NewFile),
            },
            Command {
                id: "edit.toggleComment".to_string(),
                title: "Toggle Line Comment".to_string(),
                description: "Toggle comment on selected lines".to_string(),
                category: CommandCategory::Edit,
                shortcut: Some("Ctrl+/".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::NewFile),
            },

            // View commands
            Command {
                id: "view.toggleSidebar".to_string(),
                title: "Toggle Sidebar".to_string(),
                description: "Show or hide the sidebar".to_string(),
                category: CommandCategory::View,
                shortcut: Some("Ctrl+B".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::ToggleSidebar),
            },
            Command {
                id: "view.togglePanel".to_string(),
                title: "Toggle Panel".to_string(),
                description: "Show or hide the bottom panel".to_string(),
                category: CommandCategory::View,
                shortcut: Some("Ctrl+J".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::TogglePanel),
            },
            Command {
                id: "view.toggleTheme".to_string(),
                title: "Toggle Theme".to_string(),
                description: "Switch between dark and light theme".to_string(),
                category: CommandCategory::View,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::ToggleTheme),
            },
            Command {
                id: "view.commandPalette".to_string(),
                title: "Command Palette".to_string(),
                description: "Open the command palette".to_string(),
                category: CommandCategory::View,
                shortcut: Some("Ctrl+Shift+P".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::CommandPalette),
            },

            // Project commands
            Command {
                id: "project.build".to_string(),
                title: "Build Project".to_string(),
                description: "Build the current NOVA project".to_string(),
                category: CommandCategory::Project,
                shortcut: Some("Ctrl+Shift+B".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::BuildProject),
            },
            Command {
                id: "project.run".to_string(),
                title: "Run Project".to_string(),
                description: "Run the current NOVA project".to_string(),
                category: CommandCategory::Project,
                shortcut: Some("F5".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::RunProject),
            },
            Command {
                id: "project.validate".to_string(),
                title: "Validate Project".to_string(),
                description: "Validate the current NOVA project".to_string(),
                category: CommandCategory::Project,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::ValidateProject),
            },
            Command {
                id: "project.doctor".to_string(),
                title: "Doctor".to_string(),
                description: "Run NOVA doctor to check environment".to_string(),
                category: CommandCategory::Project,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::DoctorProject),
            },
            Command {
                id: "project.inspect".to_string(),
                title: "Inspect".to_string(),
                description: "Inspect NOVA installation and versions".to_string(),
                category: CommandCategory::Project,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::InspectProject),
            },

            // Debug commands
            Command {
                id: "debug.start".to_string(),
                title: "Start Debugging".to_string(),
                description: "Start debugging session".to_string(),
                category: CommandCategory::Debug,
                shortcut: Some("F5".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::StartDebugging),
            },
            Command {
                id: "debug.stop".to_string(),
                title: "Stop Debugging".to_string(),
                description: "Stop debugging session".to_string(),
                category: CommandCategory::Debug,
                shortcut: Some("Shift+F5".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::StopDebugging),
            },
            Command {
                id: "debug.restart".to_string(),
                title: "Restart Debugging".to_string(),
                description: "Restart debugging session".to_string(),
                category: CommandCategory::Debug,
                shortcut: Some("Ctrl+Shift+F5".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::RestartDebugging),
            },
            Command {
                id: "debug.toggleBreakpoint".to_string(),
                title: "Toggle Breakpoint".to_string(),
                description: "Toggle breakpoint on current line".to_string(),
                category: CommandCategory::Debug,
                shortcut: Some("F9".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::ToggleBreakpoint),
            },
            Command {
                id: "debug.stepOver".to_string(),
                title: "Step Over".to_string(),
                description: "Step over next statement".to_string(),
                category: CommandCategory::Debug,
                shortcut: Some("F10".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::StepOver),
            },
            Command {
                id: "debug.stepInto".to_string(),
                title: "Step Into".to_string(),
                description: "Step into next statement".to_string(),
                category: CommandCategory::Debug,
                shortcut: Some("F11".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::StepInto),
            },
            Command {
                id: "debug.stepOut".to_string(),
                title: "Step Out".to_string(),
                description: "Step out of current function".to_string(),
                category: CommandCategory::Debug,
                shortcut: Some("Shift+F11".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::StepOut),
            },
            Command {
                id: "debug.continue".to_string(),
                title: "Continue".to_string(),
                description: "Continue execution".to_string(),
                category: CommandCategory::Debug,
                shortcut: Some("F5".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::Continue),
            },

            // Terminal commands
            Command {
                id: "terminal.new".to_string(),
                title: "New Terminal".to_string(),
                description: "Create a new terminal".to_string(),
                category: CommandCategory::Terminal,
                shortcut: Some("Ctrl+Shift+`".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::NewTerminal),
            },
            Command {
                id: "terminal.split".to_string(),
                title: "Split Terminal".to_string(),
                description: "Split the terminal".to_string(),
                category: CommandCategory::Terminal,
                shortcut: Some("Ctrl+\\".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::SplitTerminal),
            },
            Command {
                id: "terminal.kill".to_string(),
                title: "Kill Terminal".to_string(),
                description: "Kill the active terminal".to_string(),
                category: CommandCategory::Terminal,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::KillTerminal),
            },

            // Settings
            Command {
                id: "settings.open".to_string(),
                title: "Open Settings".to_string(),
                description: "Open user settings".to_string(),
                category: CommandCategory::Settings,
                shortcut: Some("Ctrl+,".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::Settings),
            },

            // Help
            Command {
                id: "help.welcome".to_string(),
                title: "Welcome".to_string(),
                description: "Show welcome screen".to_string(),
                category: CommandCategory::Help,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::ShowWelcome),
            },
            Command {
                id: "help.shortcuts".to_string(),
                title: "Keyboard Shortcuts".to_string(),
                description: "Show keyboard shortcuts reference".to_string(),
                category: CommandCategory::Help,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::ShowKeyboardShortcuts),
            },
            Command {
                id: "help.releaseNotes".to_string(),
                title: "Release Notes".to_string(),
                description: "Show release notes".to_string(),
                category: CommandCategory::Help,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::ShowReleaseNotes),
            },
            Command {
                id: "help.about".to_string(),
                title: "About NOVA Studio".to_string(),
                description: "Show about dialog".to_string(),
                category: CommandCategory::Help,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::About),
            },

            // NOVA-specific commands
            Command {
                id: "nova.createMod".to_string(),
                title: "NOVA: Create Mod".to_string(),
                description: "Create a new NOVA mod".to_string(),
                category: CommandCategory::Nova,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::CreateMod),
            },
            Command {
                id: "nova.validateMod".to_string(),
                title: "NOVA: Validate Mod".to_string(),
                description: "Validate a NOVA mod".to_string(),
                category: CommandCategory::Nova,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::ValidateMod),
            },
            Command {
                id: "nova.reloadMod".to_string(),
                title: "NOVA: Reload Mod".to_string(),
                description: "Reload a NOVA mod".to_string(),
                category: CommandCategory::Nova,
                shortcut: None,
                action: CommandAction::Builtin(BuiltinCommand::ReloadMod),
            },
            Command {
                id: "nova.openDesigner".to_string(),
                title: "NOVA: Open Visual Designer".to_string(),
                description: "Open a visual designer for NOVA content types".to_string(),
                category: CommandCategory::Nova,
                shortcut: Some("Ctrl+Shift+M".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::OpenDesigner),
            },
            Command {
                id: "nova.openWiki".to_string(),
                title: "NOVA: Open Wiki".to_string(),
                description: "Open NOVA documentation wiki".to_string(),
                category: CommandCategory::Nova,
                shortcut: Some("Ctrl+Shift+W".to_string()),
                action: CommandAction::Builtin(BuiltinCommand::OpenWiki),
            },
        ]
    }

    pub fn show(&mut self, ctx: &egui::Context, show: &mut bool, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, pending_action: &mut AppAction) {
        if !*show {
            return;
        }

        // Filter commands based on query
        self.filter_commands();

        // Modal window
        let screen_rect = ctx.screen_rect();
        let width = 600.0;
        let height = 400.0;
        let pos = Pos2::new(
            (screen_rect.width() - width) / 2.0,
            screen_rect.height() * 0.15,
        );

        let area_rect = Rect::from_min_size(pos, Vec2::new(width, height));

        egui::Area::new(Id::new("command_palette"))
            .fixed_pos(pos)
            .order(egui::Order::Foreground)
            .show(ctx, |ui| {
                let frame = egui::Frame::window(&ui.style())
                    .fill(ui.visuals().window_fill())
                    .stroke(ui.visuals().window_stroke())
                    .rounding(8.0);

                frame.show(ui, |ui| {
                    ui.set_min_size(Vec2::new(width, height));
                    ui.set_max_size(Vec2::new(width, height));

                    // Search input
                    let response = ui.add(
                        egui::TextEdit::singleline(&mut self.query)
                            .hint_text("Type a command...")
                            .desired_width(f32::INFINITY)
                            .font(egui::FontId::proportional(16.0))
                    );

                    // Auto-focus
                    if response.has_focus() {
                        // Keep focused
                    } else {
                        ui.ctx().memory_mut(|mem| mem.request_focus(response.id));
                    }
                    // Note: request_focus on response not available, using memory instead

                    // Handle keyboard
                    self.handle_keys(ui, show, state, rt, pending_action);

                    ui.add_space(8.0);
                    ui.separator();
                    ui.add_space(8.0);

                    // Results
                    egui::ScrollArea::vertical()
                        .auto_shrink([false, false])
                        .show(ui, |ui| {
                            if self.filtered_commands.is_empty() {
                                ui.centered_and_justified(|ui| {
                                    ui.add_space(20.0);
                                    ui.label(RichText::new("No commands found").color(ui.visuals().weak_text_color()));
                                });
                            } else {
                                for (idx, &cmd_idx) in self.filtered_commands.iter().enumerate() {
                                    let is_selected = idx == self.selected_index;
                                    let cmd = self.commands[cmd_idx].clone();

                                    let response = ui.selectable_label(is_selected, "");

                                    if is_selected {
                                        self.selected_index = idx;
                                    }

                                    if response.clicked() || (is_selected && ui.input(|i| i.key_pressed(Key::Enter))) {
                                        self.execute_command(&cmd, state, rt, pending_action);
                                        *show = false;
                                        self.query.clear();
                                        return;
                                    }

                                    // Draw command item
                                    ui.horizontal(|ui| {
                                        if is_selected {
                                            ui.painter().rect_filled(
                                                response.rect,
                                                4.0,
                                                ui.visuals().selection.bg_fill,
                                            );
                                        }

                                        ui.label(RichText::new(&cmd.title).size(14.0));
                                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                                            if let Some(shortcut) = &cmd.shortcut {
                                                ui.label(RichText::new(shortcut).size(11.0).color(ui.visuals().weak_text_color()));
                                            }
                                        });
                                    });

                                    if !cmd.description.is_empty() {
                                        ui.label(RichText::new(&cmd.description).size(11.0).color(ui.visuals().weak_text_color()));
                                    }

                                    ui.add_space(4.0);
                                }
                            }
                        });
                });
            });

        // Close on escape or click outside
        if ctx.input(|i| i.key_pressed(Key::Escape)) {
            *show = false;
            self.query.clear();
        }
    }

    fn filter_commands(&mut self) {
        self.filtered_commands.clear();

        if self.query.is_empty() {
            if self.show_recent && !self.recent_commands.is_empty() {
                // Show recent first
                for recent in &self.recent_commands {
                    if let Some(idx) = self.commands.iter().position(|c| c.id == *recent) {
                        self.filtered_commands.push(idx);
                    }
                }
            }
            // Then all commands
            for (idx, _) in self.commands.iter().enumerate() {
                if !self.filtered_commands.contains(&idx) {
                    self.filtered_commands.push(idx);
                }
            }
        } else {
            let query_lower = self.query.to_lowercase();
            for (idx, cmd) in self.commands.iter().enumerate() {
                let title_match = cmd.title.to_lowercase().contains(&query_lower);
                let desc_match = cmd.description.to_lowercase().contains(&query_lower);
                let shortcut_match = cmd.shortcut.as_ref().map(|s| s.to_lowercase().contains(&query_lower)).unwrap_or(false);

                if title_match || desc_match || shortcut_match {
                    self.filtered_commands.push(idx);
                }
            }
        }

        // Reset selection
        self.selected_index = 0;
    }

    fn handle_keys(&mut self, ui: &mut Ui, show: &mut bool, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, pending_action: &mut AppAction) {
        if ui.input(|i| i.key_pressed(Key::ArrowDown)) {
            self.selected_index = (self.selected_index + 1).min(self.filtered_commands.len().saturating_sub(1));
        }
        if ui.input(|i| i.key_pressed(Key::ArrowUp)) {
            self.selected_index = self.selected_index.saturating_sub(1);
        }
        if ui.input(|i| i.key_pressed(Key::Enter)) {
            if let Some(&cmd_idx) = self.filtered_commands.get(self.selected_index) {
                let cmd = self.commands[cmd_idx].clone();
                self.execute_command(&cmd, state, rt, pending_action);
                *show = false;
                self.query.clear();
            }
        }
        if ui.input(|i| i.key_pressed(Key::Escape)) {
            *show = false;
            self.query.clear();
        }
    }

    fn execute_command(&mut self, cmd: &Command, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, pending_action: &mut AppAction) {
        // Add to recent
        self.recent_commands.insert(0, cmd.id.clone());
        self.recent_commands.truncate(10);

        match &cmd.action {
            CommandAction::Builtin(builtin) => {
                self.execute_builtin(*builtin, state, rt, pending_action);
            }
        }
    }

    fn execute_builtin(&mut self, cmd: BuiltinCommand, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, pending_action: &mut AppAction) {
        match cmd {
            BuiltinCommand::NewProject => {
                *pending_action = AppAction::OpenWelcome;
            }
            BuiltinCommand::OpenProject => {
                *pending_action = AppAction::OpenProject;
            }
            BuiltinCommand::NewFile => {
                *pending_action = AppAction::NewFile;
            }
            BuiltinCommand::SaveFile => {
                // Save active file
            }
            BuiltinCommand::SaveAllFiles => {
                // Save all files
            }
            BuiltinCommand::CloseFile => {
                // Close active file
            }
            BuiltinCommand::CloseAllFiles => {
                // Close all files
            }
            BuiltinCommand::Settings => {
                // Open settings
            }
            BuiltinCommand::CommandPalette => {
                // Already open
            }
            BuiltinCommand::ToggleSidebar => {
                // Toggle sidebar
            }
            BuiltinCommand::TogglePanel => {
                // Toggle panel
            }
            BuiltinCommand::ToggleTheme => {
                // Toggle theme
            }
            BuiltinCommand::BuildProject => {
                let projects: Vec<_> = state.read().projects.values().cloned().collect();
                if let Some(project) = projects.first() {
                    let project_path = project.path.clone();
                    let rt_clone = Arc::clone(rt);
                    rt_clone.spawn(async move {
                        let _ = ProjectManager::compile_project("build".to_string(), project_path).await;
                    });
                }
            }
            BuiltinCommand::RunProject => {
                let projects: Vec<_> = state.read().projects.values().cloned().collect();
                if let Some(project) = projects.first() {
                    let project_path = project.path.clone();
                    let rt_clone = Arc::clone(rt);
                    rt_clone.spawn(async move {
                        // Settings would need to be passed from app
                        let settings = nova_studio_core::NovaSettings::default();
                        let _ = ProjectManager::run_project("run".to_string(), project_path, &settings).await;
                    });
                }
            }
            BuiltinCommand::ValidateProject => {
                let projects: Vec<_> = state.read().projects.values().cloned().collect();
                if let Some(project) = projects.first() {
                    let project_path = project.path.clone();
                    let rt_clone = Arc::clone(rt);
                    rt_clone.spawn(async move {
                        let _ = ProjectManager::validate_project("validate".to_string(), project_path, true).await;
                    });
                }
            }
            BuiltinCommand::DoctorProject => {
                let rt_clone = Arc::clone(rt);
                rt_clone.spawn(async move {
                    let _ = ProjectManager::doctor(false).await;
                });
            }
            BuiltinCommand::InspectProject => {
                let rt_clone = Arc::clone(rt);
                rt_clone.spawn(async move {
                    let _ = ProjectManager::inspect(None, None, None).await;
                });
            }
            BuiltinCommand::StartDebugging => {
                // Start debugging
            }
            BuiltinCommand::StopDebugging => {
                // Stop debugging
            }
            BuiltinCommand::RestartDebugging => {
                // Restart debugging
            }
            BuiltinCommand::ToggleBreakpoint => {
                // Toggle breakpoint
            }
            BuiltinCommand::StepOver => {
                // Step over
            }
            BuiltinCommand::StepInto => {
                // Step into
            }
            BuiltinCommand::StepOut => {
                // Step out
            }
            BuiltinCommand::Continue => {
                // Continue
            }
            BuiltinCommand::NewTerminal => {
                // New terminal
            }
            BuiltinCommand::SplitTerminal => {
                // Split terminal
            }
            BuiltinCommand::KillTerminal => {
                // Kill terminal
            }
            BuiltinCommand::ShowWelcome => {
                // Show welcome
            }
            BuiltinCommand::ShowKeyboardShortcuts => {
                // Show shortcuts
            }
            BuiltinCommand::ShowReleaseNotes => {
                // Show release notes
            }
            BuiltinCommand::About => {
                // Show about
            }
            BuiltinCommand::CreateMod => {
                // Create mod
            }
            BuiltinCommand::ValidateMod => {
                // Validate mod
            }
            BuiltinCommand::ReloadMod => {
                // Reload mod
            }
            BuiltinCommand::OpenDesigner => {
                // Open designer
            }
            BuiltinCommand::OpenWiki => {
                // Open wiki
            }
        }
    }
}