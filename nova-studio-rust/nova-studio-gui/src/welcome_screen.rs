//! Welcome screen component for NOVA Studio

use std::path::PathBuf;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Vec2, Color32, Stroke, Sense, Rect, Pos2, Align2, RichText, Id, TextStyle, Key, Response, Context};
use nova_studio_core::{AppState, NovaSettings, NovaProject, ProjectManager, SettingsManager};
use crate::themes::Theme;
use crate::main_window::AppAction;

#[derive(Clone, Copy, PartialEq)]
pub enum ProjectTemplate {
    Basic,
    Item,
    Block,
    Entity,
    Full,
}

pub struct WelcomeScreen {
    pub recent_projects: Vec<RecentProject>,
    pub show_recent: bool,

    // New project dialog state
    pub show_new_project_dialog: bool,
    pub new_project_name: String,
    pub new_project_path: PathBuf,
    pub new_project_template: ProjectTemplate,
    pub new_project_error: Option<String>,
    pub new_project_creating: bool,
}

#[derive(Clone)]
pub struct RecentProject {
    pub name: String,
    pub path: std::path::PathBuf,
    pub last_opened: std::time::SystemTime,
}

impl WelcomeScreen {
    pub fn new() -> Self {
        Self {
            recent_projects: Vec::new(),
            show_recent: true,
            show_new_project_dialog: false,
            new_project_name: String::new(),
            new_project_path: PathBuf::new(),
            new_project_template: ProjectTemplate::Basic,
            new_project_error: None,
            new_project_creating: false,
        }
    }

    pub fn show(&mut self, ctx: &egui::Context, show: &mut bool, state: &Arc<RwLock<AppState>>, settings_manager: &Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>, pending_action: &mut AppAction) {
        if !*show {
            return;
        }

        let screen_rect = ctx.screen_rect();

        egui::CentralPanel::default().show(ctx, |ui| {
            ui.vertical_centered(|ui| {
                ui.add_space(60.0);

                // Logo and title
                self.show_header(ui);

                ui.add_space(40.0);

                // Main actions
                self.show_main_actions(ui, state, settings_manager, rt, pending_action);

                ui.add_space(30.0);

                // Recent projects
                if self.show_recent && !self.recent_projects.is_empty() {
                    self.show_recent_projects(ui, state, settings_manager, rt, pending_action);
                }

                ui.add_space(40.0);

                // Links
                self.show_links(ui);

                ui.add_space(20.0);

                // Version info
                ui.label(RichText::new(format!("NOVA Studio v{}", env!("CARGO_PKG_VERSION")))
                    .size(12.0)
                    .color(ui.visuals().weak_text_color()));
            });
        });

        // Show new project dialog if open
        if self.show_new_project_dialog {
            self.show_new_project_dialog(ctx, state, settings_manager, rt, show);
        }
    }

    fn show_header(&self, ui: &mut Ui) {
        ui.vertical_centered(|ui| {
            // Logo placeholder
            ui.label(RichText::new("🚀").size(64.0));
            ui.add_space(16.0);

            ui.label(RichText::new("NOVA Studio").size(48.0).strong());
            ui.add_space(8.0);

            ui.label(RichText::new("Professional IDE for NOVA Mod Development")
                .size(18.0)
                .color(ui.visuals().weak_text_color()));
        });
    }

