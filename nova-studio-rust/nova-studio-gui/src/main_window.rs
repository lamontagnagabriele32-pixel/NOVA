//! Main window for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{CentralPanel, SidePanel, TopBottomPanel, ViewportBuilder};
use nova_studio_core::{NovaProject, NovaSettings, NovaMod, CompilerOutput, TerminalSession, FileEntry, ProjectManager, StateManager, SettingsManager, AppState, NovaError, NovaResult};
use nova_studio_editor::{LspClientBuilder, LspServerConfig, LspManager};
use lsp_types::{Url, InitializeParams, ClientCapabilities, ClientInfo, TraceValue, WorkDoneProgressParams};
use crate::activity_bar::ActivityBar;
use crate::sidebar::Sidebar;
use crate::editor_area::EditorArea;
use crate::bottom_panel::BottomPanel;
use crate::status_bar::StatusBar;
use crate::command_palette::CommandPalette;
use crate::welcome_screen::WelcomeScreen;
use crate::dialogs::DialogManager;
use crate::themes::Theme;
use crate::shortcuts::ShortcutManager;

// App actions for cross-component communication
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AppAction {
    None,
    NewProject,
    OpenProject,
    NewFile,
    OpenSettings,
    OpenWelcome,
}

#[derive(PartialEq, Clone, Copy)]
pub enum PanelState {
    Explorer,
    Search,
    SourceControl,
    Debug,
    Extensions,
    Designers,
    Wiki,
}

#[derive(PartialEq, Clone, Copy)]
pub enum BottomPanelState {
    Terminal,
    Output,
    DebugConsole,
    Problems,
}

pub struct NovaStudioApp {
    pub state: Arc<parking_lot::RwLock<AppState>>,
    pub settings_manager: Arc<SettingsManager>,
    pub theme: Theme,
    pub shortcuts: ShortcutManager,

    // UI state
    pub active_panel: PanelState,
    pub active_bottom_panel: BottomPanelState,
    pub show_welcome: bool,
    pub show_command_palette: bool,
    pub sidebar_width: f32,
    pub bottom_panel_height: f32,

    // Components
    pub activity_bar: ActivityBar,
    pub sidebar: Sidebar,
    pub editor_area: EditorArea,
    pub bottom_panel: BottomPanel,
    pub status_bar: StatusBar,
    pub command_palette: CommandPalette,
    pub welcome_screen: WelcomeScreen,
    pub dialogs: DialogManager,

    // LSP
    pub lsp_manager: Arc<LspManager>,
    pub lsp_initialized: bool,

    // Async runtime
    pub rt: Arc<tokio::runtime::Runtime>,

    // Cross-component actions
    pub pending_action: AppAction,
}

impl NovaStudioApp {
    pub fn new(cc: &eframe::CreationContext<'_>) -> Self {
        // Setup custom fonts
        setup_fonts(&cc.egui_ctx);

        // Initialize theme
        let theme = Theme::default();
        theme.apply(&cc.egui_ctx);

        // Initialize runtime
        let rt = Arc::new(tokio::runtime::Runtime::new().expect("Failed to create tokio runtime"));

        // Initialize settings manager
        let settings_manager = Arc::new(rt.block_on(SettingsManager::new()).expect("Failed to create settings manager"));
        let _settings = rt.block_on(settings_manager.load_settings()).unwrap_or_default();

        // Initialize state manager
        let state_manager = StateManager::new(Arc::clone(&settings_manager), &rt);
        let state = state_manager.state();

        // Load projects
        rt.block_on(state_manager.load_projects()).ok();

        // Initialize LSP manager
        let lsp_manager = Arc::new(LspManager::new());

        // Initialize components
        let activity_bar = ActivityBar::new();
        let sidebar = Sidebar::new();
        let editor_area = EditorArea::new();
        let bottom_panel = BottomPanel::new();
        let status_bar = StatusBar::new();
        let command_palette = CommandPalette::new();
        let welcome_screen = WelcomeScreen::new();
        let dialogs = DialogManager::new();
        let shortcuts = ShortcutManager::new();

        Self {
            state,
            settings_manager,
            theme,
            shortcuts,
            active_panel: PanelState::Explorer,
            active_bottom_panel: BottomPanelState::Terminal,
            show_welcome: false,
            show_command_palette: false,
            sidebar_width: 280.0,
            bottom_panel_height: 200.0,
            activity_bar,
            sidebar,
            editor_area,
            bottom_panel,
            status_bar,
            command_palette,
            welcome_screen,
            dialogs,
            lsp_manager,
            lsp_initialized: false,
            rt,
            pending_action: AppAction::None,
        }
    }

