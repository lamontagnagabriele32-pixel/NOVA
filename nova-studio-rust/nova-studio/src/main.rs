//! NOVA Studio - Professional IDE for NOVA Mod Development
//! Main entry point

use eframe::egui;
use nova_studio_gui::NovaStudioApp;

fn main() -> eframe::Result<()> {
    // Setup logging
    setup_logging();

    // Configure native options for eframe 0.29
    let native_options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default()
            .with_inner_size([1400.0, 900.0])
            .with_min_inner_size([800.0, 600.0])
            .with_title("NOVA Studio")
            .with_icon(load_icon()),
        centered: true,
        hardware_acceleration: eframe::HardwareAcceleration::Preferred,
        run_and_return: false,
        event_loop_builder: None,
        window_builder: None,
        ..Default::default()
    };

    // Run the application
    eframe::run_native(
        "NOVA Studio",
        native_options,
        Box::new(|cc| {
            if std::env::args().any(|a| a == "--legacy-ui") {
                Ok(Box::new(NovaStudioApp::new(cc)))
            } else {
                Ok(Box::new(nova_studio_gui::workspace::Workspace::new(cc)))
            }
        }),
    )
}

fn setup_logging() {
    use tracing_subscriber::{fmt, EnvFilter};

    fmt()
        .with_env_filter(EnvFilter::from_default_env()
            .add_directive("nova_studio=info".parse().unwrap())
            .add_directive("nova_studio_core=info".parse().unwrap())
            .add_directive("nova_studio_gui=info".parse().unwrap())
            .add_directive("nova_studio_editor=info".parse().unwrap())
            .add_directive("nova_studio_compiler=info".parse().unwrap())
            .add_directive("nova_studio_runtime=info".parse().unwrap())
            .add_directive("nova_studio_lsp=info".parse().unwrap())
            .add_directive("nova_studio_dap=info".parse().unwrap())
            .add_directive("nova_studio_wiki=info".parse().unwrap())
            .add_directive("nova_studio_designers=info".parse().unwrap())
            .add_directive("nova_studio_build=info".parse().unwrap()))
        .with_target(false)
        .with_thread_ids(false)
        .with_thread_names(false)
        .with_file(true)
        .with_line_number(true)
        .init();
}

fn load_icon() -> egui::IconData {
    // Try to load icon from embedded bytes, fallback to default
    let icon_bytes = include_bytes!("../../assets/icons/nova-studio-256.png");
    match image::load_from_memory(icon_bytes) {
        Ok(image) => {
            let rgba = image.to_rgba8();
            let (width, height) = rgba.dimensions();
            egui::IconData {
                rgba: rgba.into_raw(),
                width,
                height,
            }
        }
        Err(_) => egui::IconData::default(),
    }
}