//! Activity bar component for NOVA Studio

use eframe::egui;
use egui::{Ui, Vec2, Color32, Stroke, Sense, Rect, Pos2, Align2};
use crate::main_window::PanelState;

pub struct ActivityBar {
    pub items: Vec<ActivityItem>,
    pub hovered: Option<usize>,
    pub pressed: Option<usize>,
}

#[derive(Clone)]
pub struct ActivityItem {
    pub id: PanelState,
    pub icon: &'static str,
    pub tooltip: &'static str,
    pub badge: Option<String>, // e.g., number of errors, git changes
}

impl ActivityBar {
    pub fn new() -> Self {
        Self {
            items: vec![
                ActivityItem {
                    id: PanelState::Explorer,
                    icon: "📁",
                    tooltip: "Explorer (Ctrl+Shift+E)",
                    badge: None,
                },
                ActivityItem {
                    id: PanelState::Search,
                    icon: "🔍",
                    tooltip: "Search (Ctrl+Shift+F)",
                    badge: None,
                },
                ActivityItem {
                    id: PanelState::SourceControl,
                    icon: "🌿",
                    tooltip: "Source Control (Ctrl+Shift+G)",
                    badge: None,
                },
                ActivityItem {
                    id: PanelState::Debug,
                    icon: "🐛",
                    tooltip: "Run and Debug (Ctrl+Shift+D)",
                    badge: None,
                },
                ActivityItem {
                    id: PanelState::Extensions,
                    icon: "📦",
                    tooltip: "Extensions (Ctrl+Shift+X)",
                    badge: None,
                },
                ActivityItem {
                    id: PanelState::Designers,
                    icon: "🎨",
                    tooltip: "Visual Designers (Ctrl+Shift+M)",
                    badge: None,
                },
                ActivityItem {
                    id: PanelState::Wiki,
                    icon: "📚",
                    tooltip: "Wiki & Documentation (Ctrl+Shift+W)",
                    badge: None,
                },
            ],
            hovered: None,
            pressed: None,
        }
    }

    pub fn show(&mut self, ui: &mut Ui, active_panel: &mut PanelState) {
        let available_height = ui.available_height();
        let item_height = 44.0;
        let spacing = 4.0;
        let total_height = (self.items.len() as f32) * (item_height + spacing) - spacing;

        let start_y = (available_height - total_height) / 2.0;

        ui.vertical_centered(|ui| {
            ui.add_space(start_y);

            for (idx, item) in self.items.iter().enumerate() {
                let is_active = *active_panel == item.id;
                let is_hovered = self.hovered == Some(idx);
                let is_pressed = self.pressed == Some(idx);

                let desired_size = Vec2::new(40.0, item_height);
                let (rect, response) = ui.allocate_exact_size(desired_size, Sense::click_and_drag());

                // Track hover/press
                if response.hovered() {
                    self.hovered = Some(idx);
                } else if self.hovered == Some(idx) {
                    self.hovered = None;
                }

                if response.clicked() {
                    *active_panel = item.id;
                    self.pressed = Some(idx);
                }

                if response.drag_stopped() {
                    self.pressed = None;
                }

                // Draw item
                self.paint_item(ui, rect, item, is_active, is_hovered, is_pressed);

                // Tooltip
                if response.hovered() {
                    response.on_hover_text(item.tooltip);
                }

                // Badge
                if let Some(badge) = &item.badge {
                    self.paint_badge(ui, rect, badge);
                }

                ui.add_space(spacing);
            }
        });
    }

    fn paint_item(&self, ui: &mut Ui, rect: Rect, item: &ActivityItem, active: bool, hovered: bool, pressed: bool) {
        let painter = ui.painter();
        let visuals = ui.visuals();

        let bg_color = if active {
            visuals.selection.bg_fill
        } else if pressed {
            visuals.widgets.active.bg_fill
        } else if hovered {
            visuals.widgets.hovered.bg_fill
        } else {
            Color32::TRANSPARENT
        };

        let stroke = if active {
            Stroke::new(2.0, visuals.selection.stroke.color)
        } else {
            Stroke::NONE
        };

        // Background
        let radius = 6.0;
        painter.rect_filled(rect.expand(2.0), radius, bg_color);
        painter.rect_stroke(rect.expand(2.0), radius, stroke);

        // Icon
        let icon_color = if active {
            visuals.selection.stroke.color
        } else if hovered {
            visuals.widgets.hovered.fg_stroke.color
        } else {
            visuals.widgets.inactive.fg_stroke.color
        };

        let icon_pos = rect.center();
        painter.text(
            icon_pos,
            Align2::CENTER_CENTER,
            item.icon,
            egui::FontId::proportional(20.0),
            icon_color,
        );

        // Active indicator (left bar)
        if active {
            let indicator_rect = Rect::from_min_max(
                Pos2::new(rect.left() - 4.0, rect.top() + 8.0),
                Pos2::new(rect.left() - 2.0, rect.bottom() - 8.0),
            );
            painter.rect_filled(indicator_rect, 2.0, visuals.selection.stroke.color);
        }
    }

    fn paint_badge(&self, ui: &mut Ui, rect: Rect, badge: &str) {
        let painter = ui.painter();
        let badge_rect = Rect::from_min_max(
            Pos2::new(rect.right() - 16.0, rect.top() + 4.0),
            Pos2::new(rect.right() - 4.0, rect.top() + 18.0),
        );
        painter.rect_filled(badge_rect, 4.0, Color32::from_rgb(220, 50, 50));
        painter.text(
            badge_rect.center(),
            Align2::CENTER_CENTER,
            badge,
            egui::FontId::proportional(10.0),
            Color32::WHITE,
        );
    }
}