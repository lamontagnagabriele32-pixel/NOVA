//! Build system and NSIS installer for NOVA Studio

use std::path::{Path, PathBuf};
use std::process::Command;
use anyhow::{Result, Context};
use serde::{Deserialize, Serialize};
use walkdir::WalkDir;
use sha2::{Sha256, Digest};
use zip::write::FileOptions;
use std::io::BufWriter;

pub mod installer;
pub mod bundle;
pub mod artifacts;

pub use installer::{NsiScript, InstallerBuilder, InstallerConfig};
pub use bundle::{BundleBuilder, BundleConfig};
pub use artifacts::{ArtifactManager, ArtifactConfig};

/// Main build orchestration
pub struct BuildSystem {
    config: BuildConfig,
    artifact_manager: ArtifactManager,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BuildConfig {
    pub project_root: PathBuf,
    pub output_dir: PathBuf,
    pub version: String,
    pub architecture: Architecture,
    pub build_type: BuildType,
    pub sign_binaries: bool,
    pub certificate_path: Option<PathBuf>,
    pub timestamp_server: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Architecture {
    X86_64,
    Aarch64,
    X86,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum BuildType {
    Debug,
    Release,
}

impl Default for BuildConfig {
    fn default() -> Self {
        Self {
            project_root: PathBuf::from("."),
            output_dir: PathBuf::from("dist"),
            version: "0.1.0".to_string(),
            architecture: Architecture::X86_64,
            build_type: BuildType::Release,
            sign_binaries: false,
            certificate_path: None,
            timestamp_server: None,
        }
    }
}

impl BuildSystem {
    pub fn new(config: BuildConfig) -> Self {
        Self {
            artifact_manager: ArtifactManager::new(ArtifactConfig::default()),
            config,
        }
    }

    pub fn build_all(&mut self) -> Result<BuildArtifacts> {
        tracing::info!("Starting full build for NOVA Studio v{}", self.config.version);

        // 1. Build Rust workspace
        self.build_rust_workspace()?;

        // 2. Build Java components (compiler, runtime, LSP, DAP)
        self.build_java_components()?;

        // 3. Create application bundle
        let bundle_path = self.create_bundle()?;

        // 4. Create NSIS installer (Windows)
        #[cfg(target_os = "windows")]
        let installer_path = self.create_installer(&bundle_path)?;

        // 5. Create portable archive
        let portable_path = self.create_portable_archive(&bundle_path)?;

        // 6. Generate checksums
        self.generate_checksums(&[&bundle_path, &portable_path])?;

        Ok(BuildArtifacts {
            bundle: bundle_path,
            #[cfg(target_os = "windows")]
            installer: installer_path,
            portable: portable_path,
            checksums: self.config.output_dir.join("checksums.sha256"),
        })
    }

    fn build_rust_workspace(&self) -> Result<()> {
        tracing::info!("Building Rust workspace...");

        let profile = match self.config.build_type {
            BuildType::Debug => "",
            BuildType::Release => "--release",
        };

        let target = match self.config.architecture {
            Architecture::X86_64 => "x86_64-pc-windows-msvc",
            Architecture::Aarch64 => "aarch64-pc-windows-msvc",
            Architecture::X86 => "i686-pc-windows-msvc",
        };

        let status = Command::new("cargo")
            .args(["build", profile, "--target", target, "--workspace"])
            .current_dir(&self.config.project_root)
            .status()
            .context("Failed to execute cargo build")?;

        if !status.success() {
            anyhow::bail!("Rust workspace build failed");
        }

        Ok(())
    }

    fn build_java_components(&self) -> Result<()> {
        tracing::info!("Building Java components...");

        let nova_root = self.config.project_root.join("..");

        // Build with Gradle
        let gradlew = if cfg!(target_os = "windows") {
            nova_root.join("gradlew.bat")
        } else {
            nova_root.join("gradlew")
        };

        if !gradlew.exists() {
            tracing::warn!("Gradle wrapper not found, skipping Java build");
            return Ok(());
        }

        let status = Command::new(&gradlew)
            .args(["build", "-x", "test", "--no-daemon"])
            .current_dir(&nova_root)
            .status()
            .context("Failed to execute gradle build")?;

        if !status.success() {
            anyhow::bail!("Java components build failed");
        }

        Ok(())
    }

    fn create_bundle(&self) -> Result<PathBuf> {
        tracing::info!("Creating application bundle...");

        let bundle_builder = BundleBuilder::new(BundleConfig {
            version: self.config.version.clone(),
            architecture: self.config.architecture,
            build_type: self.config.build_type,
            project_root: self.config.project_root.clone(),
            output_dir: self.config.output_dir.join("bundle"),
            ..Default::default()
        });

        bundle_builder.build()
    }

    #[cfg(target_os = "windows")]
    fn create_installer(&self, bundle_path: &Path) -> Result<PathBuf> {
        tracing::info!("Creating NSIS installer...");

        let installer_builder = InstallerBuilder::new(InstallerConfig {
            version: self.config.version.clone(),
            architecture: self.config.architecture,
            bundle_path: bundle_path.to_path_buf(),
            output_dir: self.config.output_dir.join("installer"),
            ..Default::default()
        });

        installer_builder.build()
    }

    fn create_portable_archive(&self, bundle_path: &Path) -> Result<PathBuf> {
        tracing::info!("Creating portable archive...");

        let output_path = self.config.output_dir.join(format!(
            "nova-studio-{}-{}-portable.zip",
            self.config.version,
            match self.config.architecture {
                Architecture::X86_64 => "x64",
                Architecture::Aarch64 => "arm64",
                Architecture::X86 => "x86",
            }
        ));

        let file = std::fs::File::create(&output_path)?;
        let mut zip = zip::ZipWriter::new(BufWriter::new(file));
        let options = FileOptions::default().compression_method(zip::CompressionMethod::Deflated);

        let base_name = format!("nova-studio-{}", self.config.version);

        for entry in WalkDir::new(bundle_path) {
            let entry = entry?;
            let path = entry.path();

            if path.is_file() {
                let relative = path.strip_prefix(bundle_path)?;
                let zip_path = format!("{}/{}", base_name, relative.display());

                zip.start_file(&zip_path, options)?;
                let mut f = std::fs::File::open(path)?;
                std::io::copy(&mut f, &mut zip)?;
            }
        }

        zip.finish()?;

        Ok(output_path)
    }

    fn generate_checksums(&self, files: &[&Path]) -> Result<()> {
        let checksums_path = self.config.output_dir.join("checksums.sha256");
        let mut output = String::new();

        for file in files {
            if file.exists() {
                let mut hasher = Sha256::new();
                let mut f = std::fs::File::open(file)?;
                std::io::copy(&mut f, &mut hasher)?;
                let hash = hasher.finalize();
                output.push_str(&format!("{}  {}\n", hex::encode(hash), file.file_name().unwrap().to_string_lossy()));
            }
        }

        std::fs::write(&checksums_path, output)?;
        Ok(())
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BuildArtifacts {
    pub bundle: PathBuf,
    #[cfg(target_os = "windows")]
    pub installer: PathBuf,
    pub portable: PathBuf,
    pub checksums: PathBuf,
}

/// Verify build artifacts
pub fn verify_artifacts(artifacts: &BuildArtifacts) -> Result<()> {
    tracing::info!("Verifying build artifacts...");

    // Verify bundle
    if !artifacts.bundle.exists() {
        anyhow::bail!("Bundle not found: {}", artifacts.bundle.display());
    }

    // Verify installer
    #[cfg(target_os = "windows")]
    if !artifacts.installer.exists() {
        anyhow::bail!("Installer not found: {}", artifacts.installer.display());
    }

    // Verify portable
    if !artifacts.portable.exists() {
        anyhow::bail!("Portable archive not found: {}", artifacts.portable.display());
    }

    // Verify checksums
    if !artifacts.checksums.exists() {
        anyhow::bail!("Checksums file not found: {}", artifacts.checksums.display());
    }

    // Verify checksums match
    let checksums_content = std::fs::read_to_string(&artifacts.checksums)?;
    for line in checksums_content.lines() {
        let parts: Vec<&str> = line.split_whitespace().collect();
        if parts.len() >= 2 {
            let expected_hash = parts[0];
            let filename = parts[1];
            let file_path = artifacts.checksums.parent().unwrap().join(filename);

            if file_path.exists() {
                let mut hasher = Sha256::new();
                let mut f = std::fs::File::open(&file_path)?;
                std::io::copy(&mut f, &mut hasher)?;
                let actual_hash = hex::encode(hasher.finalize());

                if actual_hash != expected_hash {
                    anyhow::bail!("Checksum mismatch for {}: expected {}, got {}", filename, expected_hash, actual_hash);
                }
            }
        }
    }

    tracing::info!("All artifacts verified successfully");
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use tempfile::TempDir;

    #[test]
    fn test_build_config_default() {
        let config = BuildConfig::default();
        assert_eq!(config.version, "0.1.0");
        assert_eq!(config.architecture, Architecture::X86_64);
        assert_eq!(config.build_type, BuildType::Release);
    }

    #[test]
    fn test_verify_checksums() {
        let temp = TempDir::new().unwrap();
        let file = temp.path().join("test.txt");
        std::fs::write(&file, b"test content").unwrap();

        let mut hasher = Sha256::new();
        hasher.update(b"test content");
        let hash = hex::encode(hasher.finalize());

        let checksums = temp.path().join("checksums.sha256");
        std::fs::write(&checksums, format!("{}  test.txt\n", hash)).unwrap();

        let artifacts = BuildArtifacts {
            bundle: file.clone(),
            #[cfg(target_os = "windows")]
            installer: file.clone(),
            portable: file.clone(),
            checksums,
        };

        assert!(verify_artifacts(&artifacts).is_ok());
    }
}