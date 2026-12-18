//! NOVA Studio GUI Library
//! Main application UI built with egui

pub mod main_window;
pub mod activity_bar;
pub mod sidebar;
pub mod editor_area;
pub mod bottom_panel;
pub mod status_bar;
pub mod command_palette;
pub mod welcome_screen;
pub mod dialogs;
pub mod themes;
pub mod shortcuts;

pub use main_window::{NovaStudioApp, PanelState, BottomPanelState};
pub use themes::Theme;
pub use shortcuts::ShortcutManager;
mod toolchain;
pub mod workspace;
