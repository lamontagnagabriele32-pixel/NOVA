//! NSIS Installer for NOVA Studio

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::fs;
use std::process::Command;
use anyhow::{Result, Context};
use serde::{Deserialize, Serialize};
use walkdir::WalkDir;

/// NSIS script generator
pub struct NsiScript {
    config: InstallerConfig,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct InstallerConfig {
    pub version: String,
    pub architecture: super::Architecture,
    pub bundle_path: PathBuf,
    pub output_dir: PathBuf,
    pub product_name: String,
    pub product_version: String,
    pub publisher: String,
    pub publisher_url: String,
    pub support_url: String,
    pub updates_url: String,
    pub install_dir: String,
    pub license_file: Option<PathBuf>,
    pub icon_file: Option<PathBuf>,
    pub header_image: Option<PathBuf>,
    pub wizard_image: Option<PathBuf>,
    pub create_desktop_shortcut: bool,
    pub create_start_menu_shortcut: bool,
    pub create_quick_launch_shortcut: bool,
    pub run_after_install: bool,
    pub sign_installer: bool,
    pub certificate_path: Option<PathBuf>,
    pub timestamp_server: Option<String>,
    pub additional_files: HashMap<String, PathBuf>,
    pub registry_keys: Vec<RegistryKey>,
    pub uninstall_registry: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct RegistryKey {
    pub root: String,
    pub key: String,
    pub name: String,
    pub value: String,
    pub type_: RegistryValueType,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RegistryValueType {
    String,
    Dword,
    Qword,
    Binary,
    ExpandString,
    MultiString,
}

impl Default for InstallerConfig {
    fn default() -> Self {
        Self {
            version: "0.1.0".to_string(),
            architecture: super::Architecture::X86_64,
            bundle_path: PathBuf::new(),
            output_dir: PathBuf::from("dist/installer"),
            product_name: "NOVA Studio".to_string(),
            product_version: "0.1.0".to_string(),
            publisher: "NOVA Team".to_string(),
            publisher_url: "https://nova.example.com".to_string(),
            support_url: "https://github.com/nova/nova-studio/issues".to_string(),
            updates_url: "https://github.com/nova/nova-studio/releases".to_string(),
            install_dir: "$PROGRAMFILES64\\NOVA Studio".to_string(),
            license_file: None,
            icon_file: None,
            header_image: None,
            wizard_image: None,
            create_desktop_shortcut: true,
            create_start_menu_shortcut: true,
            create_quick_launch_shortcut: false,
            run_after_install: false,
            sign_installer: false,
            certificate_path: None,
            timestamp_server: None,
            additional_files: HashMap::new(),
            registry_keys: Vec::new(),
            uninstall_registry: true,
        }
    }
}

impl NsiScript {
    pub fn new(config: InstallerConfig) -> Self {
        Self { config }
    }

    pub fn generate(&self) -> String {
        let arch_suffix = match self.config.architecture {
            super::Architecture::X86_64 => "64",
            super::Architecture::Aarch64 => "arm64",
            super::Architecture::X86 => "32",
        };

        let mut script = String::new();

        // Header
        script.push_str(&self.generate_header(arch_suffix));
        script.push_str("\n");

        // Pages
        script.push_str(&self.generate_pages());
        script.push_str("\n");

        // Sections
        script.push_str(&self.generate_sections());
        script.push_str("\n");

        // Functions
        script.push_str(&self.generate_functions());
        script.push_str("\n");

        // Uninstaller
        script.push_str(&self.generate_uninstaller());

        script
    }

    fn generate_header(&self, arch_suffix: &str) -> String {
        let mut out = String::new();

        out.push_str(&format!("; NOVA Studio Installer Script\n"));
        out.push_str(&format!("; Generated automatically - do not edit manually\n\n"));

        out.push_str(&format!("!define PRODUCT_NAME \"{}\"\n", self.config.product_name));
        out.push_str(&format!("!define PRODUCT_VERSION \"{}\"\n", self.config.product_version));
        out.push_str(&format!("!define PRODUCT_PUBLISHER \"{}\"\n", self.config.publisher));
        out.push_str(&format!("!define PRODUCT_WEB_SITE \"{}\"\n", self.config.publisher_url));
        out.push_str(r#"!define PRODUCT_DIR_REGKEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\${PRODUCT_NAME}""#);
        out.push_str("\n");
        out.push_str(r#"!define PRODUCT_UNINST_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\${PRODUCT_NAME}""#);
        out.push_str("\n");
        out.push_str(&format!("!define PRODUCT_UNINST_ROOT_KEY \"HKLM\"\n\n"));

        out.push_str(&format!("Name \"${{PRODUCT_NAME}} $${{PRODUCT_VERSION}}\"\n"));
        out.push_str(&format!("OutFile \"{}\\nova-studio-{}-windows-{}-setup.exe\"\n",
            self.config.output_dir.display(), self.config.version, arch_suffix));
        out.push_str(&format!("InstallDir \"{}\"\n", self.config.install_dir));
        out.push_str(&format!("InstallDirRegKey HKLM \"${{PRODUCT_DIR_REGKEY}}\" \"\"\n\n"));

        if let Some(icon) = &self.config.icon_file {
            out.push_str(&format!("Icon \"{}\"\n", icon.display()));
        }

        if let Some(header) = &self.config.header_image {
            out.push_str(&format!("InstallerHeaderImage \"{}\"\n", header.display()));
        }

        if let Some(wizard) = &self.config.wizard_image {
            out.push_str(&format!("WizardImageFile \"{}\"\n", wizard.display()));
        }

        out.push_str("RequestExecutionLevel admin\n");
        out.push_str("ShowInstDetails show\n");
        out.push_str("ShowUninstDetails show\n\n");

        out.push_str("!include \"MUI2.nsh\"\n\n");

        // MUI Settings
        out.push_str("!define MUI_ABORTWARNING\n");
        out.push_str("!define MUI_ICON \"${NSISDIR}\\Contrib\\Graphics\\Icons\\modern-install.ico\"\n");
        out.push_str("!define MUI_UNICON \"${NSISDIR}\\Contrib\\Graphics\\Icons\\modern-uninstall.ico\"\n\n");

        out
    }

    fn generate_pages(&self) -> String {
        let mut out = String::new();

        out.push_str("; Pages\n");
        out.push_str("!insertmacro MUI_PAGE_WELCOME\n");

        if let Some(license) = &self.config.license_file {
            out.push_str(&format!("!insertmacro MUI_PAGE_LICENSE \"{}\"\n", license.display()));
        } else {
            out.push_str("; !insertmacro MUI_PAGE_LICENSE\n");
        }

        out.push_str("!insertmacro MUI_PAGE_DIRECTORY\n");
        out.push_str("!insertmacro MUI_PAGE_INSTFILES\n");

        if self.config.run_after_install {
            out.push_str("!insertmacro MUI_PAGE_FINISH\n");
        }

        out.push_str("\n!insertmacro MUI_UNPAGE_WELCOME\n");
        out.push_str("!insertmacro MUI_UNPAGE_CONFIRM\n");
        out.push_str("!insertmacro MUI_UNPAGE_INSTFILES\n");
        out.push_str("!insertmacro MUI_UNPAGE_FINISH\n\n");

        out.push_str("!insertmacro MUI_LANGUAGE \"English\"\n\n");

        out
    }

    fn generate_sections(&self) -> String {
        let mut out = String::new();

        out.push_str("; Main Section\n");
        out.push_str("Section \"Main\" SecMain\n");
        out.push_str("    SetOutPath \"$INSTDIR\"\n");
        out.push_str("    File /r \"${BUNDLE_PATH}\\*.*\"\n\n");

        // Shortcuts
        if self.config.create_start_menu_shortcut {
            out.push_str("    CreateDirectory \"$SMPROGRAMS\\${PRODUCT_NAME}\"\n");
            out.push_str("    CreateShortCut \"$SMPROGRAMS\\${PRODUCT_NAME}\\${PRODUCT_NAME}.lnk\" \"$INSTDIR\\nova-studio.exe\"\n");
            out.push_str("    CreateShortCut \"$SMPROGRAMS\\${PRODUCT_NAME}\\Uninstall.lnk\" \"$INSTDIR\\uninstall.exe\"\n");
            out.push_str("    CreateShortCut \"$SMPROGRAMS\\${PRODUCT_NAME}\\Website.lk\" \"${PRODUCT_WEB_SITE}\"\n\n");
        }

        if self.config.create_desktop_shortcut {
            out.push_str("    CreateShortCut \"$DESKTOP\\${PRODUCT_NAME}.lnk\" \"$INSTDIR\\nova-studio.exe\"\n\n");
        }

        if self.config.create_quick_launch_shortcut {
            out.push_str("    CreateShortCut \"$QUICKLAUNCH\\${PRODUCT_NAME}.lnk\" \"$INSTDIR\\nova-studio.exe\"\n\n");
        }

        // Registry for uninstall
        if self.config.uninstall_registry {
            out.push_str(&self.generate_uninstall_registry());
        }

        // Additional registry keys
        for reg in &self.config.registry_keys {
            out.push_str(&self.generate_registry_write(reg));
        }

        out.push_str("SectionEnd\n\n");

        // Additional files
        for (dest, src) in &self.config.additional_files {
            out.push_str(&format!("Section \"{}\" Sec{}\n", dest, dest.replace("\\", "_").replace(".", "_")));
            out.push_str(&format!("    SetOutPath \"$INSTDIR\\{}\"\n", Path::new(dest).parent().unwrap().display()));
            out.push_str(&format!("    File \"{}\"\n", src.display()));
            out.push_str("SectionEnd\n\n");
        }

        out
    }

    fn generate_uninstall_registry(&self) -> String {
        format!(
            "    WriteRegStr ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"DisplayName\" \"${{PRODUCT_NAME}} ${{PRODUCT_VERSION}}\"\n\
            WriteRegStr ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"UninstallString\" \"$INSTDIR\\uninstall.exe\"\n\
            WriteRegStr ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"QuietUninstallString\" \"$INSTDIR\\uninstall.exe /S\"\n\
            WriteRegStr ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"Publisher\" \"${{PRODUCT_PUBLISHER}}\"\n\
            WriteRegStr ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"URLInfoAbout\" \"${{PRODUCT_WEB_SITE}}\"\n\
            WriteRegStr ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"URLUpdateInfo\" \"{}\"\n\
            WriteRegDWORD ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"VersionMajor\" {}\n\
            WriteRegDWORD ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"VersionMinor\" {}\n\
            WriteRegStr ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"InstallLocation\" \"$INSTDIR\"\n\
            WriteRegStr ${{PRODUCT_UNINST_ROOT_KEY}} \"${{PRODUCT_UNINST_KEY}}\" \"DisplayIcon\" \"$INSTDIR\\nova-studio.exe\"\n",
            self.config.updates_url,
            self.config.version.split('.').next().unwrap_or("0"),
            self.config.version.split('.').nth(1).unwrap_or("0")
        )
    }

    fn generate_registry_write(&self, reg: &RegistryKey) -> String {
        let value_type = match reg.type_ {
            RegistryValueType::String => "REG_SZ",
            RegistryValueType::Dword => "REG_DWORD",
            RegistryValueType::Qword => "REG_QWORD",
            RegistryValueType::Binary => "REG_BINARY",
            RegistryValueType::ExpandString => "REG_EXPAND_SZ",
            RegistryValueType::MultiString => "REG_MULTI_SZ",
        };

        format!("    WriteReg{} ${{PRODUCT_UNINST_ROOT_KEY}} \"{}\" \"{}\" \"{}\"\n",
            value_type, reg.key, reg.name, reg.value)
    }

    fn generate_functions(&self) -> String {
        let mut out = String::new();

        out.push_str("; Functions\n");
        out.push_str("Function .onInit\n");
        out.push_str("    ; Check for existing installation\n");
        out.push_str("    StrCpy $R0 0\n");
        out.push_str("    ReadRegStr $R0 HKLM \"${PRODUCT_UNINST_KEY}\" \"UninstallString\"\n");
        out.push_str("    StrCmp $R0 \"\" 0 +2\n");
        out.push_str("    MessageBox MB_OK|MB_ICONEXCLAMATION \"${PRODUCT_NAME} is already installed. Please uninstall first.\"\n");
        out.push_str("    Abort\n");
        out.push_str("FunctionEnd\n\n");

        out.push_str("Function .onInstSuccess\n");
        out.push_str("    ; Hide the \"Run\" checkbox if not configured\n");
        if !self.config.run_after_install {
            out.push_str("    HideWindow $MUI_RUN_CHECKBOX\n");
        }
        out.push_str("FunctionEnd\n\n");

        out
    }

    fn generate_uninstaller(&self) -> String {
        let mut out = String::new();

        out.push_str("; Uninstaller\n");
        out.push_str("Section \"Uninstall\"\n");
        out.push_str("    ; Remove shortcuts\n");
        out.push_str("    Delete \"$SMPROGRAMS\\${PRODUCT_NAME}\\*.*\"\n");
        out.push_str("    RMDir \"$SMPROGRAMS\\${PRODUCT_NAME}\"\n");
        out.push_str("    Delete \"$DESKTOP\\${PRODUCT_NAME}.lnk\"\n");
        out.push_str("    Delete \"$QUICKLAUNCH\\${PRODUCT_NAME}.lnk\"\n\n");

        out.push_str("    ; Remove installation directory\n");
        out.push_str("    RMDir /r \"$INSTDIR\"\n\n");

        out.push_str("    ; Remove registry keys\n");
        out.push_str("    DeleteRegKey /ifempty HKLM \"${PRODUCT_UNINST_KEY}\"\n");
        out.push_str("    DeleteRegKey /ifempty HKCU \"Software\\${PRODUCT_NAME}\"\n\n");

        out.push_str("SectionEnd\n\n");

        out.push_str("Function un.onUninstSuccess\n");
        out.push_str("    ; Clean up\n");
        out.push_str("    RMDir /r \"$INSTDIR\"\n");
        out.push_str("FunctionEnd\n");

        out
    }

    pub fn write_to_file(&self, path: &Path) -> Result<()> {
        let script = self.generate();
        fs::write(path, script)?;
        Ok(())
    }
}

/// Installer builder
pub struct InstallerBuilder {
    config: InstallerConfig,
}

impl InstallerBuilder {
    pub fn new(config: InstallerConfig) -> Self {
        Self { config }
    }

    pub fn build(&self) -> Result<PathBuf> {
        // Create output directory
        fs::create_dir_all(&self.config.output_dir)?;

        // Generate NSIS script
        let script = NsiScript::new(self.config.clone());
        let script_path = self.config.output_dir.join("installer.nsi");
        script.write_to_file(&script_path)?;

        // Copy bundle files to a staging directory for NSIS
        let staging_dir = self.config.output_dir.join("staging");
        fs::create_dir_all(&staging_dir)?;
        self.copy_bundle_to_staging(&staging_dir)?;

        // Run NSIS compiler
        self.compile_nsi(&script_path, &staging_dir)?;

        // Find output installer
        let arch_suffix = match self.config.architecture {
            super::Architecture::X86_64 => "64",
            super::Architecture::Aarch64 => "arm64",
            super::Architecture::X86 => "32",
        };

        let installer_path = self.config.output_dir.join(format!(
            "nova-studio-{}-windows-{}-setup.exe",
            self.config.version, arch_suffix
        ));

        if !installer_path.exists() {
            anyhow::bail!("Installer not found at expected path: {}", installer_path.display());
        }

        // Sign installer if configured
        if self.config.sign_installer {
            self.sign_installer(&installer_path)?;
        }

        // Cleanup staging
        fs::remove_dir_all(&staging_dir).ok();

        Ok(installer_path)
    }

    fn copy_bundle_to_staging(&self, staging_dir: &Path) -> Result<()> {
        for entry in WalkDir::new(&self.config.bundle_path) {
            let entry = entry?;
            let path = entry.path();

            if path.is_file() {
                let relative = path.strip_prefix(&self.config.bundle_path)?;
                let dest = staging_dir.join(relative);

                if let Some(parent) = dest.parent() {
                    fs::create_dir_all(parent)?;
                }

                fs::copy(path, dest)?;
            }
        }
        Ok(())
    }

    fn compile_nsi(&self, script_path: &Path, staging_dir: &Path) -> Result<()> {
        // Find NSIS compiler
        let makensis = self.find_makensis()?;

        let status = Command::new(makensis)
            .args([
                "/D", &format!("BUNDLE_PATH={}", staging_dir.display()),
                "/D", &format!("VERSION={}", self.config.version),
                script_path.to_str().unwrap(),
            ])
            .status()
            .context("Failed to execute makensis")?;

        if !status.success() {
            anyhow::bail!("NSIS compilation failed");
        }

        Ok(())
    }

    fn find_makensis(&self) -> Result<PathBuf> {
        // Check common locations
        let possible_paths = vec![
            PathBuf::from("C:\\Program Files (x86)\\NSIS\\makensis.exe"),
            PathBuf::from("C:\\Program Files\\NSIS\\makensis.exe"),
            PathBuf::from("C:\\NSIS\\makensis.exe"),
        ];

        for path in possible_paths {
            if path.exists() {
                return Ok(path);
            }
        }

        // Try PATH
        if let Ok(output) = Command::new("where").arg("makensis").output() {
            let path = String::from_utf8_lossy(&output.stdout).trim().to_string();
            if !path.is_empty() {
                return Ok(PathBuf::from(path.lines().next().unwrap()));
            }
        }

        anyhow::bail!("NSIS compiler (makensis) not found. Please install NSIS.");
    }

    fn sign_installer(&self, installer_path: &Path) -> Result<()> {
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

            args.push(installer_path.to_str().unwrap());

            let status = Command::new("signtool")
                .args(&args)
                .status()
                .context("Failed to execute signtool")?;

            if !status.success() {
                anyhow::bail!("Installer signing failed");
            }
        }

        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::Architecture;
    use tempfile::TempDir;

    #[test]
    fn test_nsi_script_generation() {
        let temp = TempDir::new().unwrap();
        let config = InstallerConfig {
            version: "1.0.0".to_string(),
            architecture: Architecture::X86_64,
            bundle_path: temp.path().join("bundle"),
            output_dir: temp.path().join("output"),
            ..Default::default()
        };

        let script = NsiScript::new(config);
        let generated = script.generate();

        assert!(generated.contains("NOVA Studio"));
        assert!(generated.contains("1.0.0"));
        assert!(generated.contains("MUI2.nsh"));
        assert!(generated.contains("Section \"Main\""));
        assert!(generated.contains("uninstall"));
    }

    #[test]
    fn test_installer_config_default() {
        let config = InstallerConfig::default();
        assert_eq!(config.product_name, "NOVA Studio");
        assert!(config.create_desktop_shortcut);
        assert!(config.create_start_menu_shortcut);
    }
}