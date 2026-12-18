//! Settings persistence for NOVA Studio

use std::path::PathBuf;
use directories::ProjectDirs;
use serde::{Deserialize, Serialize};
use tokio::fs;
use anyhow::Result;
use crate::types::NovaSettings;
use crate::error::NovaError;

const SETTINGS_FILE: &str = "settings.json";
const PROJECTS_FILE: &str = "projects.json";

pub struct SettingsManager {
    config_dir: PathBuf,
}

impl SettingsManager {
    pub async fn new() -> Result<Self> {
        let proj_dirs = ProjectDirs::from("dev", "nova", "Nova Studio")
            .ok_or_else(|| NovaError::system_permission_denied("get project directories"))?;
        let config_dir = proj_dirs.config_dir().to_path_buf();
        fs::create_dir_all(&config_dir).await?;
        Ok(Self { config_dir })
    }

    pub async fn load_settings(&self) -> Result<NovaSettings> {
        let settings_path = self.config_dir.join(SETTINGS_FILE);
        if settings_path.exists() {
            let content = fs::read_to_string(&settings_path).await?;
            let settings: NovaSettings = serde_json::from_str(&content)?;
            Ok(settings)
        } else {
            Ok(NovaSettings::default())
        }
    }

    pub async fn save_settings(&self, settings: &NovaSettings) -> Result<()> {
        let settings_path = self.config_dir.join(SETTINGS_FILE);
        let content = serde_json::to_string_pretty(settings)?;
        fs::write(&settings_path, content).await?;
        Ok(())
    }

    pub async fn load_projects(&self) -> Result<Vec<crate::types::NovaProject>> {
        let projects_path = self.config_dir.join(PROJECTS_FILE);
        if projects_path.exists() {
            let content = fs::read_to_string(&projects_path).await?;
            let projects: Vec<crate::types::NovaProject> = serde_json::from_str(&content)?;
            Ok(projects)
        } else {
            Ok(Vec::new())
        }
    }

    pub async fn save_projects(&self, projects: &[crate::types::NovaProject]) -> Result<()> {
        let projects_path = self.config_dir.join(PROJECTS_FILE);
        let content = serde_json::to_string_pretty(projects)?;
        fs::write(&projects_path, content).await?;
        Ok(())
    }

    pub fn get_logs_dir(&self) -> PathBuf {
        let proj_dirs = ProjectDirs::from("dev", "nova", "Nova Studio").unwrap();
        proj_dirs.data_dir().join("logs")
    }
}

impl Default for SettingsManager {
    fn default() -> Self {
        Self {
            config_dir: PathBuf::from("."),
        }
    }
}