//! Application bundle creation for NOVA Studio

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::fs;
use std::process::Command;
use anyhow::Result;
use serde::{Deserialize, Serialize};
use walkdir::WalkDir;

/// Bundle configuration
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BundleConfig {
    pub version: String,
    pub architecture: super::Architecture,
    pub build_type: super::BuildType,
    pub project_root: PathBuf,
    pub output_dir: PathBuf,
    pub executable_name: String,
    pub icon_file: Option<PathBuf>,
    pub include_java_runtime: bool,
    pub java_runtime_path: Option<PathBuf>,
    pub include_nova_compiler: bool,
    pub nova_compiler_path: Option<PathBuf>,
    pub include_nova_runtime: bool,
    pub nova_runtime_path: Option<PathBuf>,
    pub include_lsp: bool,
    pub lsp_path: Option<PathBuf>,
    pub include_dap: bool,
    pub dap_path: Option<PathBuf>,
    pub additional_files: HashMap<String, PathBuf>,
    pub strip_binaries: bool,
    pub upx_compress: bool,
}

impl Default for BundleConfig {
    fn default() -> Self {
        Self {
            version: "0.1.0".to_string(),
            architecture: super::Architecture::X86_64,
            build_type: super::BuildType::Release,
            project_root: PathBuf::from("."),
            output_dir: PathBuf::from("dist/bundle"),
            executable_name: "nova-studio".to_string(),
            icon_file: None,
            include_java_runtime: true,
            java_runtime_path: None,
            include_nova_compiler: true,
            nova_compiler_path: None,
            include_nova_runtime: true,
            nova_runtime_path: None,
            include_lsp: true,
            lsp_path: None,
            include_dap: true,
            dap_path: None,
            additional_files: HashMap::new(),
            strip_binaries: true,
            upx_compress: false,
        }
    }
}

/// Bundle builder
pub struct BundleBuilder {
    config: BundleConfig,
}

impl BundleBuilder {
    pub fn new(config: BundleConfig) -> Self {
        Self { config }
    }

    pub fn build(&self) -> Result<PathBuf> {
        tracing::info!("Building application bundle...");

        // Create output directory
        fs::create_dir_all(&self.config.output_dir)?;

        let bundle_dir = self.config.output_dir.join(format!("nova-studio-{}", self.config.version));
        fs::create_dir_all(&bundle_dir)?;

        // 1. Copy main executable
        self.copy_executable(&bundle_dir)?;

        // 2. Copy Java runtime if needed
        if self.config.include_java_runtime {
            self.copy_java_runtime(&bundle_dir)?;
        }

        // 3. Copy Nova compiler
        if self.config.include_nova_compiler {
            self.copy_nova_compiler(&bundle_dir)?;
        }

        // 4. Copy Nova runtime
        if self.config.include_nova_runtime {
            self.copy_nova_runtime(&bundle_dir)?;
        }

        // 5. Copy LSP server
        if self.config.include_lsp {
            self.copy_lsp(&bundle_dir)?;
        }

        // 6. Copy DAP adapter
        if self.config.include_dap {
            self.copy_dap(&bundle_dir)?;
        }

        // 7. Copy additional files
        self.copy_additional_files(&bundle_dir)?;

        // 8. Create launch scripts
        self.create_launch_scripts(&bundle_dir)?;

        // 9. Create configuration files
        self.create_config_files(&bundle_dir)?;

        // 10. Strip binaries if requested
        if self.config.strip_binaries && self.config.build_type == super::BuildType::Release {
            self.strip_binaries(&bundle_dir)?;
        }

        // 11. UPX compress if requested
        if self.config.upx_compress {
            self.upx_compress(&bundle_dir)?;
        }

        tracing::info!("Bundle created at: {}", bundle_dir.display());
        Ok(bundle_dir)
    }

    fn copy_executable(&self, bundle_dir: &Path) -> Result<()> {
        let target = match self.config.architecture {
            super::Architecture::X86_64 => "x86_64-pc-windows-msvc",
            super::Architecture::Aarch64 => "aarch64-pc-windows-msvc",
            super::Architecture::X86 => "i686-pc-windows-msvc",
        };

        let profile = match self.config.build_type {
            super::BuildType::Debug => "debug",
            super::BuildType::Release => "release",
        };

        let exe_name = format!("{}.exe", self.config.executable_name);
        let src = self.config.project_root
            .join("target")
            .join(target)
            .join(profile)
            .join(&exe_name);

        if !src.exists() {
            anyhow::bail!("Executable not found at: {}", src.display());
        }

        let dest = bundle_dir.join(&exe_name);
        fs::copy(&src, &dest)?;

        tracing::info!("Copied executable: {}", dest.display());
        Ok(())
    }

