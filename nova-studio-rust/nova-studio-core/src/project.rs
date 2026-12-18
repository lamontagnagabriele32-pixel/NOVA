//! Project management for NOVA Studio

use std::path::{Path, PathBuf};
use std::fs;
use anyhow::Result;
use serde_json::Value;
use crate::types::{NovaProject, CompilerError as TypesCompilerError, CompilerOutput, CompilerWarning, NovaSettings, ProjectStructureValidation, StructureIssue, ValidationResult, ValidationProblem, ReloadResult, WatchResult, DoctorResult, InspectResult, TestResult};
use crate::error::{NovaError, NovaResult};
use crate::nova_installation::*;
use tokio::process::Command;

pub struct ProjectManager;

impl ProjectManager {
    /// Create a new NOVA project from template
    pub async fn create_project(
        name: String,
        project_id: String,
        template: String,
        location: String,
    ) -> Result<NovaProject> {
        let project_path = Path::new(&location).join(&project_id);
        fs::create_dir_all(&project_path)?;

        // Create project structure based on template
        create_project_structure(&project_path, &template, &name, &project_id).await?;

        let project = NovaProject::new(name, project_path.to_string_lossy().to_string(), template);

        Ok(project)
    }

    /// Open an existing project
    pub async fn open_project(path: String) -> Result<NovaProject> {
        let project_path = Path::new(&path);
        if !project_path.exists() {
            return Err(NovaError::project_not_found(&path).into());
        }

        let project_id = project_path
            .file_name()
            .and_then(|n| n.to_str())
            .unwrap_or("unknown")
            .to_string();

        let project = NovaProject {
            id: project_id.clone(),
            name: project_id.clone(),
            path: path.clone(),
            template: "existing".to_string(),
            created_at: std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).unwrap().as_secs(),
            modified_at: std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).unwrap().as_secs(),
            minecraft_version: "1.20.1".to_string(),
            nova_version: "0.1.0".to_string(),
        };

        Ok(project)
    }

    /// Validate project structure
    pub async fn validate_project_structure(project_path: String) -> Result<ProjectStructureValidation> {
        let path = Path::new(&project_path);
        if !path.exists() {
            return Err(NovaError::project_not_found(&project_path).into());
        }

        let mut issues = Vec::new();

        // Check for nova.mod.json
        let manifest_path = path.join("nova.mod.json");
        if !manifest_path.exists() {
            issues.push(StructureIssue {
                code: "MISSING_MANIFEST".to_string(),
                message: "nova.mod.json not found".to_string(),
                severity: "error".to_string(),
            });
        }

        // Check for src directory
        let src_path = path.join("src");
        if !src_path.exists() {
            issues.push(StructureIssue {
                code: "MISSING_SRC".to_string(),
                message: "src/ directory not found".to_string(),
                severity: "warning".to_string(),
            });
        }

        // Check for main.nova
        let main_nova = path.join("src").join("main.nova");
        if !main_nova.exists() {
            issues.push(StructureIssue {
                code: "MISSING_MAIN".to_string(),
                message: "src/main.nova not found".to_string(),
                severity: "warning".to_string(),
            });
        }

        Ok(ProjectStructureValidation {
            valid: issues.iter().all(|i| i.severity != "error"),
            issues,
        })
    }

    /// Compile a project using NovaCli
    pub async fn compile_project(project_id: String, project_path: String) -> Result<CompilerOutput> {
        let start = std::time::Instant::now();

        let nova_install = find_nova_installation();
        let class_path = build_nova_classpath(&nova_install)?;

        let mut args = nova_cli_jvm_args(&nova_install, &class_path, "dev.nova.devtools.NovaCli");
        args.push("build".to_string());
        args.push(project_path.clone());

        let output = Command::new("java")
            .args(&args)
            .current_dir(&project_path)
            .output()
            .await?;

        let duration = start.elapsed().as_millis() as u64;

        let success = output.status.success();
        let stdout = String::from_utf8_lossy(&output.stdout).to_string();
        let stderr = String::from_utf8_lossy(&output.stderr).to_string();

        let mut errors = Vec::new();
        let mut warnings = Vec::new();

        if !success {
            let error_regex = regex::Regex::new(r"^(.+?):(\d+):(\d+):\s+(error|warning):\s+(.+)$").unwrap();
            for line in stdout.lines().chain(stderr.lines()) {
                if let Some(captures) = error_regex.captures(line) {
                    errors.push(TypesCompilerError {
                        file: captures.get(1).map(|m| m.as_str().to_string()).unwrap_or_default(),
                        line: captures.get(2).map(|m| m.as_str().parse().unwrap_or(0)).unwrap_or(0),
                        column: captures.get(3).map(|m| m.as_str().parse().unwrap_or(0)).unwrap_or(0),
                        message: captures.get(5).map(|m| m.as_str().to_string()).unwrap_or_default(),
                        severity: captures.get(4).map(|m| m.as_str().to_string()).unwrap_or_default(),
                    });
                }
            }
            if errors.is_empty() {
                errors.push(TypesCompilerError {
                    file: "build".to_string(),
                    line: 0,
                    column: 0,
                    message: stderr.clone(),
                    severity: "error".to_string(),
                });
            }
        }

        Ok(CompilerOutput {
            success,
            output: stdout,
            errors,
            warnings,
            duration_ms: duration,
        })
    }

    /// Run a project (launch Minecraft with the mod)
    pub async fn run_project(
        project_id: String,
        project_path: String,
        settings: &NovaSettings,
    ) -> Result<String> {
        let java_path = if settings.java_path.is_empty() {
            "java".to_string()
        } else {
            settings.java_path.clone()
        };

        let memory = &settings.memory_allocation;

        // Check if Java executable exists
        if java_path != "java" && !Path::new(&java_path).exists() {
            return Err(NovaError::java_not_found(&java_path).into());
        }

        let nova_install = find_nova_installation();
        let class_path = build_nova_classpath(&nova_install)?;

        let mut args = vec![format!("-Xmx{}", memory), format!("-Xms{}", memory)];
        args.extend(nova_cli_jvm_args(
            &nova_install,
            &class_path,
            "dev.nova.devtools.LaunchCommand",
        ));
        args.push("launch".to_string());
        args.push("--mod".to_string());
        args.push(project_path.clone());
        args.push("--java".to_string());
        args.push(java_path.clone());

        let handle = Command::new(&java_path)
            .args(&args)
            .current_dir(&nova_install)
            .env("NOVA_STUDIO_RUN", "1")
            .env("NOVA_PROJECT_PATH", &project_path)
            .spawn()?;

        Ok(format!("Launched Minecraft with PID: {}", handle.id().unwrap_or(0)))
    }

    /// Validate a project using NovaCli
    ///
    /// `nova validate` takes the project directories to validate and resolves
    /// the dependencies between them; it has no `--include-deps` flag, so
    /// `include_dependencies` is accepted for API compatibility and does not
    /// change the command line.
    pub async fn validate_project(
        project_id: String,
        project_path: String,
        _include_dependencies: bool,
    ) -> Result<ValidationResult> {
        let nova_install = find_nova_installation();
        let class_path = build_nova_classpath(&nova_install)?;

        let mut args = nova_cli_jvm_args(&nova_install, &class_path, "dev.nova.devtools.NovaCli");
        args.push("validate".to_string());
        args.push(project_path.clone());

        let output = Command::new("java")
            .args(&args)
            .current_dir(&project_path)
            .output()
            .await?;

        let stdout = String::from_utf8_lossy(&output.stdout).to_string();
        let stderr = String::from_utf8_lossy(&output.stderr).to_string();

        let mut problems = Vec::new();
        let mut load_order = String::new();

        for line in stdout.lines() {
            if let Some(captures) = regex::Regex::new(r"^(\w+):\s+(.+)$").unwrap().captures(line) {
                problems.push(ValidationProblem {
                    code: captures.get(1).map(|m| m.as_str()).unwrap_or("").to_string(),
                    message: captures.get(2).map(|m| m.as_str()).unwrap_or("").to_string(),
                });
            }
            if line.contains("load order:") {
                load_order = line.split("load order:").nth(1).unwrap_or("").trim().to_string();
            }
        }

        Ok(ValidationResult {
            valid: output.status.success() && problems.is_empty(),
            problems,
            load_order,
        })
    }

    /// Reload a project (hot reload)
    ///
    /// `nova reload <dir>` compiles the project and sends the patch to the
    /// client that owns the project. It takes no timeout argument: the CLI
    /// applies its own 15 s timeout internally, so `timeout_ms` is accepted
    /// for API compatibility and does not change the command line.
    pub async fn reload_project(
        project_id: String,
        project_path: String,
        _timeout_ms: u64,
    ) -> Result<ReloadResult> {
        let nova_install = find_nova_installation();
        let class_path = build_nova_classpath(&nova_install)?;

        let mut args = nova_cli_jvm_args(&nova_install, &class_path, "dev.nova.devtools.NovaCli");
        args.push("reload".to_string());
        args.push(project_path.clone());

        let output = Command::new("java")
            .args(&args)
            .current_dir(&project_path)
            .output()
            .await?;

        let stdout = String::from_utf8_lossy(&output.stdout).to_string();
        let stderr = String::from_utf8_lossy(&output.stderr).to_string();

        let applied = stdout.contains("RELOAD APPLIED") || stdout.contains("RELOAD SENT");
        let restart_required = stdout.contains("RESTART_REQUIRED");
        let message = if stdout.trim().is_empty() { stderr } else { stdout.trim().to_string() };

        Ok(ReloadResult {
            success: output.status.success(),
            applied,
            restart_required,
            message,
        })
    }

    /// Watch a project for changes
    pub async fn watch_project(
        project_id: String,
        project_path: String,
        max_reloads: u32,
    ) -> Result<WatchResult> {
        let nova_install = find_nova_installation();
        let class_path = build_nova_classpath(&nova_install)?;
        let max_reloads_str = max_reloads.to_string();

        let mut args = nova_cli_jvm_args(&nova_install, &class_path, "dev.nova.devtools.NovaCli");
        args.push("watch".to_string());
        args.push(project_path.clone());
        args.push(max_reloads_str);

        let handle = Command::new("java")
            .args(&args)
            .current_dir(&project_path)
            .spawn()?;

        Ok(WatchResult {
            process_id: handle.id().unwrap_or(0),
            watching: true,
        })
    }

    /// Run doctor command
    pub async fn doctor(network: bool) -> Result<DoctorResult> {
        let nova_install = find_nova_installation();
        let class_path = build_nova_classpath(&nova_install)?;

        let mut args = nova_cli_jvm_args(&nova_install, &class_path, "dev.nova.devtools.NovaCli");
        args.push("doctor".to_string());

        if network {
            args.push("--net".to_string());
        }

        let output = Command::new("java")
            .args(&args)
            .current_dir(&nova_install)
            .output()
            .await?;

        let stdout = String::from_utf8_lossy(&output.stdout).to_string();
        let stderr = String::from_utf8_lossy(&output.stderr).to_string();

        Ok(DoctorResult {
            success: output.status.success(),
            output: stdout,
            errors: stderr,
        })
    }

    /// Run inspect command
    pub async fn inspect(
        mc_version: Option<String>,
        root_path: Option<String>,
        version_json_path: Option<String>,
    ) -> Result<InspectResult> {
        let nova_install = find_nova_installation();
        let class_path = build_nova_classpath(&nova_install)?;

        let mut args = nova_cli_jvm_args(&nova_install, &class_path, "dev.nova.devtools.NovaCli");
        args.push("inspect".to_string());

        if let Some(v) = mc_version {
            args.push("--mc".to_string());
            args.push(v);
        }
        if let Some(r) = root_path {
            args.push("--root".to_string());
            args.push(r);
        }
        if let Some(v) = version_json_path {
            args.push("--version-json".to_string());
            args.push(v);
        }

        let output = Command::new("java")
            .args(&args)
            .current_dir(&nova_install)
            .output()
            .await?;

        let stdout = String::from_utf8_lossy(&output.stdout).to_string();
        let stderr = String::from_utf8_lossy(&output.stderr).to_string();

        let mut fails = 0;
        for line in stdout.lines() {
            if line.starts_with("FAIL") {
                fails += 1;
            }
        }

        Ok(InspectResult {
            success: output.status.success() && fails == 0,
            fails,
            output: stdout,
            errors: stderr,
        })
    }

    /// Compile-check a project using NovaCli.
    ///
    /// The Nova CLI has no `test` command: there is no Nova test framework in
    /// 0.1. The closest real check is `nova check <file>`, which compiles one
    /// .nova file and prints the diagnostics, so that is what this runs.
    ///
    /// Without a filter the manifest's `main` file is checked. With a filter
    /// every .nova file under the project whose name contains the filter is
    /// checked instead.
    pub async fn test_project(
        project_id: String,
        project_path: String,
        test_filter: Option<String>,
    ) -> Result<TestResult> {
        let nova_install = find_nova_installation();
        let class_path = build_nova_classpath(&nova_install)?;

        let files: Vec<PathBuf> = match &test_filter {
            Some(filter) if !filter.is_empty() => {
                let mut found = Vec::new();
                collect_nova_files(&Path::new(&project_path), &mut found);
                found
                    .into_iter()
                    .filter(|p| p.to_string_lossy().contains(filter.as_str()))
                    .collect()
            }
            _ => match resolve_main_nova(&Path::new(&project_path)) {
                Some(p) => vec![p],
                None => vec![Path::new(&project_path).join("src").join("main.nova")],
            },
        };

        let start = std::time::Instant::now();
        let mut stdout_all = String::new();
        let mut stderr_all = String::new();
        let mut passed = 0u32;
        let mut failed = 0u32;

        for file in &files {
            let mut args = nova_cli_jvm_args(&nova_install, &class_path, "dev.nova.devtools.NovaCli");
            args.push("check".to_string());
            args.push(file.to_string_lossy().to_string());

            let output = Command::new("java")
                .args(&args)
                .current_dir(&project_path)
                .output()
                .await?;

            let out = String::from_utf8_lossy(&output.stdout).to_string();
            let err = String::from_utf8_lossy(&output.stderr).to_string();
            stdout_all.push_str(&out);
            stderr_all.push_str(&err);

            if output.status.success() {
                passed += 1;
            } else {
                failed += 1;
            }
        }

        let duration = start.elapsed().as_millis() as u64;

        Ok(TestResult {
            success: failed == 0 && !files.is_empty(),
            passed,
            failed,
            skipped: 0,
            duration_ms: duration,
            output: stdout_all,
            errors: stderr_all,
        })
    }
}

