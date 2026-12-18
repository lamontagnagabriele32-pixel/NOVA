//! Dialog manager component for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Vec2, Color32, Stroke, Sense, Rect, Pos2, Align2, RichText, Id, TextStyle, Key, Context};
use nova_studio_core::{AppState, NovaSettings, NovaProject, ProjectManager, SettingsManager};
use crate::themes::Theme;

pub struct DialogManager {
    pub show_settings: bool,
    pub show_about: bool,
    pub show_new_project: bool,
    pub show_open_project: bool,
    pub show_keyboard_shortcuts: bool,
    pub show_extensions: bool,
    pub show_nova_install: bool,

    // Settings tabs
    pub settings_tab: SettingsTab,

    // New project form
    pub new_project_name: String,
    pub new_project_path: std::path::PathBuf,
    pub new_project_template: ProjectTemplate,
    pub new_project_error: Option<String>,
    pub new_project_creating: bool,

    // Open project
    pub open_project_path: String,

    // Nova install dialog
    pub nova_install_path: String,
    pub nova_install_status: String,
}

#[derive(Clone, Copy, PartialEq)]
pub enum SettingsTab {
    General,
    Editor,
    Terminal,
    Nova,
    Extensions,
    KeyboardShortcuts,
    Appearance,
}

#[derive(Clone, Copy, PartialEq)]
pub enum ProjectTemplate {
    Basic,
    Item,
    Block,
    Entity,
    Full,
}

impl DialogManager {
    pub fn new() -> Self {
        Self {
            show_settings: false,
            show_about: false,
            show_new_project: false,
            show_open_project: false,
            show_keyboard_shortcuts: false,
            show_extensions: false,
            show_nova_install: false,
            settings_tab: SettingsTab::General,
            new_project_name: String::new(),
            new_project_path: std::path::PathBuf::new(),
            new_project_template: ProjectTemplate::Basic,
            new_project_error: None,
            new_project_creating: false,
            open_project_path: String::new(),
            nova_install_path: String::new(),
            nova_install_status: String::new(),
        }
    }

    pub fn show(&mut self, ctx: &Context, state: &Arc<RwLock<AppState>>, settings_manager: &Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>) {
        if self.show_settings {
            self.show_settings_dialog(ctx);
        }
        if self.show_about {
            self.show_about_dialog(ctx);
        }
        if self.show_new_project {
            self.show_new_project_dialog(ctx, state, settings_manager, rt);
        }
        if self.show_open_project {
            self.show_open_project_dialog(ctx);
        }
        if self.show_keyboard_shortcuts {
            self.show_keyboard_shortcuts_dialog(ctx);
        }
        if self.show_extensions {
            self.show_extensions_dialog(ctx);
        }
        if self.show_nova_install {
            self.show_nova_install_dialog(ctx);
        }
    }

    fn show_settings_dialog(&mut self, ctx: &Context) {
        if !self.show_settings {
            return;
        }

        let response = egui::Window::new("Settings")
            .resizable(true)
            .default_size([700.0, 500.0])
            .show(ctx, |ui| {
                self.show_settings_content(ui);
            });

        // Window returns None if closed via X button
        if response.is_none() {
            self.show_settings = false;
        }
    }

    fn show_settings_content(&mut self, ui: &mut Ui) {
        ui.horizontal(|ui| {
            // Sidebar with tabs
            ui.vertical(|ui| {
                ui.set_min_width(180.0);

                let tabs = [
                    (SettingsTab::General, "General", "🏠"),
                    (SettingsTab::Editor, "Editor", "📝"),
                    (SettingsTab::Terminal, "Terminal", "💻"),
                    (SettingsTab::Nova, "NOVA", "🚀"),
                    (SettingsTab::Extensions, "Extensions", "📦"),
                    (SettingsTab::KeyboardShortcuts, "Keyboard Shortcuts", "⌨"),
                    (SettingsTab::Appearance, "Appearance", "🎨"),
                ];

                for (tab, label, icon) in tabs {
                    let is_selected = self.settings_tab == tab;
                    let response = ui.selectable_label(is_selected, format!("{} {}", icon, label));

                    if response.clicked() {
                        self.settings_tab = tab;
                    }
                }
            });

            ui.separator();

            // Content area
            ui.vertical(|ui| {
                ui.set_min_width(500.0);

                match self.settings_tab {
                    SettingsTab::General => self.show_general_settings(ui),
                    SettingsTab::Editor => self.show_editor_settings(ui),
                    SettingsTab::Terminal => self.show_terminal_settings(ui),
                    SettingsTab::Nova => self.show_nova_settings(ui),
                    SettingsTab::Extensions => self.show_extensions_settings(ui),
                    SettingsTab::KeyboardShortcuts => self.show_keyboard_shortcuts_settings(ui),
                    SettingsTab::Appearance => self.show_appearance_settings(ui),
                }
            });
        });
    }

