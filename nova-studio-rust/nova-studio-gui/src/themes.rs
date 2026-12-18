//! Theme system for NOVA Studio

use eframe::egui;
use egui::{Color32, Visuals, Style, FontId, FontFamily, TextStyle, epaint::Shadow, Vec2};

#[derive(Clone, PartialEq)]
pub struct Theme {
    pub is_dark: bool,
    pub changed: bool,

    // Colors
    pub bg_color: Color32,
    pub panel_bg: Color32,
    pub widget_bg: Color32,
    pub widget_hover: Color32,
    pub widget_active: Color32,
    pub selection_bg: Color32,
    pub selection_fg: Color32,
    pub text_color: Color32,
    pub weak_text_color: Color32,
    pub strong_text_color: Color32,
    pub link_color: Color32,
    pub error_color: Color32,
    pub warning_color: Color32,
    pub success_color: Color32,
    pub info_color: Color32,
    pub border_color: Color32,

    // Syntax highlighting theme name
    pub syntax_theme: String,
}

impl Theme {
    pub fn default() -> Self {
        Self::dark()
    }

    pub fn dark() -> Self {
        Self {
            is_dark: true,
            changed: true,
            bg_color: Color32::from_rgb(30, 30, 30),
            panel_bg: Color32::from_rgb(37, 37, 38),
            widget_bg: Color32::from_rgb(51, 51, 51),
            widget_hover: Color32::from_rgb(62, 62, 62),
            widget_active: Color32::from_rgb(74, 74, 74),
            selection_bg: Color32::from_rgb(0, 100, 200),
            selection_fg: Color32::WHITE,
            text_color: Color32::from_rgb(220, 220, 220),
            weak_text_color: Color32::from_rgb(150, 150, 150),
            strong_text_color: Color32::WHITE,
            link_color: Color32::from_rgb(100, 180, 255),
            error_color: Color32::from_rgb(255, 100, 100),
            warning_color: Color32::from_rgb(255, 200, 100),
            success_color: Color32::from_rgb(100, 255, 100),
            info_color: Color32::from_rgb(100, 200, 255),
            border_color: Color32::from_rgb(60, 60, 60),
            syntax_theme: "base16-ocean.dark".to_string(),
        }
    }

    pub fn light() -> Self {
        Self {
            is_dark: false,
            changed: true,
            bg_color: Color32::from_rgb(250, 250, 250),
            panel_bg: Color32::from_rgb(255, 255, 255),
            widget_bg: Color32::from_rgb(240, 240, 240),
            widget_hover: Color32::from_rgb(229, 229, 229),
            widget_active: Color32::from_rgb(204, 204, 204),
            selection_bg: Color32::from_rgb(0, 100, 200),
            selection_fg: Color32::WHITE,
            text_color: Color32::from_rgb(30, 30, 30),
            weak_text_color: Color32::from_rgb(100, 100, 100),
            strong_text_color: Color32::from_rgb(0, 0, 0),
            link_color: Color32::from_rgb(0, 100, 200),
            error_color: Color32::from_rgb(220, 50, 50),
            warning_color: Color32::from_rgb(200, 150, 0),
            success_color: Color32::from_rgb(50, 180, 50),
            info_color: Color32::from_rgb(50, 150, 220),
            border_color: Color32::from_rgb(200, 200, 200),
            syntax_theme: "base16-ocean.light".to_string(),
        }
    }

    pub fn set_dark(&mut self) {
        *self = Self::dark();
    }

    pub fn set_light(&mut self) {
        *self = Self::light();
    }

    pub fn toggle(&mut self) {
        if self.is_dark {
            self.set_light();
        } else {
            self.set_dark();
        }
    }

    pub fn apply(&self, ctx: &egui::Context) {
        let mut style = (*ctx.style()).clone();
        let visuals = self.visuals();
        style.visuals = visuals;
        ctx.set_style(style);
    }

