//! Sidebar component for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Vec2, Color32, Stroke, Sense, Rect, Pos2, Align2, RichText, Id};
use nova_studio_core::{NovaProject, NovaMod, FileEntry, ProjectManager, AppState, NovaSettings, SettingsManager};
use crate::main_window::PanelState;
use crate::themes::Theme;

pub struct Sidebar {
    pub tree_state: TreeState,
    pub search_query: String,
    pub show_hidden_files: bool,
}

#[derive(Default)]
pub struct TreeState {
    pub expanded_folders: std::collections::HashSet<std::path::PathBuf>,
    pub selected_file: Option<std::path::PathBuf>,
    pub renaming: Option<std::path::PathBuf>,
    pub rename_buffer: String,
}

impl Sidebar {
    pub fn new() -> Self {
        Self {
            tree_state: TreeState::default(),
            search_query: String::new(),
            show_hidden_files: false,
        }
    }

    pub fn show(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>, active_panel: &mut PanelState, rt: &Arc<tokio::runtime::Runtime>, settings_manager: &Arc<SettingsManager>) {
        let settings_manager_clone = Arc::clone(settings_manager);
        let rt_clone = Arc::clone(rt);

        egui::ScrollArea::vertical()
            .auto_shrink([false, false])
            .show(ui, |ui| {
                ui.heading("EXPLORER");
                ui.separator();

                // Search box
                self.show_search(ui);
                ui.add_space(8.0);

                // Project list
                let projects = state.read().projects.clone();

                if projects.is_empty() {
                    ui.centered_and_justified(|ui| {
                        ui.label(RichText::new("No project open").color(ui.visuals().weak_text_color()));
                        ui.add_space(8.0);
                        if ui.button("Open Folder").clicked() {
                            *active_panel = PanelState::Explorer;
                        }
                    });
                } else {
                    for (_, project) in projects {
                        self.show_project_tree(ui, &project, 0, state, &rt_clone, &settings_manager_clone);
                    }
                }

                ui.add_space(16.0);

                // NOVA Mods section
                ui.heading("NOVA MODS");
                ui.separator();
                self.show_nova_mods(ui, state, &rt_clone, &settings_manager_clone);
            });
    }

    fn show_search(&mut self, ui: &mut Ui) {
        let response = ui.add(
            egui::TextEdit::singleline(&mut self.search_query)
                .hint_text("Search files...")
                .desired_width(f32::INFINITY)
        );

        if response.changed() {
            // Filter tree based on search query
        }

        ui.horizontal(|ui| {
            if ui.button("🔍").clicked() {
                self.search_query.clear();
            }
            if ui.checkbox(&mut self.show_hidden_files, "Hidden").changed() {
                // Toggle hidden files
            }
        });
    }

    fn show_project_tree(&mut self, ui: &mut Ui, project: &NovaProject, depth: usize, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, settings_manager: &Arc<SettingsManager>) {
        let project_path_buf = std::path::PathBuf::from(&project.path);
        let is_expanded = self.tree_state.expanded_folders.contains(&project_path_buf);
        let is_selected = self.tree_state.selected_file.as_ref() == Some(&project_path_buf);

        ui.horizontal(|ui| {
            ui.add_space((depth as f32) * 16.0);

            // Expand/collapse button
            let arrow = if is_expanded { "▼" } else { "▶" };
            if ui.small_button(arrow).clicked() {
                if is_expanded {
                    self.tree_state.expanded_folders.remove(&project_path_buf);
                } else {
                    self.tree_state.expanded_folders.insert(project_path_buf.clone());
                }
            }

            // Project icon and name
            let response = ui.selectable_label(is_selected, format!("📁 {}", project.name));

            if response.clicked() {
                self.tree_state.selected_file = Some(project_path_buf.clone());
            }

            // Context menu
            response.context_menu(|ui| {
                self.project_context_menu(ui, project, state, rt, settings_manager);
            });
        });

        if is_expanded {
            // Show src folder
            let src_path = project_path_buf.join("src");
            if src_path.exists() {
                self.show_folder_tree(ui, &src_path, depth + 1, state, rt, settings_manager);
            }

            // Show build.gradle.kts
            let build_path = project_path_buf.join("build.gradle.kts");
            if build_path.exists() {
                self.show_file_tree(ui, &build_path, depth + 1, state);
            }
        }
    }