    fn show_general_settings(&self, ui: &mut Ui) {
        ui.heading("General");
        ui.separator();
        ui.add_space(16.0);

        ui.checkbox(&mut false, "Auto-save files");
        ui.checkbox(&mut false, "Restore windows on startup");
        ui.checkbox(&mut false, "Check for updates on startup");
        ui.checkbox(&mut false, "Enable telemetry (anonymous)");

        ui.add_space(16.0);
        ui.label("Language:");
        egui::ComboBox::from_label("")
            .selected_text("English")
            .show_ui(ui, |ui| {
                ui.selectable_value(&mut "English", "English", "English");
                ui.selectable_value(&mut "Spanish", "Spanish", "Español");
                ui.selectable_value(&mut "French", "French", "Français");
            });
    }

    fn show_editor_settings(&self, ui: &mut Ui) {
        ui.heading("Editor");
        ui.separator();
        ui.add_space(16.0);

        ui.checkbox(&mut false, "Show line numbers");
        ui.checkbox(&mut false, "Show minimap");
        ui.checkbox(&mut false, "Word wrap");
        ui.checkbox(&mut false, "Highlight current line");
        ui.checkbox(&mut false, "Show whitespace");
        ui.checkbox(&mut false, "Show indent guides");
        ui.checkbox(&mut false, "Bracket matching");
        ui.checkbox(&mut false, "Auto-closing brackets");

        ui.add_space(16.0);
        ui.label("Tab size:");
        ui.add(egui::DragValue::new(&mut 4).range(1..=16).suffix(" spaces"));

        ui.add_space(8.0);
        ui.label("Font size:");
        ui.add(egui::DragValue::new(&mut 14).range(8..=32).suffix(" px"));

        ui.add_space(8.0);
        ui.label("Font family:");
        egui::ComboBox::from_label("")
            .selected_text("JetBrains Mono")
            .show_ui(ui, |ui| {
                ui.selectable_value(&mut "JetBrains Mono", "JetBrains Mono", "JetBrains Mono");
                ui.selectable_value(&mut "Fira Code", "Fira Code", "Fira Code");
                ui.selectable_value(&mut "Source Code Pro", "Source Code Pro", "Source Code Pro");
                ui.selectable_value(&mut "Cascadia Code", "Cascadia Code", "Cascadia Code");
            });
    }

    fn show_terminal_settings(&self, ui: &mut Ui) {
        ui.heading("Terminal");
        ui.separator();
        ui.add_space(16.0);

        ui.checkbox(&mut false, "Run in integrated terminal");
        ui.checkbox(&mut false, "Shell integration");
        ui.checkbox(&mut false, "Copy on select");
        ui.checkbox(&mut false, "Right-click to paste");

        ui.add_space(16.0);
        ui.label("Default shell:");
        egui::ComboBox::from_label("")
            .selected_text("cmd.exe (Windows)")
            .show_ui(ui, |ui| {
                ui.selectable_value(&mut "cmd", "cmd.exe", "cmd.exe (Windows)");
                ui.selectable_value(&mut "powershell", "PowerShell", "PowerShell");
                ui.selectable_value(&mut "gitbash", "Git Bash", "Git Bash");
                ui.selectable_value(&mut "wsl", "WSL", "WSL (Ubuntu)");
            });

        ui.add_space(8.0);
        ui.label("Scrollback lines:");
        ui.add(egui::DragValue::new(&mut 10000).range(1000..=100000).speed(1000));
    }