/// JVM arguments used to run the Nova command line tools.
fn nova_cli_jvm_args(nova_install: &Path, class_path: &str, main_class: &str) -> Vec<String> {
    let lib_native = get_native_lib_path(nova_install);
    let mut args = vec![format!("-Djava.library.path={}", lib_native.display())];
    args.extend(javafx_module_args(nova_install));
    args.push("-cp".to_string());
    args.push(class_path.to_string());
    args.push(main_class.to_string());
    args
}

/// Read the `main` file of a project's nova.mod.json, if it can be resolved.
fn resolve_main_nova(project_dir: &Path) -> Option<PathBuf> {
    let manifest = project_dir.join("nova.mod.json");
    let text = fs::read_to_string(&manifest).ok()?;
    let value: Value = serde_json::from_str(&text).ok()?;
    let main = value.get("main")?.as_str()?;
    let resolved = project_dir.join(main);
    if resolved.is_file() { Some(resolved) } else { None }
}

/// Collect every .nova file below `dir`.
fn collect_nova_files(dir: &Path, out: &mut Vec<PathBuf>) {
    let entries = match fs::read_dir(dir) {
        Ok(e) => e,
        Err(_) => return,
    };
    for entry in entries.flatten() {
        let path = entry.path();
        if path.is_dir() {
            collect_nova_files(&path, out);
        } else if path.extension().map(|e| e == "nova").unwrap_or(false) {
            out.push(path);
        }
    }
}

