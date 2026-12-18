//! Status bar component for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Vec2, Color32, Stroke, Sense, Rect, Pos2, Align2, RichText, Id, TextStyle};
use nova_studio_core::{AppState, NovaSettings, NovaProject, FileEntry};

pub struct StatusBar {
    pub show_line_column: bool,
    pub show_encoding: bool,
    pub show_line_ending: bool,
    pub show_language: bool,
    pub show_git_branch: bool,
    pub show_sync_status: bool,
}

impl StatusBar {
    pub fn new() -> Self {
        Self {
            show_line_column: true,
            show_encoding: true,
            show_line_ending: true,
            show_language: true,
            show_git_branch: true,
            show_sync_status: true,
        }
    }

    pub fn show(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>) {
        let state_guard = state.read();

        ui.horizontal(|ui| {
            ui.set_min_height(24.0);

            // Left section - Errors/Warnings
            self.show_diagnostics(ui, &state_guard);

            ui.separator();

            // Center section - Git branch, sync status
            if self.show_git_branch {
                self.show_git_info(ui, &state_guard);
                ui.separator();
            }

            // Right section - File info
            self.show_file_info(ui, &state_guard);
        });
    }

    fn show_diagnostics(&self, ui: &mut Ui, state: &parking_lot::RwLockReadGuard<AppState>) {
        // Count problems from open files
        let mut errors = 0;
        let mut warnings = 0;
        let mut infos = 0;

        // In a real implementation, this would come from LSP diagnostics
        // For now, show placeholder
        ui.horizontal(|ui| {
            if errors > 0 {
                ui.label(RichText::new(format!("✕ {}", errors)).color(Color32::from_rgb(255, 100, 100)).size(11.0));
            }
            if warnings > 0 {
                ui.label(RichText::new(format!("⚠ {}", warnings)).color(Color32::from_rgb(255, 200, 100)).size(11.0));
            }
            if infos > 0 {
                ui.label(RichText::new(format!("ℹ {}", infos)).color(Color32::from_rgb(100, 200, 255)).size(11.0));
            }

            if errors == 0 && warnings == 0 && infos == 0 {
                ui.label(RichText::new("✓ No issues").color(Color32::from_rgb(100, 255, 100)).size(11.0));
            }
        });
    }

    fn show_git_info(&self, ui: &mut Ui, state: &parking_lot::RwLockReadGuard<AppState>) {
        if let Some(active_file) = &state.active_file {
            if let Some((_, project)) = state.projects.iter().find(|(_, p)| active_file.starts_with(std::path::Path::new(&p.path))) {
                // Try to get git branch
                let project_path = std::path::Path::new(&project.path);
                let branch = Self::get_git_branch(project_path);
                if let Some(branch) = branch {
                    ui.label(RichText::new(format!("🌿 {}", branch)).size(11.0));

                    // Sync status
                    if self.show_sync_status {
                        let (ahead, behind) = Self::get_sync_status(project_path);
                        if ahead > 0 || behind > 0 {
                            let mut sync_text = String::new();
                            if ahead > 0 { sync_text.push_str(&format!("↑{}", ahead)); }
                            if behind > 0 { sync_text.push_str(&format!("↓{}", behind)); }
                            ui.label(RichText::new(sync_text).color(Color32::from_rgb(200, 200, 100)).size(11.0));
                        } else {
                            ui.label(RichText::new("✓").color(Color32::from_rgb(100, 255, 100)).size(11.0));
                        }
                    }
                }
            }
        }
    }

    fn show_file_info(&self, ui: &mut Ui, state: &parking_lot::RwLockReadGuard<AppState>) {
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            if let Some(active_file) = &state.active_file {
                let active_file_str = active_file.to_string_lossy().to_string();
                if let Some(file_entry) = state.open_files.iter().find(|f| f.path == active_file_str) {
                    // Line ending
                    if self.show_line_ending {
                        ui.label(RichText::new("LF").size(11.0));
                        ui.separator();
                    }

                    // Encoding
                    if self.show_encoding {
                        ui.label(RichText::new("UTF-8").size(11.0));
                        ui.separator();
                    }

                    // Language
                    if self.show_language {
                        let lang = Self::language_display_name(&file_entry.language);
                        if ui.selectable_label(false, lang).clicked() {
                            // Show language picker
                        }
                        ui.separator();
                    }

                    // Line/Column
                    if self.show_line_column {
                        // In a real implementation, get from editor
                        ui.label(RichText::new("Ln 1, Col 1").size(11.0));
                        ui.separator();
                    }

                    // File name
                    if let Some(name) = active_file.file_name().and_then(|n| n.to_str()) {
                        let mut display = name.to_string();
                        if file_entry.is_dirty {
                            display.push('*');
                        }
                        ui.label(RichText::new(display).size(11.0));
                    }
                }
            }
        });
    }

    fn get_git_branch(path: &std::path::Path) -> Option<String> {
        let output = std::process::Command::new("git")
            .args(["rev-parse", "--abbrev-ref", "HEAD"])
            .current_dir(path)
            .output()
            .ok()?;

        if output.status.success() {
            String::from_utf8(output.stdout).ok().map(|s| s.trim().to_string())
        } else {
            None
        }
    }

    fn get_sync_status(path: &std::path::Path) -> (usize, usize) {
        let output = std::process::Command::new("git")
            .args(["rev-list", "--left-right", "--count", "HEAD...@{u}"])
            .current_dir(path)
            .output();

        if let Ok(output) = output {
            if output.status.success() {
                if let Ok(stdout) = String::from_utf8(output.stdout) {
                    let parts: Vec<&str> = stdout.trim().split('\t').collect();
                    if parts.len() == 2 {
                        let ahead = parts[0].parse().unwrap_or(0);
                        let behind = parts[1].parse().unwrap_or(0);
                        return (ahead, behind);
                    }
                }
            }
        }
        (0, 0)
    }

    fn language_display_name(lang: &str) -> String {
        match lang {
            "nova" => "NOVA".to_string(),
            "kotlin" => "Kotlin".to_string(),
            "java" => "Java".to_string(),
            "rust" => "Rust".to_string(),
            "json" => "JSON".to_string(),
            "toml" => "TOML".to_string(),
            "markdown" => "Markdown".to_string(),
            "plaintext" => "Plain Text".to_string(),
            _ => lang.to_string(),
        }
    }
}