    fn copy_java_runtime(&self, bundle_dir: &Path) -> Result<()> {
        let jre_dir = bundle_dir.join("jre");
        fs::create_dir_all(&jre_dir)?;

        let java_home = self.config.java_runtime_path.clone()
            .or_else(|| std::env::var("JAVA_HOME").ok().map(PathBuf::from))
            .or_else(|| {
                // Try to find bundled JRE
                let candidates = vec![
                    self.config.project_root.join("jre"),
                    self.config.project_root.join("..").join("jre"),
                    PathBuf::from("C:\\Program Files\\Eclipse Adoptium\\jre-17"),
                    PathBuf::from("C:\\Program Files\\Java\\jre-17"),
                ];
                candidates.into_iter().find(|p| p.exists())
            });

        if let Some(java_home) = java_home {
            if java_home.exists() {
                self.copy_dir(&java_home, &jre_dir)?;
                tracing::info!("Copied Java runtime from: {}", java_home.display());
            } else {
                tracing::warn!("Java runtime not found at: {}", java_home.display());
            }
        } else {
            tracing::warn!("No Java runtime found, skipping");
        }

        Ok(())
    }

    fn copy_nova_compiler(&self, bundle_dir: &Path) -> Result<()> {
        let compiler_dir = bundle_dir.join("compiler");
        fs::create_dir_all(&compiler_dir)?;

        let compiler_jar = self.config.nova_compiler_path.clone()
            .or_else(|| {
                let candidates = vec![
                    self.config.project_root.join("..").join("nova-compiler").join("build").join("libs").join("nova-compiler-all.jar"),
                    self.config.project_root.join("..").join("nova-compiler").join("build").join("libs").join("nova-compiler.jar"),
                ];
                candidates.into_iter().find(|p| p.exists())
            });

        if let Some(ref jar) = compiler_jar {
            if jar.exists() {
                let dest = compiler_dir.join("nova-compiler.jar");
                fs::copy(jar, &dest)?;
                tracing::info!("Copied Nova compiler: {}", dest.display());
            }
        } else {
            tracing::warn!("Nova compiler JAR not found");
        }

        // Copy compiler dependencies
        let deps_dir = compiler_dir.join("lib");
        if let Some(ref jar) = compiler_jar {
            let build_dir = jar.parent().unwrap();
            for entry in WalkDir::new(build_dir) {
                let entry = entry?;
                let path = entry.path();
                if path.extension().map_or(false, |e| e == "jar") && path != jar {
                    let rel = path.strip_prefix(build_dir)?;
                    let dest = deps_dir.join(rel);
                    if let Some(parent) = dest.parent() {
                        fs::create_dir_all(parent)?;
                    }
                    fs::copy(path, dest)?;
                }
            }
        }

        Ok(())
    }

    fn copy_nova_runtime(&self, bundle_dir: &Path) -> Result<()> {
        let runtime_dir = bundle_dir.join("runtime");
        fs::create_dir_all(&runtime_dir)?;

        let runtime_jar = self.config.nova_runtime_path.clone()
            .or_else(|| {
                let candidates = vec![
                    self.config.project_root.join("..").join("nova-runtime").join("build").join("libs").join("nova-runtime-all.jar"),
                    self.config.project_root.join("..").join("nova-runtime").join("build").join("libs").join("nova-runtime.jar"),
                ];
                candidates.into_iter().find(|p| p.exists())
            });

        if let Some(ref jar) = runtime_jar {
            if jar.exists() {
                let dest = runtime_dir.join("nova-runtime.jar");
                fs::copy(jar, &dest)?;
                tracing::info!("Copied Nova runtime: {}", dest.display());
            }
        } else {
            tracing::warn!("Nova runtime JAR not found");
        }

        // Copy runtime dependencies
        let deps_dir = runtime_dir.join("lib");
        if let Some(ref jar) = runtime_jar {
            let build_dir = jar.parent().unwrap();
            for entry in WalkDir::new(build_dir) {
                let entry = entry?;
                let path = entry.path();
                if path.extension().map_or(false, |e| e == "jar") && path != jar {
                    let rel = path.strip_prefix(build_dir)?;
                    let dest = deps_dir.join(rel);
                    if let Some(parent) = dest.parent() {
                        fs::create_dir_all(parent)?;
                    }
                    fs::copy(path, dest)?;
                }
            }
        }

        Ok(())
    }

