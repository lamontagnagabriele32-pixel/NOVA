//! Application state management for NOVA Studio

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use parking_lot::RwLock;
use tokio::sync::mpsc;
use notify::{Event, RecommendedWatcher, RecursiveMode, Watcher};
use crate::types::*;
use crate::error::*;
use crate::settings::SettingsManager;

pub type SharedState = Arc<RwLock<AppState>>;

#[derive(Debug, Default)]
pub struct AppState {
    pub projects: HashMap<String, NovaProject>,
    pub mods: HashMap<String, NovaMod>,
    pub terminal_sessions: HashMap<String, TerminalSession>,
    pub settings: NovaSettings,
    pub watchers: Vec<RecommendedWatcher>,
    pub live_reload_tx: Option<mpsc::UnboundedSender<LiveReloadEvent>>,
    // GUI-specific state
    pub open_files: Vec<FileEntry>,
    pub active_file: Option<PathBuf>,
}

impl AppState {
    pub fn new(settings: NovaSettings) -> Self {
        Self {
            settings,
            ..Default::default()
        }
    }
}

pub struct StateManager {
    state: SharedState,
    settings_manager: Arc<SettingsManager>,
}

impl StateManager {
    pub fn new(settings_manager: Arc<SettingsManager>, rt: &Arc<tokio::runtime::Runtime>) -> Self {
        let settings = rt.block_on(settings_manager.load_settings()).unwrap_or_default();
        let state = SharedState::new(RwLock::new(AppState::new(settings)));
        Self { state, settings_manager }
    }

    pub fn state(&self) -> SharedState {
        self.state.clone()
    }

    pub async fn load_projects(&self) -> NovaResult<()> {
        let projects = self.settings_manager.load_projects().await?;
        let mut state = self.state.write();
        for project in projects {
            state.projects.insert(project.id.clone(), project);
        }
        Ok(())
    }

    pub async fn save_projects(&self) -> NovaResult<()> {
        let projects: Vec<NovaProject> = self.state.read().projects.values().cloned().collect();
        self.settings_manager.save_projects(&projects).await?;
        Ok(())
    }

    pub async fn save_settings(&self, settings: &NovaSettings) -> NovaResult<()> {
        self.settings_manager.save_settings(settings).await?;
        Ok(())
    }

    pub fn get_project(&self, project_id: &str) -> Option<NovaProject> {
        self.state.read().projects.get(project_id).cloned()
    }

    pub fn get_all_projects(&self) -> Vec<NovaProject> {
        self.state.read().projects.values().cloned().collect()
    }

    pub fn add_project(&self, project: NovaProject) {
        self.state.write().projects.insert(project.id.clone(), project);
    }

    pub fn remove_project(&self, project_id: &str) {
        self.state.write().projects.remove(project_id);
    }

    pub fn update_project(&self, project: NovaProject) {
        self.state.write().projects.insert(project.id.clone(), project);
    }

    pub fn get_settings(&self) -> NovaSettings {
        self.state.read().settings.clone()
    }

    pub fn update_settings(&self, settings: NovaSettings) {
        self.state.write().settings = settings;
    }

    pub fn get_mods(&self) -> Vec<NovaMod> {
        self.state.read().mods.values().cloned().collect()
    }

    pub fn add_mod(&self, nova_mod: NovaMod) {
        self.state.write().mods.insert(nova_mod.id.clone(), nova_mod);
    }

    pub fn toggle_mod(&self, mod_id: &str, enabled: bool) -> Option<NovaMod> {
        let mut state = self.state.write();
        if let Some(mod_) = state.mods.get_mut(mod_id) {
            mod_.enabled = enabled;
            Some(mod_.clone())
        } else {
            None
        }
    }

    pub fn remove_mod(&self, mod_id: &str) {
        self.state.write().mods.remove(mod_id);
    }

    pub fn get_terminal_sessions(&self) -> Vec<TerminalSession> {
        self.state.read().terminal_sessions.values().cloned().collect()
    }

    pub fn create_terminal(&self, name: String, cwd: String, shell: Option<String>) -> TerminalSession {
        let session = TerminalSession {
            id: uuid::Uuid::new_v4().to_string(),
            name,
            cwd: cwd.clone(),
            shell: shell.unwrap_or_else(|| {
                if cfg!(target_os = "windows") {
                    "cmd.exe".to_string()
                } else {
                    "bash".to_string()
                }
            }),
            pid: None,
        };
        self.state.write().terminal_sessions.insert(session.id.clone(), session.clone());
        session
    }

    pub fn remove_terminal(&self, session_id: &str) {
        self.state.write().terminal_sessions.remove(session_id);
    }

    /// Watch a project directory for live reload
    pub fn watch_project_directory(path: &str, tx: mpsc::UnboundedSender<notify::Event>) -> NovaResult<RecommendedWatcher> {
        let path = path.to_string();

        let mut watcher: RecommendedWatcher = Watcher::new(
            move |res: Result<Event, notify::Error>| {
                if let Ok(event) = res {
                    let _ = tx.send(event);
                }
            },
            notify::Config::default(),
        ).map_err(|e| NovaError::unknown("watch_project_directory", &e.to_string()))?;

        watcher.watch(Path::new(&path), RecursiveMode::Recursive)
            .map_err(|e| NovaError::unknown("watch_project_directory", &e.to_string()))?;

        Ok(watcher)
    }
}