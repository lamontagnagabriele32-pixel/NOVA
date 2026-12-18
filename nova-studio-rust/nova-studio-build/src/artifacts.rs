//! Artifact management for NOVA Studio builds

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::fs;
use std::process::Command;
use anyhow::{Result, Context};
use serde::{Deserialize, Serialize};
use sha2::{Sha256, Digest};
use walkdir::WalkDir;

/// Artifact configuration
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ArtifactConfig {
    pub output_dir: PathBuf,
    pub version: String,
    pub architecture: super::Architecture,
    pub build_type: super::BuildType,
    pub include_sources: bool,
    pub include_debug_symbols: bool,
    pub package_formats: Vec<PackageFormat>,
    pub sign_artifacts: bool,
    pub certificate_path: Option<PathBuf>,
    pub timestamp_server: Option<String>,
    pub metadata: HashMap<String, String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum PackageFormat {
    Zip,
    TarGz,
    TarXz,
    Msi,
    Dmg,
    AppImage,
    Deb,
    Rpm,
}

impl Default for ArtifactConfig {
    fn default() -> Self {
        Self {
            output_dir: PathBuf::from("dist/artifacts"),
            version: "0.1.0".to_string(),
            architecture: super::Architecture::X86_64,
            build_type: super::BuildType::Release,
            include_sources: false,
            include_debug_symbols: false,
            package_formats: vec![PackageFormat::Zip],
            sign_artifacts: false,
            certificate_path: None,
            timestamp_server: None,
            metadata: HashMap::new(),
        }
    }
}

/// Artifact manager
pub struct ArtifactManager {
    config: ArtifactConfig,
}

impl ArtifactManager {
    pub fn new(config: ArtifactConfig) -> Self {
        Self { config }
    }

    pub fn create_artifacts(&self, bundle_dir: &Path) -> Result<Vec<Artifact>> {
        let mut artifacts = Vec::new();

        for format in &self.config.package_formats {
            let artifact = self.create_package(bundle_dir, *format)?;
            artifacts.push(artifact);
        }

        // Create checksums
        let checksums = self.generate_checksums(&artifacts)?;
        artifacts.push(checksums);

        // Create release metadata
        let metadata = self.create_release_metadata(&artifacts)?;
        artifacts.push(metadata);

        Ok(artifacts)
    }

    fn create_package(&self, bundle_dir: &Path, format: PackageFormat) -> Result<Artifact> {
        let arch_str = match self.config.architecture {
            super::Architecture::X86_64 => "x64",
            super::Architecture::Aarch64 => "arm64",
            super::Architecture::X86 => "x86",
        };

        let build_str = match self.config.build_type {
            super::BuildType::Debug => "debug",
            super::BuildType::Release => "release",
        };

        let base_name = format!(
            "nova-studio-{}-{}-{}-{}",
            self.config.version, arch_str, build_str, format_extension(format)
        );

        let output_path = self.config.output_dir.join(&base_name);

        match format {
            PackageFormat::Zip => self.create_zip(bundle_dir, &output_path)?,
            PackageFormat::TarGz => self.create_tar_gz(bundle_dir, &output_path)?,
            PackageFormat::TarXz => self.create_tar_xz(bundle_dir, &output_path)?,
            PackageFormat::Msi => self.create_msi(bundle_dir, &output_path)?,
            PackageFormat::Dmg => self.create_dmg(bundle_dir, &output_path)?,
            PackageFormat::AppImage => self.create_appimage(bundle_dir, &output_path)?,
            PackageFormat::Deb => self.create_deb(bundle_dir, &output_path)?,
            PackageFormat::Rpm => self.create_rpm(bundle_dir, &output_path)?,
        }

        let checksum = self.calculate_checksum(&output_path)?;
        let size = fs::metadata(&output_path)?.len();

        Ok(Artifact {
            name: base_name,
            path: output_path,
            format,
            checksum,
            size,
            version: self.config.version.clone(),
            architecture: self.config.architecture,
            build_type: self.config.build_type,
            created_at: chrono::Utc::now(),
        })
    }

    fn create_zip(&self, bundle_dir: &Path, output_path: &Path) -> Result<()> {
        let file = fs::File::create(output_path)?;
        let mut zip = zip::ZipWriter::new(std::io::BufWriter::new(file));
        let options = zip::write::FileOptions::default()
            .compression_method(zip::CompressionMethod::Deflated);

        let base_name = output_path.file_stem().unwrap().to_string_lossy().to_string();

        for entry in WalkDir::new(bundle_dir) {
            let entry = entry?;
            let path = entry.path();

            if path.is_file() {
                let relative = path.strip_prefix(bundle_dir)?;
                let zip_path = format!("{}/{}", base_name, relative.display());

                zip.start_file(&zip_path, options)?;
                let mut f = fs::File::open(path)?;
                std::io::copy(&mut f, &mut zip)?;
            }
        }

        zip.finish()?;
        Ok(())
    }

    fn create_tar_gz(&self, bundle_dir: &Path, output_path: &Path) -> Result<()> {
        let file = fs::File::create(output_path)?;
        let encoder = flate2::write::GzEncoder::new(file, flate2::Compression::default());
        let mut tar = tar::Builder::new(encoder);

        let mut base_name = output_path.file_stem().unwrap().to_string_lossy().to_string();
        base_name = base_name.strip_suffix(".tar").unwrap_or(&base_name).to_string();

        tar.append_dir_all(&base_name, bundle_dir)?;
        tar.finish()?;
        Ok(())
    }

    fn create_tar_xz(&self, bundle_dir: &Path, output_path: &Path) -> Result<()> {
        let file = fs::File::create(output_path)?;
        let encoder = xz2::write::XzEncoder::new(file, 6);
        let mut tar = tar::Builder::new(encoder);

        let base_name = output_path.file_stem().unwrap().to_string_lossy().to_string();
        let base_name = base_name.strip_suffix(".tar").unwrap_or(&base_name).to_string();

        tar.append_dir_all(&base_name, bundle_dir)?;
        tar.finish()?;
        Ok(())
    }

    fn create_msi(&self, _bundle_dir: &Path, _output_path: &Path) -> Result<()> {
        // MSI creation would require WiX toolset
        tracing::warn!("MSI package format not yet implemented");
        Ok(())
    }

    fn create_dmg(&self, _bundle_dir: &Path, _output_path: &Path) -> Result<()> {
        // DMG creation for macOS
        tracing::warn!("DMG package format not yet implemented");
        Ok(())
    }

    fn create_appimage(&self, _bundle_dir: &Path, _output_path: &Path) -> Result<()> {
        // AppImage creation for Linux
        tracing::warn!("AppImage package format not yet implemented");
        Ok(())
    }

    fn create_deb(&self, _bundle_dir: &Path, _output_path: &Path) -> Result<()> {
        // DEB package creation for Debian/Ubuntu
        tracing::warn!("DEB package format not yet implemented");
        Ok(())
    }

    fn create_rpm(&self, _bundle_dir: &Path, _output_path: &Path) -> Result<()> {
        // RPM package creation for Fedora/RHEL
        tracing::warn!("RPM package format not yet implemented");
        Ok(())
    }

    fn calculate_checksum(&self, path: &Path) -> Result<String> {
        let mut hasher = Sha256::new();
        let mut file = fs::File::open(path)?;
        std::io::copy(&mut file, &mut hasher)?;
        Ok(hex::encode(hasher.finalize()))
    }

    fn generate_checksums(&self, artifacts: &[Artifact]) -> Result<Artifact> {
        let checksums_path = self.config.output_dir.join("checksums.sha256");
        let mut output = String::new();

        for artifact in artifacts {
            output.push_str(&format!("{}  {}\n", artifact.checksum, artifact.path.file_name().unwrap().to_string_lossy()));
        }

        fs::write(&checksums_path, output)?;

        let checksum = self.calculate_checksum(&checksums_path)?;
        let size = fs::metadata(&checksums_path)?.len();

        Ok(Artifact {
            name: "checksums.sha256".to_string(),
            path: checksums_path,
            format: PackageFormat::Zip, // Not really a package
            checksum,
            size,
            version: self.config.version.clone(),
            architecture: self.config.architecture,
            build_type: self.config.build_type,
            created_at: chrono::Utc::now(),
        })
    }

    fn create_release_metadata(&self, artifacts: &[Artifact]) -> Result<Artifact> {
        let metadata_path = self.config.output_dir.join("release.json");

        #[derive(Serialize)]
        struct ReleaseMetadata {
            version: String,
            architecture: String,
            build_type: String,
            created_at: String,
            artifacts: Vec<ArtifactInfo>,
        }

        #[derive(Serialize)]
        struct ArtifactInfo {
            name: String,
            format: String,
            checksum: String,
            size: u64,
            url: String,
        }

        let artifacts_info: Vec<ArtifactInfo> = artifacts.iter().map(|a| ArtifactInfo {
            name: a.name.clone(),
            format: format!("{:?}", a.format),
            checksum: a.checksum.clone(),
            size: a.size,
            url: format!("https://github.com/nova/nova-studio/releases/download/v{}/{}", self.config.version, a.path.file_name().unwrap().to_string_lossy()),
        }).collect();

        let metadata = ReleaseMetadata {
            version: self.config.version.clone(),
            architecture: format!("{:?}", self.config.architecture),
            build_type: format!("{:?}", self.config.build_type),
            created_at: chrono::Utc::now().to_rfc3339(),
            artifacts: artifacts_info,
        };

        let json = serde_json::to_string_pretty(&metadata)?;
        fs::write(&metadata_path, json)?;

        let checksum = self.calculate_checksum(&metadata_path)?;
        let size = fs::metadata(&metadata_path)?.len();

        Ok(Artifact {
            name: "release.json".to_string(),
            path: metadata_path,
            format: PackageFormat::Zip,
            checksum,
            size,
            version: self.config.version.clone(),
            architecture: self.config.architecture,
            build_type: self.config.build_type,
            created_at: chrono::Utc::now(),
        })
    }

    pub fn sign_artifact(&self, artifact: &Artifact) -> Result<()> {
        if self.config.sign_artifacts {
            if let Some(cert) = &self.config.certificate_path {
                let mut args = vec![
                    "sign",
                    "/f", cert.to_str().unwrap(),
                    "/fd", "sha256",
                    "/a",
                ];

                if let Some(ts) = &self.config.timestamp_server {
                    args.push("/tr");
                    args.push(ts);
                    args.push("/td");
                    args.push("sha256");
                }

                args.push(artifact.path.to_str().unwrap());

                let status = Command::new("signtool")
                    .args(&args)
                    .status()
                    .context("Failed to execute signtool")?;

                if !status.success() {
                    anyhow::bail!("Artifact signing failed");
                }
            }
        }
        Ok(())
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Artifact {
    pub name: String,
    pub path: PathBuf,
    pub format: PackageFormat,
    pub checksum: String,
    pub size: u64,
    pub version: String,
    pub architecture: super::Architecture,
    pub build_type: super::BuildType,
    pub created_at: chrono::DateTime<chrono::Utc>,
}

fn format_extension(format: PackageFormat) -> &'static str {
    match format {
        PackageFormat::Zip => "zip",
        PackageFormat::TarGz => "tar.gz",
        PackageFormat::TarXz => "tar.xz",
        PackageFormat::Msi => "msi",
        PackageFormat::Dmg => "dmg",
        PackageFormat::AppImage => "AppImage",
        PackageFormat::Deb => "deb",
        PackageFormat::Rpm => "rpm",
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use tempfile::TempDir;

    #[test]
    fn test_artifact_config_default() {
        let config = ArtifactConfig::default();
        assert_eq!(config.package_formats, vec![PackageFormat::Zip]);
        assert!(!config.include_sources);
    }

    #[test]
    fn test_format_extension() {
        assert_eq!(format_extension(PackageFormat::Zip), "zip");
        assert_eq!(format_extension(PackageFormat::TarGz), "tar.gz");
        assert_eq!(format_extension(PackageFormat::TarXz), "tar.xz");
    }
}