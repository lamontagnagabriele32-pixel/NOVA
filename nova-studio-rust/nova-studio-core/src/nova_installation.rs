//! Nova Installation Discovery and Classpath Building
//! Migrated from Tauri implementation during Electron/Tauri removal (2026-11-17)
//! Supports both development (build/classes) and packaged (resources/java/classes) layouts

use std::env;
use std::path::{Path, PathBuf};
use anyhow::Result;
use walkdir::WalkDir;

/// Find Nova installation directory
/// In packaged app: resources/java/classes relative to executable
/// In development: search up from CARGO_MANIFEST_DIR for Nova repo root
pub fn find_nova_installation() -> PathBuf {
    // First, check if we're in a packaged app
    if let Ok(exe_path) = env::current_exe() {
        if let Some(app_dir) = exe_path.parent() {
            let resources_java = app_dir.join("resources").join("java").join("classes");
            if resources_java.join("nova-compiler").exists()
                && resources_java.join("nova-api").exists()
                && resources_java.join("nova-runtime").exists() {
                return app_dir.to_path_buf();
            }
        }
    }

    // Development mode: search up from CARGO_MANIFEST_DIR for the Nova repo root
    let manifest_dir = PathBuf::from(env!("CARGO_MANIFEST_DIR"));
    let mut current = manifest_dir.clone();
    for _ in 0..5 {
        let build_classes = current.join("build").join("classes");
        if build_classes.join("nova-compiler").exists()
            && build_classes.join("nova-api").exists()
            && build_classes.join("nova-runtime").exists() {
            return current;
        }
        if let Some(parent) = current.parent() {
            current = parent.to_path_buf();
        } else {
            break;
        }
    }

    // Fallback: check for NOVA_INSTALLATION_PATH env var
    if let Ok(nova_path) = env::var("NOVA_INSTALLATION_PATH") {
        let path = PathBuf::from(nova_path);
        if path.join("build").join("classes").join("nova-compiler").exists() {
            return path;
        }
    }

    // Final fallback: assume we're in the Nova repo root (4 levels up from nova-studio-core)
    manifest_dir.join("..").join("..").join("..").join("..")
}

/// Build Nova classpath for Java execution
pub fn build_nova_classpath(nova_install: &Path) -> Result<String> {
    let classes_root = if nova_install.join("resources").join("java").join("classes").exists() {
        nova_install.join("resources").join("java").join("classes")
    } else {
        nova_install.join("build").join("classes")
    };

    let mut paths = vec![
        classes_root.join("nova-devtools"),
        classes_root.join("nova-compiler"),
        classes_root.join("nova-api"),
        classes_root.join("testkit"),
        classes_root.join("nova-runtime"),
        classes_root.join("nova-protocol"),
        classes_root.join("nova-launcher"),
        classes_root.join("nova-adapter"),
    ];

    // Add JARs from libs
    let libs_root = if nova_install.join("resources").join("java").join("libs").exists() {
        nova_install.join("resources").join("java").join("libs")
    } else {
        nova_install.join("build").join("libs")
    };

    let lib_jars = [
        "asm-9.7.jar",
        "asm-commons-9.7.jar",
        "asm-analysis-9.7.jar",
        "asm-tree-9.7.jar",
        "asm-util-9.7.jar",
        "gson-2.10.1.jar",
        "javafx.base.jar",
        "javafx.controls.jar",
        "javafx.fxml.jar",
        "javafx.graphics.jar",
        "javafx.media.jar",
        "javafx.web.jar",
    ];

    for jar in lib_jars {
        paths.push(libs_root.join(jar));
    }

    // Filter existing paths and join with platform separator
    let sep = if cfg!(target_os = "windows") { ";" } else { ":" };
    let classpath = paths
        .into_iter()
        .filter(|p| p.exists())
        .map(|p| p.to_string_lossy().to_string())
        .collect::<Vec<_>>()
        .join(sep);

    if classpath.is_empty() {
        Err(anyhow::anyhow!("Nova installation not built. Run scripts/build.sh in the Nova repository root first."))
    } else {
        Ok(classpath)
    }
}