    fn copy_lsp(&self, bundle_dir: &Path) -> Result<()> {
        let lsp_dir = bundle_dir.join("lsp");
        fs::create_dir_all(&lsp_dir)?;

        let lsp_jar = self.config.lsp_path.clone()
            .or_else(|| {
                let candidates = vec![
                    self.config.project_root.join("..").join("nova-language-server").join("build").join("libs").join("nova-language-server-all.jar"),
                ];
                candidates.into_iter().find(|p| p.exists())
            });

        if let Some(jar) = lsp_jar {
            if jar.exists() {
                let dest = lsp_dir.join("nova-language-server.jar");
                fs::copy(&jar, &dest)?;
                tracing::info!("Copied LSP server: {}", dest.display());
            }
        } else {
            tracing::warn!("LSP server JAR not found");
        }

        Ok(())
    }

    fn copy_dap(&self, bundle_dir: &Path) -> Result<()> {
        let dap_dir = bundle_dir.join("dap");
        fs::create_dir_all(&dap_dir)?;

        let dap_jar = self.config.dap_path.clone()
            .or_else(|| {
                let candidates = vec![
                    self.config.project_root.join("..").join("nova-debug-adapter").join("build").join("libs").join("nova-debug-adapter-all.jar"),
                ];
                candidates.into_iter().find(|p| p.exists())
            });

        if let Some(jar) = dap_jar {
            if jar.exists() {
                let dest = dap_dir.join("nova-debug-adapter.jar");
                fs::copy(&jar, &dest)?;
                tracing::info!("Copied DAP adapter: {}", dest.display());
            }
        } else {
            tracing::warn!("DAP adapter JAR not found");
        }

        Ok(())
    }

    fn copy_additional_files(&self, bundle_dir: &Path) -> Result<()> {
        for (dest, src) in &self.config.additional_files {
            let dest_path = bundle_dir.join(dest);
            if let Some(parent) = dest_path.parent() {
                fs::create_dir_all(parent)?;
            }
            fs::copy(src, dest_path)?;
            tracing::info!("Copied additional file: {} -> {}", src.display(), dest);
        }
        Ok(())
    }

    fn create_launch_scripts(&self, bundle_dir: &Path) -> Result<()> {
        // Windows batch file
        let bat_content = format!(
            r#"@echo off
setlocal

set NOVA_HOME=%~dp0
set NOVA_VERSION={}

if not exist "%NOVA_HOME%jre\bin\java.exe" (
    echo Error: Java runtime not found at %NOVA_HOME%jre
    echo Please install Java 17+ or use the installer version.
    pause
    exit /b 1
)

set JAVA_EXE="%NOVA_HOME%jre\bin\java.exe"

%JAVA_EXE% -version 2>nul
if errorlevel 1 (
    echo Error: Java runtime is invalid
    pause
    exit /b 1
)

%JAVA_EXE% \
    -Dnova.home="%NOVA_HOME%" \
    -Dnova.version={} \
    -Djava.library.path="%NOVA_HOME%" \
    -jar "%NOVA_HOME%{}.exe" %*

endlocal
"#,
            self.config.version,
            self.config.version,
            self.config.executable_name
        );

        let bat_path = bundle_dir.join("nova-studio.bat");
        fs::write(&bat_path, bat_content)?;

        // PowerShell script
        let ps1_content = format!(
            r#"# NOVA Studio Launcher
$NovaHome = Split-Path -Parent $MyInvocation.MyCommand.Definition
$NovaVersion = "{}"

$JavaExe = Join-Path $NovaHome "jre\bin\java.exe"

if (-not (Test-Path $JavaExe)) {{
    Write-Error "Java runtime not found at $JavaExe"
    Write-Host "Please install Java 17+ or use the installer version."
    Read-Host "Press Enter to exit"
    exit 1
}}

& $JavaExe -version 2>$null
if ($LASTEXITCODE -ne 0) {{
    Write-Error "Java runtime is invalid"
    Read-Host "Press Enter to exit"
    exit 1
}}

$Args = @(
    "-Dnova.home=$NovaHome",
    "-Dnova.version=$NovaVersion",
    "-Djava.library.path=$NovaHome",
    "-jar",
    (Join-Path $NovaHome "{}.exe")
) + $args

& $JavaExe $Args
"#,
            self.config.version,
            self.config.executable_name
        );

        let ps1_path = bundle_dir.join("nova-studio.ps1");
        fs::write(&ps1_path, ps1_content)?;

        tracing::info!("Created launch scripts");
        Ok(())
    }