async fn create_project_structure(
    project_path: &Path,
    template: &str,
    project_name: &str,
    project_id: &str,
) -> Result<()> {
    let dirs = vec![
        "src",
        "resources/assets",
        "resources/data",
        "build",
    ];

    for dir in dirs {
        fs::create_dir_all(project_path.join(dir))?;
    }

    // The manifest id has to match the mod id inside the .nova file and obey
    // the Nova id rules ([a-z][a-z0-9_]{1,63}); the folder name the user typed
    // ("My Mod", "my-mod", "2024_mod") usually does not.
    let mod_id = sanitize_mod_id(project_id);
    let display_name = if project_name.trim().is_empty() {
        mod_id.clone()
    } else {
        project_name.trim().to_string()
    };

    // nova.mod.json is validated strictly by dev.nova.api.ModManifest: only
    // these six keys are allowed and one of 'main'/'entrypoint' is required.
    let manifest = serde_json::json!({
        "id": mod_id,
        "version": "1.0.0",
        "novaVersion": "0.1.0",
        "main": "src/main.nova",
        "dependencies": []
    });

    fs::write(
        project_path.join("nova.mod.json"),
        serde_json::to_string_pretty(&manifest)?,
    )?;

    // Create main.nova based on template
    let main_nova = match template {
        "item" => include_str!("../templates/item.nova"),
        "block" => include_str!("../templates/block.nova"),
        "full" => include_str!("../templates/full.nova"),
        _ => include_str!("../templates/basic.nova"),
    };

    // The templates use the placeholder mod id "nova_starter"; it becomes the
    // real project id so that the .nova mod id and the manifest id match
    // (the runtime refuses to load a mod whose ids differ).
    let main_nova = main_nova
        .replace("nova_starter", &mod_id)
        .replace("Nova Starter", &display_name);

    fs::write(project_path.join("src/main.nova"), main_nova)?;

    Ok(())
}

/// Turn a user supplied project id into a valid Nova mod id:
/// lowercase letters, digits and '_', starting with a letter, 2-64 chars.
fn sanitize_mod_id(raw: &str) -> String {
    let mut out = String::new();
    let mut last_was_sep = false;

    for ch in raw.chars() {
        if ch.is_ascii_alphanumeric() {
            out.push(ch.to_ascii_lowercase());
            last_was_sep = false;
        } else if !last_was_sep && !out.is_empty() {
            out.push('_');
            last_was_sep = true;
        }
    }

    while out.ends_with('_') {
        out.pop();
    }

    if out.is_empty() {
        out.push_str("nova_mod");
    }

    // The id must start with a lowercase letter.
    if !out.chars().next().unwrap().is_ascii_lowercase() {
        out.insert_str(0, "mod_");
    }

    // The id must be at least 2 characters long.
    if out.len() < 2 {
        out.push('_');
    }

    if out.len() > 64 {
        out.truncate(64);
        while out.ends_with('_') {
            out.pop();
        }
    }

    out
}