    fn show_nova_settings(&self, ui: &mut Ui) {
        ui.heading("NOVA");
        ui.separator();
        ui.add_space(16.0);

        ui.label("NOVA Installation Path:");
        ui.horizontal(|ui| {
            ui.text_edit_singleline(&mut String::new());
            if ui.button("Browse...").clicked() {
                // Open file dialog
            }
        });

        ui.add_space(8.0);
        ui.label("Java Path:");
        ui.horizontal(|ui| {
            ui.text_edit_singleline(&mut String::new());
            if ui.button("Browse...").clicked() {
                // Open file dialog
            }
        });

        ui.add_space(8.0);
        ui.label("Gradle Path:");
        ui.horizontal(|ui| {
            ui.text_edit_singleline(&mut String::new());
            if ui.button("Browse...").clicked() {
                // Open file dialog
            }
        });

        ui.add_space(16.0);
        ui.separator();
        ui.add_space(8.0);

        if ui.button("Auto-detect NOVA Installation").clicked() {
            // Auto-detect
        }

        if ui.button("Install NOVA...").clicked() {
            // Show install dialog
        }

        ui.add_space(16.0);
        ui.separator();
        ui.add_space(8.0);

        ui.checkbox(&mut false, "Enable LSP (Language Server Protocol)");
        ui.checkbox(&mut false, "Enable Debug Adapter");
        ui.checkbox(&mut false, "Auto-validate on save");
        ui.checkbox(&mut false, "Show NOVA output in Problems panel");
    }

    fn show_extensions_settings(&self, ui: &mut Ui) {
        ui.heading("Extensions");
        ui.separator();
        ui.add_space(16.0);

        ui.label("No extensions installed yet.");
        ui.add_space(8.0);

        if ui.button("Browse Extensions...").clicked() {
            // Open extension marketplace
        }

        if ui.button("Install from VSIX...").clicked() {
            // Install from file
        }
    }