    fn visuals(&self) -> Visuals {
        let mut visuals = if self.is_dark {
            Visuals::dark()
        } else {
            Visuals::light()
        };

        // Window
        visuals.window_fill = self.bg_color;
        visuals.window_stroke = egui::Stroke::new(1.0, self.border_color);
        visuals.window_shadow = Shadow {
            offset: Vec2::new(4.0, 4.0),
            blur: 8.0,
            color: Color32::from_black_alpha(100),
            spread: 0.0,
        };
        visuals.window_rounding = egui::Rounding::same(8.0);

        // Panels
        visuals.panel_fill = self.panel_bg;

        // Widgets
        visuals.widgets.noninteractive.bg_fill = self.widget_bg;
        visuals.widgets.noninteractive.bg_stroke = egui::Stroke::new(1.0, self.border_color);
        visuals.widgets.noninteractive.fg_stroke = egui::Stroke::new(1.0, self.text_color);
        visuals.widgets.noninteractive.rounding = egui::Rounding::same(4.0);
        visuals.widgets.noninteractive.expansion = 0.0;

        visuals.widgets.inactive.bg_fill = self.widget_bg;
        visuals.widgets.inactive.bg_stroke = egui::Stroke::new(1.0, self.border_color);
        visuals.widgets.inactive.fg_stroke = egui::Stroke::new(1.0, self.text_color);
        visuals.widgets.inactive.rounding = egui::Rounding::same(4.0);
        visuals.widgets.inactive.expansion = 0.0;

        visuals.widgets.hovered.bg_fill = self.widget_hover;
        visuals.widgets.hovered.bg_stroke = egui::Stroke::new(1.0, self.link_color);
        visuals.widgets.hovered.fg_stroke = egui::Stroke::new(1.0, self.strong_text_color);
        visuals.widgets.hovered.rounding = egui::Rounding::same(4.0);
        visuals.widgets.hovered.expansion = 1.0;

        visuals.widgets.active.bg_fill = self.widget_active;
        visuals.widgets.active.bg_stroke = egui::Stroke::new(1.0, self.link_color);
        visuals.widgets.active.fg_stroke = egui::Stroke::new(1.0, self.strong_text_color);
        visuals.widgets.active.rounding = egui::Rounding::same(4.0);
        visuals.widgets.active.expansion = 1.0;

        visuals.widgets.open.bg_fill = self.widget_bg;
        visuals.widgets.open.bg_stroke = egui::Stroke::new(1.0, self.border_color);
        visuals.widgets.open.fg_stroke = egui::Stroke::new(1.0, self.text_color);
        visuals.widgets.open.rounding = egui::Rounding::same(4.0);
        visuals.widgets.open.expansion = 0.0;

        // Selection
        visuals.selection.bg_fill = self.selection_bg;
        visuals.selection.stroke = egui::Stroke::new(1.0, self.selection_fg);

        // Text
        visuals.override_text_color = Some(self.text_color);
        visuals.hyperlink_color = self.link_color;

        // Code
        visuals.code_bg_color = self.widget_bg;

        // Error/warning colors
        visuals.error_fg_color = self.error_color;
        visuals.warn_fg_color = self.warning_color;

        visuals
    }

    pub fn available_syntax_themes() -> Vec<&'static str> {
        vec![
            "base16-ocean.dark",
            "base16-ocean.light",
            "base16-mocha.dark",
            "base16-mocha.light",
            "base16-solarized.dark",
            "base16-solarized.light",
            "base16-monokai.dark",
            "base16-monokai.light",
            "base16-gruvbox.dark",
            "base16-gruvbox.light",
            "base16-dracula.dark",
            "base16-nord.dark",
            "InspiredGitHub",
            "Solarized (dark)",
            "Solarized (light)",
        ]
    }
}

impl Default for Theme {
    fn default() -> Self {
        Self::dark()
    }
}