    fn handle_shortcuts(&mut self, ctx: &egui::Context) {
        // Command palette: Ctrl+Shift+P
        if ctx.input(|i| i.modifiers.command && i.modifiers.shift && i.key_pressed(egui::Key::P)) {
            self.show_command_palette = true;
        }

        // Toggle sidebar: Ctrl+B
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::B)) {
            self.sidebar_width = if self.sidebar_width > 50.0 { 0.0 } else { 280.0 };
        }

        // Toggle bottom panel: Ctrl+J
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::J)) {
            self.bottom_panel_height = if self.bottom_panel_height > 50.0 { 0.0 } else { 200.0 };
        }

        // New Project: Ctrl+Shift+N
        if ctx.input(|i| i.modifiers.command && i.modifiers.shift && i.key_pressed(egui::Key::N)) {
            self.pending_action = AppAction::OpenWelcome;
        }

        // Open file: Ctrl+O
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::O)) {
            self.pending_action = AppAction::OpenProject;
        }

        // New file: Ctrl+N
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::N)) {
            self.pending_action = AppAction::NewFile;
        }

        // Save: Ctrl+S
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::S)) {
            // Handle save
        }

        // Settings: Ctrl+,
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::Comma)) {
            self.pending_action = AppAction::OpenSettings;
        }
    }

    fn process_pending_action(&mut self) {
        match self.pending_action {
            AppAction::None => {}
            AppAction::NewProject => {
                // Create new project via ProjectManager - show dialog instead
                self.dialogs.show_new_project = true;
                self.pending_action = AppAction::None;
            }
            AppAction::OpenProject => {
                // TODO: Open file dialog for project
                self.pending_action = AppAction::None;
            }
            AppAction::NewFile => {
                // TODO: Create new file in current project
                self.pending_action = AppAction::None;
            }
            AppAction::OpenSettings => {
                self.dialogs.show_settings = true;
                self.pending_action = AppAction::None;
            }
            AppAction::OpenWelcome => {
                self.show_welcome = true;
                self.pending_action = AppAction::None;
            }
        }
    }

    /// Initialize LSP client for the current project
    fn init_lsp_for_project(&mut self, project_path: &std::path::Path) {
        if self.lsp_initialized {
            return;
        }

        let lsp_manager = Arc::clone(&self.lsp_manager);
        let rt = Arc::clone(&self.rt);
        let project_path = project_path.to_path_buf();

        rt.spawn(async move {
            // Find the Nova language server JAR
            let server_jar = Self::find_language_server_jar(&project_path);

            let config = LspServerConfig {
                name: "nova-language-server".to_string(),
                command: "java".to_string(),
                args: vec!["-jar".to_string(), server_jar],
                env: std::collections::HashMap::new(),
                root_uri: Some(Url::from_file_path(&project_path).ok().unwrap()),
                capabilities: None,
                initialization_options: None,
            };

            let builder = LspClientBuilder::new(config);
            match builder.spawn().await {
                Ok(client) => {
                    lsp_manager.add_client("nova".to_string(), client).await;
                    tracing::info!("LSP client started for project: {:?}", project_path);
                }
                Err(e) => {
                    tracing::warn!("Failed to start LSP client: {}", e);
                }
            }
        });

        self.lsp_initialized = true;
    }

    fn find_language_server_jar(project_path: &std::path::Path) -> String {
        // Look for nova-language-server.jar in common locations
        let candidates = vec![
            project_path.join("nova-language-server.jar"),
            project_path.join("build").join("libs").join("nova-language-server.jar"),
            project_path.join("..").join("nova-language-server.jar"),
            std::path::PathBuf::from("nova-language-server.jar"),
        ];

        for candidate in candidates {
            if candidate.exists() {
                return candidate.to_string_lossy().to_string();
            }
        }

        // Default fallback
        "nova-language-server.jar".to_string()
    }

    /// Build the current project
    fn build_project(&mut self) {
        let project_info = {
            let state = self.state.read();
            state.projects.values().next().map(|p| (p.id.clone(), std::path::PathBuf::from(&p.path)))
        };

        if let Some((id, path)) = project_info {
            let handle = self.bottom_panel.handle();
            handle.add_output("Building project...".to_string(), crate::bottom_panel::OutputLevel::Info, "Build".to_string());
            self.active_bottom_panel = BottomPanelState::Output;

            let rt = Arc::clone(&self.rt);
            let handle_clone = handle.clone();
            let path_clone = path.clone();
            let id_clone = id.clone();

            rt.spawn(async move {
                use nova_studio_core::ProjectManager;

                match ProjectManager::compile_project(id_clone, path_clone.to_string_lossy().to_string()).await {
                    Ok(output) => {
                        if output.success {
                            handle_clone.add_output("Build successful!".to_string(), crate::bottom_panel::OutputLevel::Success, "Build".to_string());
                        } else {
                            handle_clone.add_output(format!("Build failed: {}", output.output), crate::bottom_panel::OutputLevel::Error, "Build".to_string());
                            // Add problems
                            for error in output.errors {
                                handle_clone.add_problem(crate::bottom_panel::Problem {
                                    file: std::path::PathBuf::from(&error.file),
                                    line: error.line,
                                    column: error.column,
                                    severity: crate::bottom_panel::ProblemSeverity::Error,
                                    message: error.message,
                                    code: None,
                                });
                            }
                            for warning in output.warnings {
                                handle_clone.add_problem(crate::bottom_panel::Problem {
                                    file: std::path::PathBuf::from(&warning.file),
                                    line: warning.line,
                                    column: warning.column,
                                    severity: crate::bottom_panel::ProblemSeverity::Warning,
                                    message: warning.message,
                                    code: None,
                                });
                            }
                        }
                        // Switch to problems panel if there are errors
                        if !output.success {
                            // The UI will pick up the problems
                        }
                    }
                    Err(e) => {
                        handle_clone.add_output(format!("Build error: {}", e), crate::bottom_panel::OutputLevel::Error, "Build".to_string());
                    }
                }
            });
        } else {
            self.bottom_panel.add_output("No project open".to_string(), crate::bottom_panel::OutputLevel::Warning, "Build".to_string());
        }
    }

    /// Run the current project
    fn run_project(&mut self) {
        let project_info = {
            let state = self.state.read();
            state.projects.values().next().map(|p| (p.id.clone(), std::path::PathBuf::from(&p.path)))
        };

        if let Some((id, path)) = project_info {
            let handle = self.bottom_panel.handle();
            handle.add_output("Running project...".to_string(), crate::bottom_panel::OutputLevel::Info, "Run".to_string());
            self.active_bottom_panel = BottomPanelState::Terminal;

            let rt = Arc::clone(&self.rt);
            let path_clone = path.clone();
            let id_clone = id.clone();

            rt.spawn(async move {
                use nova_studio_core::{ProjectManager, SettingsManager};
                use std::sync::Arc;

                let settings_manager = match SettingsManager::new().await {
                    Ok(mgr) => Arc::new(mgr),
                    Err(_) => return,
                };
                let settings = settings_manager.load_settings().await.unwrap_or_default();

                match ProjectManager::run_project(id_clone, path_clone.to_string_lossy().to_string(), &settings).await {
                    Ok(_output) => {
                        // Output is streamed to terminal
                    }
                    Err(_e) => {
                        // Error handling
                    }
                }
            });
        } else {
            self.bottom_panel.add_output("No project open".to_string(), crate::bottom_panel::OutputLevel::Warning, "Run".to_string());
        }
    }

    /// Validate the current project
    fn validate_project(&mut self) {
        let project_info = {
            let state = self.state.read();
            state.projects.values().next().map(|p| (p.id.clone(), std::path::PathBuf::from(&p.path)))
        };

        if let Some((id, path)) = project_info {
            let handle = self.bottom_panel.handle();
            handle.add_output("Validating project...".to_string(), crate::bottom_panel::OutputLevel::Info, "Validate".to_string());
            self.active_bottom_panel = BottomPanelState::Output;

            let rt = Arc::clone(&self.rt);
            let handle_clone = handle.clone();
            let path_clone = path.clone();
            let id_clone = id.clone();

            rt.spawn(async move {
                use nova_studio_core::ProjectManager;

                match ProjectManager::validate_project(id_clone, path_clone.to_string_lossy().to_string(), false).await {
                    Ok(result) => {
                        if result.valid {
                            handle_clone.add_output("Validation passed!".to_string(), crate::bottom_panel::OutputLevel::Success, "Validate".to_string());
                        } else {
                            handle_clone.add_output("Validation failed".to_string(), crate::bottom_panel::OutputLevel::Error, "Validate".to_string());
                            for error in result.problems {
                                handle_clone.add_problem(crate::bottom_panel::Problem {
                                    file: std::path::PathBuf::from("."),
                                    line: 0,
                                    column: 0,
                                    severity: crate::bottom_panel::ProblemSeverity::Error,
                                    message: format!("{}: {}", error.code, error.message),
                                    code: Some(error.code),
                                });
                            }
                        }
                        // Switch to problems panel if there are errors
                        if !result.valid {
                            // The UI will pick up the problems
                        }
                    }
                    Err(e) => {
                        handle_clone.add_output(format!("Validation error: {}", e), crate::bottom_panel::OutputLevel::Error, "Validate".to_string());
                    }
                }
            });
        } else {
            self.bottom_panel.add_output("No project open".to_string(), crate::bottom_panel::OutputLevel::Warning, "Validate".to_string());
        }
    }

    /// Run doctor on the current project
    fn doctor_project(&mut self) {
        let project_info = {
            let state = self.state.read();
            state.projects.values().next().map(|p| (p.id.clone(), std::path::PathBuf::from(&p.path)))
        };

        if let Some((id, path)) = project_info {
            let handle = self.bottom_panel.handle();
            handle.add_output("Running doctor...".to_string(), crate::bottom_panel::OutputLevel::Info, "Doctor".to_string());
            self.active_bottom_panel = BottomPanelState::Output;

            let rt = Arc::clone(&self.rt);
            let handle_clone = handle.clone();
            let path_clone = path.clone();
            let id_clone = id.clone();

            rt.spawn(async move {
                use nova_studio_core::ProjectManager;

                match ProjectManager::doctor(true).await {
                    Ok(result) => {
                        handle_clone.add_output("Doctor completed".to_string(), crate::bottom_panel::OutputLevel::Success, "Doctor".to_string());
                        for line in result.output.lines() {
                            handle_clone.add_output(line.to_string(), crate::bottom_panel::OutputLevel::Info, "Doctor".to_string());
                        }
                    }
                    Err(e) => {
                        handle_clone.add_output(format!("Doctor error: {}", e), crate::bottom_panel::OutputLevel::Error, "Doctor".to_string());
                    }
                }
            });
        } else {
            self.bottom_panel.add_output("No project open".to_string(), crate::bottom_panel::OutputLevel::Warning, "Doctor".to_string());
        }
    }

    /// Inspect the current project
    fn inspect_project(&mut self) {
        let project_info = {
            let state = self.state.read();
            state.projects.values().next().map(|p| (p.id.clone(), std::path::PathBuf::from(&p.path)))
        };

        if let Some((id, path)) = project_info {
            let handle = self.bottom_panel.handle();
            handle.add_output("Inspecting project...".to_string(), crate::bottom_panel::OutputLevel::Info, "Inspect".to_string());
            self.active_bottom_panel = BottomPanelState::Output;

            let rt = Arc::clone(&self.rt);
            let handle_clone = handle.clone();
            let path_clone = path.clone();
            let id_clone = id.clone();

            rt.spawn(async move {
                use nova_studio_core::ProjectManager;

                match ProjectManager::inspect(None, Some(path_clone.to_string_lossy().to_string()), None).await {
                    Ok(result) => {
                        handle_clone.add_output("Inspection completed".to_string(), crate::bottom_panel::OutputLevel::Success, "Inspect".to_string());
                        for line in result.output.lines() {
                            handle_clone.add_output(line.to_string(), crate::bottom_panel::OutputLevel::Info, "Inspect".to_string());
                        }
                        for line in result.errors.lines() {
                            handle_clone.add_output(line.to_string(), crate::bottom_panel::OutputLevel::Error, "Inspect".to_string());
                        }
                    }
                    Err(e) => {
                        handle_clone.add_output(format!("Inspect error: {}", e), crate::bottom_panel::OutputLevel::Error, "Inspect".to_string());
                    }
                }
            });
        } else {
            self.bottom_panel.add_output("No project open".to_string(), crate::bottom_panel::OutputLevel::Warning, "Inspect".to_string());
        }
    }
}