    fn show_keyboard_shortcuts_settings(&self, ui: &mut Ui) {
        ui.heading("Keyboard Shortcuts");
        ui.separator();
        ui.add_space(16.0);

        ui.label("Search shortcuts:");
        ui.text_edit_singleline(&mut String::new());
        ui.add_space(16.0);

        let shortcuts = [
            ("File", "New Project", "Ctrl+Shift+N"),
            ("File", "Open Project", "Ctrl+O"),
            ("File", "New File", "Ctrl+N"),
            ("File", "Save", "Ctrl+S"),
            ("File", "Save All", "Ctrl+K S"),
            ("Edit", "Undo", "Ctrl+Z"),
            ("Edit", "Redo", "Ctrl+Y"),
            ("Edit", "Find", "Ctrl+F"),
            ("Edit", "Replace", "Ctrl+H"),
            ("Edit", "Go to Line", "Ctrl+G"),
            ("Edit", "Toggle Comment", "Ctrl+/"),
            ("View", "Toggle Sidebar", "Ctrl+B"),
            ("View", "Toggle Panel", "Ctrl+J"),
            ("View", "Command Palette", "Ctrl+Shift+P"),
            ("Project", "Build", "Ctrl+Shift+B"),
            ("Project", "Run", "F5"),
            ("Debug", "Start Debugging", "F5"),
            ("Debug", "Stop Debugging", "Shift+F5"),
            ("Debug", "Toggle Breakpoint", "F9"),
            ("Debug", "Step Over", "F10"),
            ("Debug", "Step Into", "F11"),
            ("Debug", "Step Out", "Shift+F11"),
            ("Terminal", "New Terminal", "Ctrl+Shift+`"),
            ("Terminal", "Split Terminal", "Ctrl+\\"),
        ];

        egui::ScrollArea::vertical().show(ui, |ui| {
            let mut current_category = "";
            for (category, command, shortcut) in shortcuts {
                if category != current_category {
                    if !current_category.is_empty() {
                        ui.add_space(8.0);
                    }
                    ui.label(RichText::new(category).strong().size(14.0));
                    ui.separator();
                    current_category = category;
                }

                ui.horizontal(|ui| {
                    ui.label(command);
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        ui.label(RichText::new(shortcut).monospace().color(ui.visuals().weak_text_color()));
                    });
                });
            }
        });
    }

    fn show_appearance_settings(&self, ui: &mut Ui) {
        ui.heading("Appearance");
        ui.separator();
        ui.add_space(16.0);

        ui.label("Theme:");
        ui.horizontal(|ui| {
            if ui.selectable_label(false, "Dark").clicked() {
                // Set dark theme
            }
            if ui.selectable_label(false, "Light").clicked() {
                // Set light theme
            }
            if ui.selectable_label(false, "System").clicked() {
                // Set system theme
            }
        });

        ui.add_space(16.0);
        ui.separator();
        ui.add_space(8.0);

        ui.label("Color Theme:");
        egui::ComboBox::from_label("")
            .selected_text("Default Dark+")
            .show_ui(ui, |ui| {
                ui.selectable_value(&mut "dark+", "dark+", "Default Dark+");
                ui.selectable_value(&mut "light+", "light+", "Default Light+");
                ui.selectable_value(&mut "github", "github", "GitHub Dark");
                ui.selectable_value(&mut "monokai", "monokai", "Monokai");
                ui.selectable_value(&mut "solarized", "solarized", "Solarized Dark");
            });

        ui.add_space(16.0);
        ui.separator();
        ui.add_space(8.0);

        ui.checkbox(&mut false, "Use custom title bar");
        ui.checkbox(&mut false, "Enable animations");
        ui.checkbox(&mut false, "Show activity bar");
        ui.checkbox(&mut false, "Show status bar");
    }

    fn show_about_dialog(&mut self, ctx: &Context) {
        if !self.show_about {
            return;
        }

        let response = egui::Window::new("About NOVA Studio")
            .resizable(false)
            .default_size([400.0, 350.0])
            .show(ctx, |ui| {
                ui.vertical_centered(|ui| {
                    ui.add_space(20.0);
                    ui.label(RichText::new("🚀").size(64.0));
                    ui.add_space(16.0);
                    ui.label(RichText::new("NOVA Studio").size(28.0).strong());
                    ui.add_space(8.0);
                    ui.label(RichText::new(format!("Version {}", env!("CARGO_PKG_VERSION"))).size(16.0));
                    ui.add_space(8.0);
                    ui.label(RichText::new("Professional IDE for NOVA Mod Development").color(ui.visuals().weak_text_color()));

                    ui.add_space(24.0);
                    ui.separator();
                    ui.add_space(16.0);

                    ui.label(RichText::new("Built with Rust + egui").size(12.0));
                    ui.label(RichText::new("Powered by NOVA Compiler & Runtime").size(12.0));

                    ui.add_space(16.0);
                    ui.separator();
                    ui.add_space(16.0);

                    ui.horizontal(|ui| {
                        if ui.button("GitHub").clicked() {
                            let _ = open::that("https://github.com/nova-lang/nova-studio");
                        }
                        if ui.button("Documentation").clicked() {
                            let _ = open::that("https://nova-lang.dev/docs");
                        }
                        if ui.button("License").clicked() {
                            let _ = open::that("https://github.com/nova-lang/nova-studio/blob/main/LICENSE");
                        }
                    });
                });
            });

        if response.is_none() {
            self.show_about = false;
        }
    }

    fn show_new_project_dialog(&mut self, ctx: &Context, state: &Arc<RwLock<AppState>>, settings_manager: &Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>) {
        if !self.show_new_project {
            return;
        }

        let mut should_close = false;

        let response = egui::Window::new("New Project")
            .resizable(false)
            .default_size([500.0, 400.0])
            .show(ctx, |ui| {
                ui.vertical(|ui| {
                    ui.add_space(16.0);

                    ui.label("Project Name:");
                    ui.text_edit_singleline(&mut self.new_project_name);
                    ui.add_space(8.0);

                    ui.label("Location:");
                    ui.horizontal(|ui| {
                        ui.text_edit_singleline(&mut self.new_project_path.display().to_string());
                        if ui.button("Browse...").clicked() {
                            // Open folder dialog
                        }
                    });
                    ui.add_space(16.0);

                    ui.label("Template:");
                    ui.add_space(8.0);

                    let templates = [
                        (ProjectTemplate::Basic, "Basic", "Minimal NOVA mod structure"),
                        (ProjectTemplate::Item, "Item", "Custom item mod template"),
                        (ProjectTemplate::Block, "Block", "Custom block mod template"),
                        (ProjectTemplate::Entity, "Entity", "Custom entity mod template"),
                        (ProjectTemplate::Full, "Full", "Complete mod with all content types"),
                    ];

                    for (template, name, desc) in templates {
                        let is_selected = self.new_project_template == template;
                        let response = ui.selectable_label(is_selected, "");

                        if response.clicked() {
                            self.new_project_template = template;
                        }

                        ui.horizontal(|ui| {
                            ui.add_space(24.0);
                            ui.vertical(|ui| {
                                ui.label(RichText::new(name).strong());
                                ui.label(RichText::new(desc).size(11.0).color(ui.visuals().weak_text_color()));
                            });
                        });
                    }

                    if let Some(error) = &self.new_project_error {
                        ui.add_space(8.0);
                        ui.label(RichText::new(error).color(Color32::from_rgb(255, 100, 100)));
                    }

                    ui.add_space(24.0);
                    ui.separator();
                    ui.add_space(8.0);

                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        if ui.button("Create").clicked() {
                            self.create_project(state, settings_manager, rt);
                            should_close = true;
                        }
                        if ui.button("Cancel").clicked() {
                            should_close = true;
                        }
                    });
                });
            });

        if response.is_none() || should_close {
            self.show_new_project = false;
        }
    }

    fn create_project(&mut self, state: &Arc<RwLock<AppState>>, settings_manager: &Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>) {
        if self.new_project_name.is_empty() {
            self.new_project_error = Some("Project name cannot be empty".to_string());
            return;
        }

        if !self.new_project_path.exists() {
            self.new_project_error = Some("Invalid project path".to_string());
            return;
        }

        let project_path = self.new_project_path.join(&self.new_project_name);
        if project_path.exists() {
            self.new_project_error = Some("Project already exists".to_string());
            return;
        }

        let template = match self.new_project_template {
            ProjectTemplate::Basic => "basic",
            ProjectTemplate::Item => "item",
            ProjectTemplate::Block => "block",
            ProjectTemplate::Entity => "entity",
            ProjectTemplate::Full => "full",
        }.to_string();

        let name = self.new_project_name.clone();
        let name_for_id = name.clone();
        let location = self.new_project_path.to_string_lossy().to_string();
        let state_clone = Arc::clone(state);
        let settings_manager_clone = Arc::clone(settings_manager);

        self.new_project_creating = true;

        rt.spawn(async move {
            match ProjectManager::create_project(name, name_for_id, template, location).await {
                Ok(project) => {
                    // Add project to state
                    {
                        let mut state_guard = state_clone.write();
                        state_guard.projects.insert(project.id.clone(), project.clone());
                    } // state_guard dropped here

                    // Save to settings
                    let projects = {
                        let state_read = state_clone.read();
                        state_read.projects.values().cloned().collect::<Vec<NovaProject>>()
                    }; // state_read dropped here
                    let _ = settings_manager_clone.save_projects(&projects).await;
                }
                Err(e) => {
                    tracing::error!("Failed to create project: {}", e);
                    // Error will be shown on next frame
                }
            }
        });

        self.new_project_error = None;
        self.show_new_project = false;

        // Reset form
        self.new_project_name.clear();
        self.new_project_path = std::path::PathBuf::new();
        self.new_project_template = ProjectTemplate::Basic;
        self.new_project_creating = false;
    }

    fn show_open_project_dialog(&mut self, ctx: &Context) {
        if !self.show_open_project {
            return;
        }

        let mut should_close = false;

        let response = egui::Window::new("Open Project")
            .resizable(false)
            .default_size([500.0, 200.0])
            .show(ctx, |ui| {
                ui.vertical(|ui| {
                    ui.add_space(16.0);

                    ui.label("Project Path:");
                    ui.text_edit_singleline(&mut self.open_project_path);
                    ui.add_space(8.0);

                    ui.horizontal(|ui| {
                        if ui.button("Browse...").clicked() {
                            // Open folder dialog
                        }
                    });

                    ui.add_space(24.0);
                    ui.separator();
                    ui.add_space(8.0);

                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        if ui.button("Open").clicked() {
                            // Open project
                            should_close = true;
                        }
                        if ui.button("Cancel").clicked() {
                            should_close = true;
                        }
                    });
                });
            });

        if response.is_none() || should_close {
            self.show_open_project = false;
        }
    }

    fn show_keyboard_shortcuts_dialog(&mut self, ctx: &Context) {
        if !self.show_keyboard_shortcuts {
            return;
        }

        let response = egui::Window::new("Keyboard Shortcuts")
            .resizable(true)
            .default_size([600.0, 500.0])
            .show(ctx, |ui| {
                self.show_keyboard_shortcuts_settings(ui);
            });

        if response.is_none() {
            self.show_keyboard_shortcuts = false;
        }
    }

    fn show_extensions_dialog(&mut self, ctx: &Context) {
        if !self.show_extensions {
            return;
        }

        let response = egui::Window::new("Extensions")
            .resizable(true)
            .default_size([700.0, 500.0])
            .show(ctx, |ui| {
                ui.vertical(|ui| {
                    ui.add_space(16.0);

                    ui.horizontal(|ui| {
                        ui.label("Search extensions:");
                        ui.text_edit_singleline(&mut String::new());
                        if ui.button("Install from VSIX...").clicked() {
                            // Install from file
                        }
                    });

                    ui.add_space(16.0);
                    ui.separator();
                    ui.add_space(8.0);

                    ui.label("No extensions installed.");
                    ui.add_space(8.0);
                    ui.label("Browse the marketplace to find extensions for NOVA Studio.");

                    if ui.button("Open Marketplace").clicked() {
                        let _ = open::that("https://marketplace.visualstudio.com/search?term=nova%20studio");
                    }
                });
            });

        if response.is_none() {
            self.show_extensions = false;
        }
    }

    fn show_nova_install_dialog(&mut self, ctx: &Context) {
        if !self.show_nova_install {
            return;
        }

        let mut should_close = false;

        let response = egui::Window::new("Install NOVA")
            .resizable(false)
            .default_size([500.0, 400.0])
            .show(ctx, |ui| {
                ui.vertical(|ui| {
                    ui.add_space(16.0);

                    ui.label("NOVA Installation");
                    ui.separator();
                    ui.add_space(16.0);

                    ui.label("NOVA is not installed or not found in PATH.");
                    ui.add_space(8.0);
                    ui.label("You can:");
                    ui.add_space(8.0);

                    if ui.button("📥 Download & Install Latest NOVA").clicked() {
                        self.nova_install_status = "Downloading...".to_string();
                        // Download and install
                    }

                    ui.add_space(8.0);

                    if ui.button("📂 Select Existing Installation").clicked() {
                        // Open folder dialog
                    }

                    ui.add_space(8.0);

                    if ui.button("🔧 Build from Source").clicked() {
                        let _ = open::that("https://github.com/nova-lang/nova");
                    }

                    ui.add_space(16.0);
                    ui.separator();
                    ui.add_space(8.0);

                    ui.label(&self.nova_install_status);

                    ui.add_space(16.0);
                    ui.separator();
                    ui.add_space(8.0);

                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        if ui.button("Close").clicked() {
                            should_close = true;
                        }
                    });
                });
            });

        if response.is_none() || should_close {
            self.show_nova_install = false;
        }
    }
}