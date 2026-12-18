use nova_studio_build::{BuildSystem, BuildConfig, verify_artifacts};
use std::path::PathBuf;
use tracing::Level;

fn main() -> anyhow::Result<()> {
    // Simple logging setup without tracing_subscriber
    let _ = tracing_subscriber::fmt()
        .with_max_level(Level::INFO)
        .try_init();

    let args: Vec<String> = std::env::args().collect();

    let mut config = BuildConfig::default();

    // Parse command line arguments
    let mut i = 1;
    while i < args.len() {
        match args[i].as_str() {
            "--version" => {
                i += 1;
                if i < args.len() {
                    config.version = args[i].clone();
                }
            }
            "--output" => {
                i += 1;
                if i < args.len() {
                    config.output_dir = PathBuf::from(&args[i]);
                }
            }
            "--project-root" => {
                i += 1;
                if i < args.len() {
                    config.project_root = PathBuf::from(&args[i]);
                }
            }
            "--sign" => {
                config.sign_binaries = true;
            }
            "--help" => {
                print_help();
                return Ok(());
            }
            _ => {
                eprintln!("Unknown argument: {}", args[i]);
                print_help();
                std::process::exit(1);
            }
        }
        i += 1;
    }

    println!("Building NOVA Studio v{}", config.version);
    println!("Output directory: {}", config.output_dir.display());

    let mut build_system = BuildSystem::new(config);
    let artifacts = build_system.build_all()?;

    println!("\nBuild completed successfully!");
    println!("Bundle: {}", artifacts.bundle.display());
    #[cfg(target_os = "windows")]
    println!("Installer: {}", artifacts.installer.display());
    println!("Portable: {}", artifacts.portable.display());
    println!("Checksums: {}", artifacts.checksums.display());

    // Verify artifacts
    verify_artifacts(&artifacts)?;
    println!("\nAll artifacts verified!");

    Ok(())
}

fn print_help() {
    println!("NOVA Studio Build System v0.1.0");
    println!();
    println!("Usage: nova-studio-build [OPTIONS]");
    println!();
    println!("Options:");
    println!("  --version <VERSION>       Set version (default: 0.1.0)");
    println!("  --output <DIR>            Output directory (default: dist)");
    println!("  --project-root <DIR>      Project root directory (default: current)");
    println!("  --sign                    Sign binaries (requires certificate)");
    println!("  --help                    Show this help");
}
