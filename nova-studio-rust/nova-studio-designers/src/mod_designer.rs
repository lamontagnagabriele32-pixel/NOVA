//! Mod Designer - Main mod configuration designer

use std::path::PathBuf;
use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use nova_studio_core::{NovaMod, NovaProject};
use serde::{Deserialize, Serialize};
use anyhow::Result;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ModDesignerState {
    pub mod_info: ModInfo,
    pub dependencies: Vec<DependencyEntry>,
    pub metadata: ModMetadata,
    pub build_config: BuildConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ModInfo {
    pub id: String,
    pub name: String,
    pub version: String,
    pub description: String,
    pub authors: Vec<String>,
    pub website: String,
    pub license: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DependencyEntry {
    pub mod_id: String,
    pub version_range: String,
    pub optional: bool,
    pub reason: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ModMetadata {
    pub supported_mc_versions: Vec<String>,
    pub nova_version: String,
    pub load_order: i32,
    pub client_only: bool,
    pub server_only: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BuildConfig {
    pub output_dir: PathBuf,
    pub generate_sources: bool,
    pub optimize: bool,
    pub debug_info: bool,
    pub signing_key: Option<PathBuf>,
}

impl Default for ModDesignerState {
    fn default() -> Self {
        Self {
            mod_info: ModInfo::default(),
            dependencies: Vec::new(),
            metadata: ModMetadata::default(),
            build_config: BuildConfig::default(),
            dirty: false,
        }
    }
}

impl Default for ModInfo {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            version: "1.0.0".to_string(),
            description: String::new(),
            authors: Vec::new(),
            website: String::new(),
            license: "MIT".to_string(),
        }
    }
}

impl Default for ModMetadata {
    fn default() -> Self {
        Self {
            supported_mc_versions: vec!["1.20.1".to_string()],
            nova_version: "0.1.0".to_string(),
            load_order: 0,
            client_only: false,
            server_only: false,
        }
    }
}

impl Default for BuildConfig {
    fn default() -> Self {
        Self {
            output_dir: PathBuf::from("build"),
            generate_sources: true,
            optimize: false,
            debug_info: true,
            signing_key: None,
        }
    }
}

pub struct ModDesigner {
    state: Arc<RwLock<ModDesignerState>>,
    project: Option<NovaProject>,
}

impl ModDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(ModDesignerState::default())),
            project: None,
        }
    }

    pub fn load_mod(&mut self, mod_info: &NovaMod) {
        let mut state = self.state.write();
        state.mod_info = ModInfo {
            id: mod_info.id.clone(),
            name: mod_info.name.clone(),
            version: mod_info.version.clone(),
            description: mod_info.description.clone(),
            authors: mod_info.authors.clone(),
            website: String::new(),
            license: "MIT".to_string(),
        };
        state.dependencies = mod_info.dependencies.iter().map(|dep| DependencyEntry {
            mod_id: dep.clone(),
            version_range: "*".to_string(),
            optional: false,
            reason: String::new(),
        }).collect();
        state.metadata = ModMetadata {
            supported_mc_versions: mod_info.supported_mc_versions.clone(),
            nova_version: mod_info.nova_version.clone(),
            load_order: 0,
            client_only: false,
            server_only: false,
        };
        state.dirty = false;
    }

    pub fn load_project(&mut self, project: NovaProject) {
        self.project = Some(project);
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Mod Designer");
            ui.separator();

            self.show_basic_info(ui);
            ui.add_space(16.0);

            self.show_dependencies(ui);
            ui.add_space(16.0);

            self.show_metadata(ui);
            ui.add_space(16.0);

            self.show_build_config(ui);
        });
    }

    fn show_basic_info(&mut self, ui: &mut Ui) {
        ui.heading("Basic Information");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Mod ID:");
            ui.text_edit_singleline(&mut state.mod_info.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.mod_info.name);
        });

        ui.horizontal(|ui| {
            ui.label("Version:");
            ui.text_edit_singleline(&mut state.mod_info.version);
        });

        ui.horizontal(|ui| {
            ui.label("Description:");
            ui.text_edit_multiline(&mut state.mod_info.description);
        });

        ui.horizontal(|ui| {
            ui.label("Authors:");
            // Simplified - would use a list editor
            ui.text_edit_singleline(&mut state.mod_info.authors.join(", "));
        });

        ui.horizontal(|ui| {
            ui.label("Website:");
            ui.text_edit_singleline(&mut state.mod_info.website);
        });

        ui.horizontal(|ui| {
            ui.label("License:");
            ui.text_edit_singleline(&mut state.mod_info.license);
        });

        state.dirty = true;
    }

    fn show_dependencies(&mut self, ui: &mut Ui) {
        ui.heading("Dependencies");
        ui.separator();

        let mut state = self.state.write();

        // Add dependency button
        if ui.button("Add Dependency").clicked() {
            state.dependencies.push(DependencyEntry {
                mod_id: String::new(),
                version_range: "*".to_string(),
                optional: false,
                reason: String::new(),
            });
        }

        ui.add_space(8.0);

        // Dependencies list
        let mut to_remove = None;
        for (idx, dep) in state.dependencies.iter_mut().enumerate() {
            ui.group(|ui| {
                ui.horizontal(|ui| {
                    ui.label(format!("Dependency {}", idx + 1));
                    if ui.button("✕").clicked() {
                        to_remove = Some(idx);
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Mod ID:");
                    ui.text_edit_singleline(&mut dep.mod_id);
                });

                ui.horizontal(|ui| {
                    ui.label("Version Range:");
                    ui.text_edit_singleline(&mut dep.version_range);
                });

                ui.horizontal(|ui| {
                    ui.checkbox(&mut dep.optional, "Optional");
                    ui.label("Reason:");
                    ui.text_edit_singleline(&mut dep.reason);
                });
            });

            ui.add_space(8.0);
        }

        if let Some(idx) = to_remove {
            state.dependencies.remove(idx);
        }

        state.dirty = true;
    }

    fn show_metadata(&mut self, ui: &mut Ui) {
        ui.heading("Metadata");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Supported MC Versions:");
            // Simplified
            ui.text_edit_singleline(&mut state.metadata.supported_mc_versions.join(", "));
        });

        ui.horizontal(|ui| {
            ui.label("NOVA Version:");
            ui.text_edit_singleline(&mut state.metadata.nova_version);
        });

        ui.horizontal(|ui| {
            ui.label("Load Order:");
            ui.add(egui::DragValue::new(&mut state.metadata.load_order));
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.metadata.client_only, "Client Only");
            ui.checkbox(&mut state.metadata.server_only, "Server Only");
        });

        state.dirty = true;
    }

    fn show_build_config(&mut self, ui: &mut Ui) {
        ui.heading("Build Configuration");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Output Directory:");
            ui.text_edit_singleline(&mut state.build_config.output_dir.to_string_lossy().to_string());
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.build_config.generate_sources, "Generate Sources");
            ui.checkbox(&mut state.build_config.optimize, "Optimize");
            ui.checkbox(&mut state.build_config.debug_info, "Debug Info");
        });

        state.dirty = true;
    }

    pub fn save(&self, path: &PathBuf) -> Result<()> {
        let state = self.state.read();
        let content = serde_json::to_string_pretty(&*state)?;
        std::fs::write(path, content)?;
        Ok(())
    }

    pub fn generate_mod_nova(&self) -> String {
        let state = self.state.read();
        format!(
            r#"mod {} {{
    version = "{}"
    description = "{}"
    authors = [{}]
    dependencies = [{}]
    supported_mc_versions = [{}]
    nova_version = "{}"
}}"#,
            state.mod_info.id,
            state.mod_info.version,
            state.mod_info.description,
            state.mod_info.authors.iter().map(|a| format!("\"{}\"", a)).collect::<Vec<_>>().join(", "),
            state.dependencies.iter().map(|d| format!("\"{}\"", d.mod_id)).collect::<Vec<_>>().join(", "),
            state.metadata.supported_mc_versions.iter().map(|v| format!("\"{}\"", v)).collect::<Vec<_>>().join(", "),
            state.metadata.nova_version,
        )
    }
}

impl Default for ModDesigner {
    fn default() -> Self {
        Self::new()
    }
}