    fn create_config_files(&self, bundle_dir: &Path) -> Result<()> {
        // nova-config.toml
        let config_content = format!(
            r#"# NOVA Studio Configuration
version = "{}"
install_dir = "{{INSTALL_DIR}}"
java_home = "{{NOVA_HOME}}/jre"

[compiler]
enabled = true
jar_path = "{{NOVA_HOME}}/compiler/nova-compiler.jar"
lib_dir = "{{NOVA_HOME}}/compiler/lib"

[runtime]
enabled = true
jar_path = "{{NOVA_HOME}}/runtime/nova-runtime.jar"
lib_dir = "{{NOVA_HOME}}/runtime/lib"

[lsp]
enabled = true
jar_path = "{{NOVA_HOME}}/lsp/nova-language-server.jar"
port = 0

[dap]
enabled = true
jar_path = "{{NOVA_HOME}}/dap/nova-debug-adapter.jar"
port = 4711

[ui]
theme = "dark"
language = "en"
font_size = 14
"#,
            self.config.version
        );

        let config_path = bundle_dir.join("nova-config.toml");
        fs::write(&config_path, config_content)?;

        // README.txt
        let readme_content = format!(
            r#"NOVA Studio v{}
================

A professional IDE for NOVA mod development.

Quick Start:
-----------
1. Run nova-studio.bat (Windows) or nova-studio.ps1 (PowerShell)
2. Or run: java -jar nova-studio.exe

Requirements:
------------
- Java 17 or later (bundled in jre/ directory)
- Windows 10/11 (64-bit)

Directories:
-----------
- compiler/     - NOVA compiler and dependencies
- runtime/      - NOVA runtime and dependencies
- lsp/          - Language Server Protocol server
- dap/          - Debug Adapter Protocol adapter
- config/       - User configuration files
- projects/     - Default projects directory
- logs/         - Application logs

Support:
-------
- Website: https://nova.example.com
- Issues: https://github.com/nova/nova-studio/issues
- Documentation: https://nova.example.com/docs

License: MIT
"#,
            self.config.version
        );

        let readme_path = bundle_dir.join("README.txt");
        fs::write(&readme_path, readme_content)?;

        tracing::info!("Created config files");
        Ok(())
    }

    fn copy_dir(&self, src: &Path, dest: &Path) -> Result<()> {
        for entry in WalkDir::new(src) {
            let entry = entry?;
            let path = entry.path();

            if path.is_file() {
                let relative = path.strip_prefix(src)?;
                let dest_path = dest.join(relative);

                if let Some(parent) = dest_path.parent() {
                    fs::create_dir_all(parent)?;
                }

                fs::copy(path, dest_path)?;
            } else if path.is_dir() {
                let relative = path.strip_prefix(src)?;
                let dest_path = dest.join(relative);
                fs::create_dir_all(dest_path)?;
            }
        }
        Ok(())
    }

    fn strip_binaries(&self, bundle_dir: &Path) -> Result<()> {
        // Try to strip using strip command (if available)
        let strip = Command::new("strip")
            .arg("--version")
            .output();

        if strip.is_ok() {
            for entry in WalkDir::new(bundle_dir) {
                let entry = entry?;
                let path = entry.path();

                if path.is_file() {
                    let ext = path.extension().and_then(|s| s.to_str()).unwrap_or("");
                    if matches!(ext, "exe" | "dll" | "so" | "dylib") {
                        let _ = Command::new("strip")
                            .arg(path)
                            .status();
                    }
                }
            }
        }

        Ok(())
    }

    fn upx_compress(&self, bundle_dir: &Path) -> Result<()> {
        // Try to compress using UPX (if available)
        let upx = Command::new("upx")
            .arg("--version")
            .output();

        if upx.is_ok() {
            for entry in WalkDir::new(bundle_dir) {
                let entry = entry?;
                let path = entry.path();

                if path.is_file() {
                    let ext = path.extension().and_then(|s| s.to_str()).unwrap_or("");
                    if matches!(ext, "exe" | "dll") {
                        let _ = Command::new("upx")
                            .args(["--best", "--lzma"])
                            .arg(path)
                            .status();
                    }
                }
            }
        }

        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use tempfile::TempDir;

    #[test]
    fn test_bundle_config_default() {
        let config = BundleConfig::default();
        assert_eq!(config.executable_name, "nova-studio");
        assert!(config.include_java_runtime);
        assert!(config.include_nova_compiler);
    }
}