impl eframe::App for NovaStudioApp {
    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        // Handle shortcuts
        self.handle_shortcuts(ctx);

        // Handle theme changes
        if self.theme.changed {
            self.theme.apply(ctx);
        }

        // Initialize LSP for current project if not already done
        if !self.lsp_initialized {
            let project_path = {
                let state = self.state.read();
                // Get the first project from the projects map
                state.projects.values().next().map(|p| std::path::PathBuf::from(&p.path))
            };

            if let Some(path) = project_path {
                self.init_lsp_for_project(&path);
            }
        }

        // Process pending actions first
        self.process_pending_action();

        // Show welcome screen if explicitly requested
        if self.show_welcome {
            self.welcome_screen.show(ctx, &mut self.show_welcome, &self.state, &self.settings_manager, &self.rt, &mut self.pending_action);
            // Welcome screen can request actions via self.pending_action
            if self.pending_action != AppAction::None {
                return; // Process action on next frame
            }
            return;
        }

        // Top menu bar
        TopBottomPanel::top("menu_bar").show(ctx, |ui| {
            self.show_menu_bar(ui);
        });

        // Activity bar (left)
        SidePanel::left("activity_bar")
            .resizable(false)
            .exact_width(48.0)
            .show(ctx, |ui| {
                self.activity_bar.show(ui, &mut self.active_panel);
            });

