//! Locate staged CLI or installed standalone MDK. No shell is involved.
use anyhow::{ensure, Result};
use std::{
    env,
    path::{Path, PathBuf},
    process::Command,
};

pub fn home() -> PathBuf {
    if let Some(dir) = env::var_os("NOVA_HOME") {
        return dir.into();
    }
    for start in [env::current_exe().ok(), env::current_dir().ok()]
        .into_iter()
        .flatten()
    {
        for p in start.ancestors() {
            if p.join("mdk.json").is_file() || p.join("build/cli/lib").is_dir() {
                return p.into();
            }
        }
    }
    PathBuf::new()
}

pub fn java(root: &Path, project: &Path, class: &str) -> Result<Command> {
    ensure!(
        root.is_absolute(),
        "Select an absolute MDK path or set NOVA_HOME"
    );
    let lib = root.join(if root.join("mdk.json").is_file() {
        "lib"
    } else {
        "build/cli/lib"
    });
    ensure!(
        lib.is_dir(),
        "Missing {}. Extract the MDK or stage the CLI.",
        lib.display()
    );
    let java = env::var_os("NOVA_JAVA")
        .map(PathBuf::from)
        .or_else(|| env::var_os("JAVA_HOME").map(|j| PathBuf::from(j).join("bin/java")))
        .unwrap_or_else(|| PathBuf::from("java"));
    let mut cmd = Command::new(java);
    cmd.current_dir(project)
        .env("NOVA_HOME", root)
        .arg(format!("-Dnova.root={}", root.display()))
        .arg("-Dnova.cli.staged=true")
        .arg("-cp")
        .arg(lib.join("*"))
        .arg(class);
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        cmd.creation_flags(0x08000000);
    }
    Ok(cmd)
}