    fn show_folder_tree(&mut self, ui: &mut Ui, path: &std::path::Path, depth: usize, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, settings_manager: &Arc<SettingsManager>) {
        let path_buf = path.to_path_buf();
        let is_expanded = self.tree_state.expanded_folders.contains(&path_buf);
        let is_selected = self.tree_state.selected_file.as_ref() == Some(&path_buf);

        let name = path.file_name().and_then(|n| n.to_str()).unwrap_or("");

        // Skip hidden folders unless show_hidden_files is true
        if name.starts_with('.') && !self.show_hidden_files {
            return;
        }

        // Skip build folders
        if name == "build" || name == "target" || name == ".gradle" {
            return;
        }

        ui.horizontal(|ui| {
            ui.add_space((depth as f32) * 16.0);

            let arrow = if is_expanded { "▼" } else { "▶" };
            if ui.small_button(arrow).clicked() {
                if is_expanded {
                    self.tree_state.expanded_folders.remove(&path_buf);
                } else {
                    self.tree_state.expanded_folders.insert(path_buf.clone());
                }
            }

            let response = ui.selectable_label(is_selected, format!("📁 {}", name));

            if response.clicked() {
                self.tree_state.selected_file = Some(path_buf.clone());
            }

            response.context_menu(|ui| {
                self.folder_context_menu(ui, path, state, rt, settings_manager);
            });
        });

        if is_expanded {
            if let Ok(entries) = std::fs::read_dir(path) {
                let mut entries: Vec<_> = entries.filter_map(|e| e.ok()).collect();
                entries.sort_by_key(|e| e.file_name());

                // Folders first
                for entry in &entries {
                    if entry.file_type().map(|ft| ft.is_dir()).unwrap_or(false) {
                        self.show_folder_tree(ui, &entry.path(), depth + 1, state, rt, settings_manager);
                    }
                }

                // Then files
                for entry in &entries {
                    if entry.file_type().map(|ft| ft.is_file()).unwrap_or(false) {
                        self.show_file_tree(ui, &entry.path(), depth + 1, state);
                    }
                }
            }
        }
    }