        // Sidebar
        if self.sidebar_width > 0.0 {
            SidePanel::left("sidebar")
                .resizable(true)
                .default_width(self.sidebar_width)
                .width_range(200.0..=500.0)
                .show(ctx, |ui| {
                    self.sidebar.show(ui, &self.state, &mut self.active_panel, &self.rt, &self.settings_manager);
                });
        }

        // Bottom panel
        if self.bottom_panel_height > 0.0 {
            TopBottomPanel::bottom("bottom_panel")
                .resizable(true)
                .default_height(self.bottom_panel_height)
                .height_range(100.0..=500.0)
                .show(ctx, |ui| {
                    self.bottom_panel.show(ui, &self.state, &mut self.active_bottom_panel, &self.rt);
                });
        }

        // Status bar
        TopBottomPanel::bottom("status_bar")
            .resizable(false)
            .exact_height(24.0)
            .show(ctx, |ui| {
                self.status_bar.show(ui, &self.state);
            });

        // Central editor area
        CentralPanel::default().show(ctx, |ui| {
            self.editor_area.show(ui, &self.state, &self.rt, Some(&self.lsp_manager));
        });

        // Process pending LSP requests
        self.editor_area.process_lsp_requests(&self.rt, Some(&self.lsp_manager));

        // Command palette (modal)
        if self.show_command_palette {
            self.command_palette.show(ctx, &mut self.show_command_palette, &self.state, &self.rt, &mut self.pending_action);
        }