/// Build Nova module path for Java execution
pub fn build_nova_module_path(nova_install: &Path) -> PathBuf {
    if nova_install.join("resources").join("java").join("libs").exists() {
        nova_install.join("resources").join("java").join("libs")
    } else {
        nova_install.join("build").join("libs")
    }
}

/// JavaFX module arguments, but only when the JavaFX jars are actually present.
///
/// The Nova command line tools (dev.nova.devtools.NovaCli) do not use JavaFX,
/// while the legacy JavaFX Studio classes in nova-devtools do. Passing
/// `--add-modules javafx.*` for a module that is not on the module path makes
/// the JVM refuse to start, so the arguments are omitted when the jars are
/// missing.
pub fn javafx_module_args(nova_install: &Path) -> Vec<String> {
    let libs_root = if nova_install.join("resources").join("java").join("libs").exists() {
        nova_install.join("resources").join("java").join("libs")
    } else {
        nova_install.join("build").join("libs")
    };

    if !libs_root.join("javafx.controls.jar").exists() {
        return Vec::new();
    }

    vec![
        "--module-path".to_string(),
        libs_root.to_string_lossy().to_string(),
        "--add-modules".to_string(),
        "javafx.controls,javafx.fxml,javafx.web,javafx.graphics,javafx.media,javafx.base".to_string(),
        "--enable-native-access=javafx.graphics,javafx.web".to_string(),
    ]
}

/// Get native library path
pub fn get_native_lib_path(nova_install: &Path) -> PathBuf {
    if nova_install.join("resources").join("java").join("libs").join("native").exists() {
        nova_install.join("resources").join("java").join("libs").join("native")
    } else {
        nova_install.join("build").join("libs").join("native")
    }
}

/// Detect Java installations on the system
pub async fn detect_java() -> Result<Vec<String>> {
    let mut paths = Vec::new();

    if cfg!(target_os = "windows") {
        // Check JAVA_HOME
        if let Ok(jh) = env::var("JAVA_HOME") {
            let java_exe = PathBuf::from(jh).join("bin").join("java.exe");
            if java_exe.exists() {
                paths.push(java_exe.to_string_lossy().to_string());
            }
        }

        // Check Program Files
        if let Ok(program_files) = env::var("ProgramFiles") {
            for entry in WalkDir::new(format!("{}/Java", program_files))
                .max_depth(3)
                .into_iter()
                .filter_map(|e| e.ok())
            {
                if entry.file_name() == "java.exe" {
                    paths.push(entry.path().to_string_lossy().to_string());
                }
            }
        }

        // Check ProgramFiles(x86)
        if let Ok(program_files_x86) = env::var("ProgramFiles(x86)") {
            for entry in WalkDir::new(format!("{}/Java", program_files_x86))
                .max_depth(3)
                .into_iter()
                .filter_map(|e| e.ok())
            {
                if entry.file_name() == "java.exe" {
                    paths.push(entry.path().to_string_lossy().to_string());
                }
            }
        }
    } else {
        // Unix-like systems
        if let Ok(output) = tokio::process::Command::new("which").arg("java").output().await {
            let path = String::from_utf8_lossy(&output.stdout).trim().to_string();
            if !path.is_empty() {
                paths.push(path);
            }
        }

        if let Ok(jh) = env::var("JAVA_HOME") {
            let java_path = PathBuf::from(jh).join("bin").join("java");
            if java_path.exists() {
                paths.push(java_path.to_string_lossy().to_string());
            }
        }
    }

    // Deduplicate
    paths.sort();
    paths.dedup();

    Ok(paths)
}

/// Get Java version string
pub async fn get_java_version(java_path: &str) -> Result<String> {
    let output = tokio::process::Command::new(java_path)
        .arg("-version")
        .output()
        .await?;

    let stderr = String::from_utf8_lossy(&output.stderr);
    Ok(stderr.lines().next().unwrap_or("Unknown").to_string())
}