    fn show_file_tree(&mut self, ui: &mut Ui, path: &std::path::Path, depth: usize, state: &Arc<RwLock<AppState>>) {
        let path_buf = path.to_path_buf();
        let is_selected = self.tree_state.selected_file.as_ref() == Some(&path_buf);
        let name = path.file_name().and_then(|n| n.to_str()).unwrap_or("");

        // Skip hidden files unless show_hidden_files is true
        if name.starts_with('.') && !self.show_hidden_files {
            return;
        }

        // Determine icon based on extension
        let icon = Self::file_icon(path);

        // Filter by search query
        if !self.search_query.is_empty() && !name.to_lowercase().contains(&self.search_query.to_lowercase()) {
            return;
        }

        ui.horizontal(|ui| {
            ui.add_space((depth as f32) * 16.0);
            ui.add_space(16.0); // Align with folder arrow

            let response = ui.selectable_label(is_selected, format!("{} {}", icon, name));

            if response.clicked() {
                self.tree_state.selected_file = Some(path_buf.clone());
                // Open file in editor
                self.open_file_in_editor(path, state);
            }

            // Double-click to open
            if response.double_clicked() {
                self.open_file_in_editor(path, state);
            }

            response.context_menu(|ui| {
                self.file_context_menu(ui, path, state);
            });

            // Rename handling
            if self.tree_state.renaming.as_ref() == Some(&path_buf) {
                let response = ui.add(
                    egui::TextEdit::singleline(&mut self.tree_state.rename_buffer)
                        .desired_width(150.0)
                );
                if response.lost_focus() || response.clicked_elsewhere() {
                    self.finish_rename(path, state);
                }
                if response.has_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter)) {
                    self.finish_rename(path, state);
                }
                if ui.input(|i| i.key_pressed(egui::Key::Escape)) {
                    self.cancel_rename();
                }
            }
        });
    }

    fn show_nova_mods(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, settings_manager: &Arc<SettingsManager>) {
        let mods = state.read().mods.clone();

        if mods.is_empty() {
            ui.label(RichText::new("No NOVA mods loaded").color(ui.visuals().weak_text_color()));
            if ui.button("Create New Mod").clicked() {
                // Trigger mod creation
            }
        } else {
            for (_, mod_entry) in mods {
                let mod_path_buf = std::path::PathBuf::from(&mod_entry.path);
                let is_selected = self.tree_state.selected_file.as_ref() == Some(&mod_path_buf);

                ui.horizontal(|ui| {
                    ui.add_space(16.0);

                    let response = ui.selectable_label(is_selected, format!("⚡ {}", mod_entry.name));

                    if response.clicked() {
                        self.tree_state.selected_file = Some(mod_path_buf.clone());
                    }

                    response.context_menu(|ui| {
                        self.mod_context_menu(ui, &mod_entry, state, rt, settings_manager);
                    });
                });
            }
        }
    }

    fn file_icon(path: &std::path::Path) -> &'static str {
        match path.extension().and_then(|e| e.to_str()) {
            Some("nova") => "📄",
            Some("kt") | Some("kts") => "📄",
            Some("gradle") => "⚙",
            Some("json") => "📋",
            Some("toml") => "⚙",
            Some("md") => "📝",
            Some("txt") => "📄",
            Some("java") => "☕",
            Some("rs") => "🦀",
            Some("js") | Some("ts") => "📄",
            Some("html") | Some("css") => "🌐",
            Some("png") | Some("jpg") | Some("jpeg") | Some("gif") => "🖼",
            Some("json") => "📋",
            _ => "📄",
        }
    }

    fn open_file_in_editor(&self, path: &std::path::Path, state: &Arc<RwLock<AppState>>) {
        // Read file content and open in editor
        if let Ok(content) = std::fs::read_to_string(path) {
            let mut state_guard = state.write();
            let path_str = path.to_string_lossy().to_string();
            let file_entry = FileEntry {
                name: path.file_name().and_then(|n| n.to_str()).unwrap_or("").to_string(),
                path: path_str.clone(),
                is_dir: false,
                size: None,
                modified: None,
                content,
                is_dirty: false,
                language: Self::detect_language(path),
            };
            state_guard.open_files.push(file_entry);
            state_guard.active_file = Some(path.to_path_buf());
        }
    }

    fn detect_language(path: &std::path::Path) -> String {
        match path.extension().and_then(|e| e.to_str()) {
            Some("nova") => "nova".to_string(),
            Some("kt") | Some("kts") => "kotlin".to_string(),
            Some("gradle") => "kotlin".to_string(),
            Some("java") => "java".to_string(),
            Some("rs") => "rust".to_string(),
            Some("json") => "json".to_string(),
            Some("toml") => "toml".to_string(),
            Some("md") => "markdown".to_string(),
            Some("txt") => "plaintext".to_string(),
            _ => "plaintext".to_string(),
        }
    }

    fn finish_rename(&self, old_path: &std::path::Path, state: &Arc<RwLock<AppState>>) {
        let new_name = &self.tree_state.rename_buffer;
        if new_name.is_empty() {
            return;
        }

        if let Some(parent) = old_path.parent() {
            let new_path = parent.join(new_name);
            if !new_path.exists() {
                let _ = std::fs::rename(old_path, &new_path);
                // Update state
                let mut state_guard = state.write();
                let old_path_str = old_path.to_string_lossy().to_string();
                let new_path_str = new_path.to_string_lossy().to_string();
                if let Some(idx) = state_guard.open_files.iter().position(|f| f.path == old_path_str) {
                    state_guard.open_files[idx].path = new_path_str.clone();
                    state_guard.open_files[idx].name = new_name.clone();
                }
                if state_guard.active_file.as_ref() == Some(&old_path.to_path_buf()) {
                    state_guard.active_file = Some(new_path.to_path_buf());
                }
            }
        }
        // Note: tree_state is not mutable here, would need &mut self
    }

    fn cancel_rename(&mut self) {
        self.tree_state.renaming = None;
        self.tree_state.rename_buffer.clear();
    }

    // Context menus
    fn project_context_menu(&self, ui: &mut Ui, project: &NovaProject, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, settings_manager: &Arc<SettingsManager>) {
        if ui.button("New File").clicked() {
            // Create new file in project
            ui.close_menu();
        }
        if ui.button("New Folder").clicked() {
            // Create new folder
            ui.close_menu();
        }
        ui.separator();
        if ui.button("Build Project").clicked() {
            // Build project via NovaCli
            let project_path = project.path.clone();
            let settings_mgr = Arc::clone(settings_manager);
            let rt_clone = Arc::clone(rt);
            rt_clone.spawn(async move {
                let _ = ProjectManager::compile_project("build".to_string(), project_path).await;
            });
            ui.close_menu();
        }
        if ui.button("Run Project").clicked() {
            let project_path = project.path.clone();
            let settings_mgr = Arc::clone(settings_manager);
            let rt_clone = Arc::clone(rt);
            rt_clone.spawn(async move {
                // Get settings from settings manager
                let settings = settings_mgr.load_settings().await.unwrap_or_default();
                let _ = ProjectManager::run_project("run".to_string(), project_path, &settings).await;
            });
            ui.close_menu();
        }
        ui.separator();
        if ui.button("Open in Terminal").clicked() {
            // Open terminal at project path
            ui.close_menu();
        }
        if ui.button("Reveal in Explorer").clicked() {
            let _ = std::process::Command::new("explorer").arg(&project.path).spawn();
            ui.close_menu();
        }
        ui.separator();
        if ui.button("Close Project").clicked() {
            let mut state_guard = state.write();
            let project_id = project.id.clone();
            state_guard.projects.remove(&project_id);
            ui.close_menu();
        }
    }

    fn folder_context_menu(&self, ui: &mut Ui, path: &std::path::Path, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, settings_manager: &Arc<SettingsManager>) {
        if ui.button("New File").clicked() {
            ui.close_menu();
        }
        if ui.button("New Folder").clicked() {
            ui.close_menu();
        }
        ui.separator();
        if ui.button("Rename").clicked() {
            // Start rename - would need &mut self
            ui.close_menu();
        }
        if ui.button("Delete").clicked() {
            let _ = std::fs::remove_dir_all(path);
            ui.close_menu();
        }
        ui.separator();
        if ui.button("Open in Terminal").clicked() {
            ui.close_menu();
        }
        if ui.button("Reveal in Explorer").clicked() {
            let _ = std::process::Command::new("explorer").arg(path).spawn();
            ui.close_menu();
        }
    }

    fn file_context_menu(&self, ui: &mut Ui, path: &std::path::Path, state: &Arc<RwLock<AppState>>) {
        if ui.button("Open").clicked() {
            self.open_file_in_editor(path, state);
            ui.close_menu();
        }
        ui.separator();
        if ui.button("Rename").clicked() {
            // Start rename
            ui.close_menu();
        }
        if ui.button("Delete").clicked() {
            let _ = std::fs::remove_file(path);
            ui.close_menu();
        }
        ui.separator();
        if ui.button("Copy Path").clicked() {
            ui.output_mut(|o| o.copied_text = path.to_string_lossy().to_string());
            ui.close_menu();
        }
        if ui.button("Reveal in Explorer").clicked() {
            let _ = std::process::Command::new("explorer").args(["/select,", &path.to_string_lossy()]).spawn();
            ui.close_menu();
        }
    }

    fn mod_context_menu(&self, ui: &mut Ui, mod_entry: &NovaMod, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, settings_manager: &Arc<SettingsManager>) {
        if ui.button("Open Mod").clicked() {
            // Open mod in designer
            ui.close_menu();
        }
        if ui.button("Validate Mod").clicked() {
            let mod_path = mod_entry.path.clone();
            let settings_mgr = Arc::clone(settings_manager);
            let rt_clone = Arc::clone(rt);
            rt_clone.spawn(async move {
                let _ = ProjectManager::validate_project("validate".to_string(), mod_path, true).await;
            });
            ui.close_menu();
        }
        ui.separator();
        if ui.button("Reload Mod").clicked() {
            let mod_path = mod_entry.path.clone();
            let settings_mgr = Arc::clone(settings_manager);
            let rt_clone = Arc::clone(rt);
            rt_clone.spawn(async move {
                let _ = ProjectManager::reload_project("reload".to_string(), mod_path, 5000).await;
            });
            ui.close_menu();
        }
        if ui.button("Unload Mod").clicked() {
            let mut state_guard = state.write();
            let mod_id = mod_entry.id.clone();
            state_guard.mods.remove(&mod_id);
            ui.close_menu();
        }
    }
}