        // Dialogs
        self.dialogs.show(ctx, &self.state, &self.settings_manager, &self.rt);

        // Request repaint for animations
        ctx.request_repaint();
    }

    fn on_exit(&mut self, _gl: Option<&eframe::glow::Context>) {
        // Save settings on exit
        let settings = self.state.read().settings.clone();
        self.rt.block_on(self.settings_manager.save_settings(&settings)).ok();
        self.rt.block_on(StateManager::new(Arc::clone(&self.settings_manager), &self.rt).save_projects()).ok();
    }
}

impl NovaStudioApp {
    fn show_menu_bar(&mut self, ui: &mut egui::Ui) {
        egui::menu::bar(ui, |ui| {
            ui.label("Legacy prototype · unfinished controls");
            // File menu
            ui.menu_button("File", |ui| {
                if ui.button("New Project (Ctrl+Shift+N)").clicked() {
                    self.pending_action = AppAction::OpenWelcome;
                    ui.close_menu();
                }
                if ui.button("Open Project (Ctrl+O)").clicked() {
                    self.pending_action = AppAction::OpenProject;
                    ui.close_menu();
                }
                if ui.button("New File (Ctrl+N)").clicked() {
                    self.pending_action = AppAction::NewFile;
                    ui.close_menu();
                }
                ui.separator();
                if ui.button("Save (Ctrl+S)").clicked() {
                    // Save current file
                    ui.close_menu();
                }
                if ui.button("Save All (Ctrl+K S)").clicked() {
                    // Save all
                    ui.close_menu();
                }
                ui.separator();
                if ui.button("Settings (Ctrl+,)").clicked() {
                    self.pending_action = AppAction::OpenSettings;
                    ui.close_menu();
                }
                ui.separator();
                if ui.button("Exit").clicked() {
                    std::process::exit(0);
                }
            });

            // Edit menu
            ui.menu_button("Edit", |ui| {
                ui.add_enabled(false, egui::Button::new("Undo (Ctrl+Z)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Redo (Ctrl+Y)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.separator();
                ui.add_enabled(false, egui::Button::new("Cut (Ctrl+X)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Copy (Ctrl+C)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Paste (Ctrl+V)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.separator();
                ui.add_enabled(false, egui::Button::new("Find (Ctrl+F)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Replace (Ctrl+H)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Go to Line (Ctrl+G)")).on_disabled_hover_text("Unavailable in legacy Studio");
            });

            // View menu
            ui.menu_button("View", |ui| {
                if ui.selectable_label(self.sidebar_width > 0.0, "Sidebar (Ctrl+B)").clicked() {
                    self.sidebar_width = if self.sidebar_width > 50.0 { 0.0 } else { 280.0 };
                    ui.close_menu();
                }
                if ui.selectable_label(self.bottom_panel_height > 0.0, "Panel (Ctrl+J)").clicked() {
                    self.bottom_panel_height = if self.bottom_panel_height > 50.0 { 0.0 } else { 200.0 };
                    ui.close_menu();
                }
                ui.separator();
                if ui.button("Command Palette (Ctrl+Shift+P)").clicked() {
                    self.show_command_palette = true;
                    ui.close_menu();
                }
                ui.separator();
                if ui.selectable_label(self.theme.is_dark, "Dark Theme").clicked() {
                    self.theme.set_dark();
                    ui.close_menu();
                }
                if ui.selectable_label(!self.theme.is_dark, "Light Theme").clicked() {
                    self.theme.set_light();
                    ui.close_menu();
                }
            });

            // Project menu
            ui.menu_button("Project", |ui| {
                if ui.button("Build (Ctrl+Shift+B)").clicked() {
                    self.build_project();
                    ui.close_menu();
                }
                if ui.button("Run (F5)").clicked() {
                    self.run_project();
                    ui.close_menu();
                }
                if ui.button("Validate").clicked() {
                    self.validate_project();
                    ui.close_menu();
                }
                ui.separator();
                if ui.button("Doctor").clicked() {
                    self.doctor_project();
                    ui.close_menu();
                }
                if ui.button("Inspect").clicked() {
                    self.inspect_project();
                    ui.close_menu();
                }
            });

            // Debug menu
            ui.menu_button("Debug", |ui| {
                ui.add_enabled(false, egui::Button::new("Start Debugging (F5)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Stop Debugging (Shift+F5)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Restart (Ctrl+Shift+F5)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.separator();
                ui.add_enabled(false, egui::Button::new("Toggle Breakpoint (F9)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Step Over (F10)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Step Into (F11)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Step Out (Shift+F11)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Continue (F5)")).on_disabled_hover_text("Unavailable in legacy Studio");
            });

            // Terminal menu
            ui.menu_button("Terminal", |ui| {
                ui.add_enabled(false, egui::Button::new("New Terminal (Ctrl+Shift+`)")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new(r#"Split Terminal (Ctrl+\)"#)).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.separator();
                ui.add_enabled(false, egui::Button::new("Kill Terminal")).on_disabled_hover_text("Unavailable in legacy Studio");
            });

            // Help menu
            ui.menu_button("Help", |ui| {
                if ui.button("Documentation").clicked() {
                    self.active_panel = PanelState::Wiki;
                    ui.close_menu();
                }
                ui.add_enabled(false, egui::Button::new("Keyboard Shortcuts")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.add_enabled(false, egui::Button::new("Release Notes")).on_disabled_hover_text("Unavailable in legacy Studio");
                ui.separator();
                if ui.button("About NOVA Studio").clicked() {
                    self.dialogs.show_about = true;
                    ui.close_menu();
                }
            });
        });
    }
}

fn setup_fonts(ctx: &egui::Context) {
    let mut fonts = egui::FontDefinitions::default();

    // Use the optional locally installed font, with egui defaults on fresh checkouts.
    let path = std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("assets/fonts/JetBrainsMono-Regular.ttf");
    let Ok(data) = std::fs::read(path) else { return };
    fonts.font_data.insert(
        "jetbrains_mono".to_owned(),
        egui::FontData::from_owned(data)
    );

    fonts.families.entry(egui::FontFamily::Monospace).or_default()
        .insert(0, "jetbrains_mono".to_owned());

    fonts.families.entry(egui::FontFamily::Proportional).or_default()
        .insert(0, "jetbrains_mono".to_owned());

    ctx.set_fonts(fonts);
}