    fn show_main_actions(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>, settings_manager: &Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>, pending_action: &mut AppAction) {
        let actions = [
            ("📁", "New Project", "Create a new NOVA mod project", "Ctrl+Shift+N", AppAction::NewProject),
            ("📂", "Open Project", "Open an existing NOVA mod project", "Ctrl+O", AppAction::OpenProject),
            ("📄", "New File", "Create a new file", "Ctrl+N", AppAction::NewFile),
            ("🎨", "Open Designer", "Open visual designer for NOVA content", "Ctrl+Shift+M", AppAction::None),
            ("📚", "Documentation", "Browse NOVA API and language reference", "Ctrl+Shift+W", AppAction::None),
            ("⚙", "Settings", "Configure NOVA Studio", "Ctrl+,", AppAction::OpenSettings),
        ];

        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 20.0;

            for (icon, title, desc, shortcut, action) in actions {
                let frame = egui::Frame::none()
                    .fill(ui.visuals().faint_bg_color)
                    .rounding(12.0)
                    .inner_margin(24.0);

                let response = frame.show(ui, |ui| {
                    ui.set_min_width(180.0);
                    ui.vertical_centered(|ui| {
                        ui.label(RichText::new(icon).size(32.0));
                        ui.add_space(8.0);
                        ui.label(RichText::new(title).size(16.0).strong());
                        ui.add_space(4.0);
                        ui.label(RichText::new(desc).size(12.0).color(ui.visuals().weak_text_color()));
                        ui.add_space(4.0);
                        ui.label(RichText::new(shortcut).size(11.0).color(Color32::from_rgb(150, 150, 255)).monospace());
                    });
                }).response;

                if response.clicked() {
                    match action {
                        AppAction::NewProject => {
                            // Show new project dialog instead of setting pending_action
                            self.show_new_project_dialog = true;
                            self.new_project_name.clear();
                            self.new_project_path = std::env::current_dir().unwrap_or_default();
                            self.new_project_template = ProjectTemplate::Basic;
                            self.new_project_error = None;
                        }
                        AppAction::None => {}
                        _ => *pending_action = action,
                    }
                }

                ui.add_space(10.0);
            }
        });
    }

    fn show_recent_projects(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>, settings_manager: &Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>, pending_action: &mut AppAction) {
        ui.separator();
        ui.add_space(16.0);

        ui.horizontal(|ui| {
            ui.label(RichText::new("Recent Projects").size(18.0).strong());
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                if ui.button("Clear").clicked() {
                    self.recent_projects.clear();
                }
            });
        });

        ui.add_space(16.0);

        egui::ScrollArea::horizontal()
            .auto_shrink([false, false])
            .show(ui, |ui| {
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 16.0;

                    for project in &self.recent_projects.clone() {
                        let frame = egui::Frame::none()
                            .fill(ui.visuals().faint_bg_color)
                            .rounding(8.0)
                            .inner_margin(16.0);

                        frame.show(ui, |ui| {
                            ui.set_min_width(250.0);
                            ui.vertical(|ui| {
                                ui.horizontal(|ui| {
                                    ui.label(RichText::new("📁").size(20.0));
                                    ui.label(RichText::new(&project.name).size(16.0).strong());
                                });
                                ui.add_space(4.0);
                                ui.label(RichText::new(project.path.display().to_string())
                                    .size(11.0)
                                    .color(ui.visuals().weak_text_color()));
                                ui.add_space(4.0);
                                ui.label(RichText::new(format!("Last opened: {}", Self::format_time(project.last_opened)))
                                    .size(10.0)
                                    .color(ui.visuals().weak_text_color()));
                                ui.add_space(8.0);

                                ui.horizontal(|ui| {
                                    if ui.button("Open").clicked() {
                                        self.open_project(&project.path, state, settings_manager, rt);
                                        // show_welcome is managed by the app, not state
                                    }
                                    if ui.button("Remove").clicked() {
                                        self.recent_projects.retain(|p| p.path != project.path);
                                    }
                                });

                        // Add click handler for the project card
                        if ui.rect_contains_pointer(ui.max_rect()) && ui.input(|i| i.pointer.button_clicked(egui::PointerButton::Primary)) {
                            self.open_project(&project.path, state, settings_manager, rt);
                        }
                            });
                        });
                    }

                    // Add new project card
                    let frame = egui::Frame::none()
                        .fill(ui.visuals().faint_bg_color)
                        .rounding(8.0)
                        .inner_margin(16.0)
                        .stroke(Stroke::new(1.0, Color32::from_gray(80)));

                    let response = frame.show(ui, |ui| {
                        ui.set_min_width(250.0);
                        ui.vertical_centered(|ui| {
                            ui.add_space(20.0);
                            ui.label(RichText::new("+").size(48.0).color(ui.visuals().weak_text_color()));
                            ui.add_space(8.0);
                            ui.label(RichText::new("Create New Project").size(16.0).color(ui.visuals().weak_text_color()));
                            ui.add_space(20.0);
                        });
                    }).response;

                    if response.clicked() {
                        // Show new project dialog
                        self.show_new_project_dialog = true;
                        self.new_project_name.clear();
                        self.new_project_path = std::env::current_dir().unwrap_or_default();
                        self.new_project_template = ProjectTemplate::Basic;
                        self.new_project_error = None;
                    }
                });
            });
    }

    fn show_links(&self, ui: &mut Ui) {
        ui.separator();
        ui.add_space(16.0);

        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 32.0;

            let links = [
                ("📖", "Documentation", "https://nova-lang.dev/docs"),
                ("💬", "Community", "https://discord.gg/nova-lang"),
                ("🐛", "Issues", "https://github.com/nova-lang/nova/issues"),
                ("⭐", "GitHub", "https://github.com/nova-lang/nova"),
            ];

            for (icon, label, url) in links {
                if ui.button(RichText::new(format!("{} {}", icon, label)).size(13.0)).clicked() {
                    let _ = open::that(url);
                }
            }
        });
    }

    fn open_project(&self, path: &std::path::Path, state: &Arc<RwLock<AppState>>, settings_manager: &Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>) {
        let project_path = path.to_path_buf();
        let state_clone = Arc::clone(state);

        rt.spawn(async move {
            if let Ok(project) = ProjectManager::open_project(project_path.to_string_lossy().to_string()).await {
                let mut state_guard = state_clone.write();
                state_guard.projects.insert(project.id.clone(), project);
            }
        });
    }

    fn format_time(time: std::time::SystemTime) -> String {
        match time.elapsed() {
            Ok(duration) => {
                let secs = duration.as_secs();
                if secs < 60 {
                    "just now".to_string()
                } else if secs < 3600 {
                    format!("{}m ago", secs / 60)
                } else if secs < 86400 {
                    format!("{}h ago", secs / 3600)
                } else {
                    format!("{}d ago", secs / 86400)
                }
            }
            Err(_) => "unknown".to_string(),
        }
    }

    pub fn add_recent_project(&mut self, name: String, path: std::path::PathBuf) {
        self.recent_projects.retain(|p| p.path != path);
        self.recent_projects.insert(0, RecentProject {
            name,
            path,
            last_opened: std::time::SystemTime::now(),
        });
        self.recent_projects.truncate(10);
    }

    fn show_new_project_dialog(&mut self, ctx: &Context, state: &Arc<RwLock<AppState>>, settings_manager: &Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>, show_welcome: &mut bool) {
        let mut should_close = false;

        let response = egui::Window::new("New Project")
            .resizable(false)
            .default_size([500.0, 420.0])
            .show(ctx, |ui| {
                ui.vertical(|ui| {
                    ui.add_space(16.0);

                    ui.label("Project Name:");
                    ui.text_edit_singleline(&mut self.new_project_name);
                    ui.add_space(8.0);

                    ui.label("Location:");
                    ui.horizontal(|ui| {
                        let path_str = self.new_project_path.display().to_string();
                        let mut path_str_mut = path_str.clone();
                        if ui.text_edit_singleline(&mut path_str_mut).changed() {
                            self.new_project_path = PathBuf::from(path_str_mut);
                        }
                        if ui.button("Browse...").clicked() {
                            // In a real implementation, this would open a native folder dialog
                            // For now, we'll use a default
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

                    if self.new_project_creating {
                        ui.add_space(8.0);
                        ui.horizontal(|ui| {
                            ui.spinner();
                            ui.label("Creating project...");
                        });
                    }

                    ui.add_space(24.0);
                    ui.separator();
                    ui.add_space(8.0);

                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        let create_clicked = ui.add_enabled(!self.new_project_creating && !self.new_project_name.is_empty(), egui::Button::new("Create")).clicked();
                        if create_clicked {
                            self.create_project(state, settings_manager, rt, show_welcome);
                        }
                        if ui.button("Cancel").clicked() {
                            should_close = true;
                        }
                    });
                });
            });

        if response.is_none() || should_close {
            self.show_new_project_dialog = false;
            self.new_project_error = None;
        }
    }

    fn create_project(&mut self, state: &Arc<RwLock<AppState>>, _settings_manager: &Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>, show_welcome: &mut bool) {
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

        self.new_project_creating = true;
        self.new_project_error = None;

        let project_name = self.new_project_name.clone();
        let project_path_str = project_path.to_string_lossy().to_string();
        let template = match self.new_project_template {
            ProjectTemplate::Basic => "basic",
            ProjectTemplate::Item => "item",
            ProjectTemplate::Block => "block",
            ProjectTemplate::Entity => "entity",
            ProjectTemplate::Full => "full",
        }.to_string();
        let project_id = project_name.clone().replace(' ', "-").to_lowercase();

        let state_clone = Arc::clone(state);

        // Use block_on to wait for project creation and handle result properly
        let result = rt.block_on(ProjectManager::create_project(
            project_name.clone(),
            project_id,
            template,
            project_path_str.clone(),
        ));

        self.new_project_creating = false;

        match result {
            Ok(project) => {
                // Add project to state
                let mut state_guard = state_clone.write();
                state_guard.projects.insert(project.id.clone(), project.clone());

                // Add to recent projects
                self.add_recent_project(project.name.clone(), PathBuf::from(&project.path));

                // Close dialog and welcome screen
                self.show_new_project_dialog = false;
                self.new_project_error = None;
                *show_welcome = false;
            }
            Err(e) => {
                // Show error in dialog
                self.new_project_error = Some(format!("Failed to create project: {}", e));
            }
        }
    }
}