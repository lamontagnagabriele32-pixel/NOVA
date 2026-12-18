//! Shortcut manager for NOVA Studio

use std::collections::HashMap;
use eframe::egui;
use egui::{Key, Modifiers};

#[derive(Clone, Copy, PartialEq, Eq, Hash)]
pub struct Shortcut {
    pub modifiers: Modifiers,
    pub key: Key,
}

impl Shortcut {
    pub fn new(modifiers: Modifiers, key: Key) -> Self {
        Self { modifiers, key }
    }

    pub fn ctrl(key: Key) -> Self {
        Self::new(Modifiers::COMMAND, key)
    }

    pub fn ctrl_shift(key: Key) -> Self {
        Self::new(Modifiers::COMMAND | Modifiers::SHIFT, key)
    }

    pub fn ctrl_alt(key: Key) -> Self {
        Self::new(Modifiers::COMMAND | Modifiers::ALT, key)
    }

    pub fn shift(key: Key) -> Self {
        Self::new(Modifiers::SHIFT, key)
    }

    pub fn alt(key: Key) -> Self {
        Self::new(Modifiers::ALT, key)
    }

    pub fn matches(&self, modifiers: Modifiers, key: Key) -> bool {
        self.modifiers == modifiers && self.key == key
    }

    pub fn display(&self) -> String {
        let mut parts = Vec::new();

        if self.modifiers.contains(Modifiers::COMMAND) {
            parts.push("Ctrl".to_string());
        }
        if self.modifiers.contains(Modifiers::SHIFT) {
            parts.push("Shift".to_string());
        }
        if self.modifiers.contains(Modifiers::ALT) {
            parts.push("Alt".to_string());
        }

        parts.push(format!("{:?}", self.key));
        parts.join("+")
    }
}

pub struct ShortcutManager {
    pub shortcuts: HashMap<String, Shortcut>,
    pub actions: HashMap<String, Box<dyn Fn(&mut dyn std::any::Any) + Send + Sync>>,
}

impl ShortcutManager {
    pub fn new() -> Self {
        let mut shortcuts = HashMap::new();

        // File
        shortcuts.insert("file.newProject".to_string(), Shortcut::ctrl_shift(Key::N));
        shortcuts.insert("file.openProject".to_string(), Shortcut::ctrl(Key::O));
        shortcuts.insert("file.newFile".to_string(), Shortcut::ctrl(Key::N));
        shortcuts.insert("file.save".to_string(), Shortcut::ctrl(Key::S));
        shortcuts.insert("file.saveAll".to_string(), Shortcut::ctrl_shift(Key::S));
        shortcuts.insert("file.closeFile".to_string(), Shortcut::ctrl(Key::W));
        shortcuts.insert("file.closeAll".to_string(), Shortcut::ctrl_shift(Key::W));

        // Edit
        shortcuts.insert("edit.undo".to_string(), Shortcut::ctrl(Key::Z));
        shortcuts.insert("edit.redo".to_string(), Shortcut::ctrl_shift(Key::Z));
        shortcuts.insert("edit.find".to_string(), Shortcut::ctrl(Key::F));
        shortcuts.insert("edit.replace".to_string(), Shortcut::ctrl(Key::H));
        shortcuts.insert("edit.gotoLine".to_string(), Shortcut::ctrl(Key::G));
        shortcuts.insert("edit.toggleComment".to_string(), Shortcut::ctrl(Key::Slash));

        // View
        shortcuts.insert("view.toggleSidebar".to_string(), Shortcut::ctrl(Key::B));
        shortcuts.insert("view.togglePanel".to_string(), Shortcut::ctrl(Key::J));
        shortcuts.insert("view.commandPalette".to_string(), Shortcut::ctrl_shift(Key::P));

        // Project
        shortcuts.insert("project.build".to_string(), Shortcut::ctrl_shift(Key::B));
        shortcuts.insert("project.run".to_string(), Shortcut::new(Modifiers::default(), Key::F5));

        // Debug
        shortcuts.insert("debug.start".to_string(), Shortcut::new(Modifiers::default(), Key::F5));
        shortcuts.insert("debug.stop".to_string(), Shortcut::shift(Key::F5));
        shortcuts.insert("debug.restart".to_string(), Shortcut::ctrl_shift(Key::F5));
        shortcuts.insert("debug.toggleBreakpoint".to_string(), Shortcut::new(Modifiers::default(), Key::F9));
        shortcuts.insert("debug.stepOver".to_string(), Shortcut::new(Modifiers::default(), Key::F10));
        shortcuts.insert("debug.stepInto".to_string(), Shortcut::new(Modifiers::default(), Key::F11));
        shortcuts.insert("debug.stepOut".to_string(), Shortcut::shift(Key::F11));
        shortcuts.insert("debug.continue".to_string(), Shortcut::new(Modifiers::default(), Key::F5));

        // Terminal
        shortcuts.insert("terminal.new".to_string(), Shortcut::ctrl_shift(Key::Backtick));
        shortcuts.insert("terminal.split".to_string(), Shortcut::ctrl(Key::Backslash));

        // Settings
        shortcuts.insert("settings.open".to_string(), Shortcut::ctrl(Key::Comma));

        // Nova
        shortcuts.insert("nova.openDesigner".to_string(), Shortcut::ctrl_shift(Key::M));
        shortcuts.insert("nova.openWiki".to_string(), Shortcut::ctrl_shift(Key::W));

        Self {
            shortcuts,
            actions: HashMap::new(),
        }
    }

    pub fn get(&self, action: &str) -> Option<Shortcut> {
        self.shortcuts.get(action).copied()
    }

    pub fn set(&mut self, action: String, shortcut: Shortcut) {
        self.shortcuts.insert(action, shortcut);
    }

    pub fn register_action(&mut self, action: String, handler: Box<dyn Fn(&mut dyn std::any::Any) + Send + Sync>) {
        self.actions.insert(action, handler);
    }

    pub fn handle(&self, ctx: &egui::Context) -> Option<String> {
        for (action, shortcut) in &self.shortcuts {
            if ctx.input(|i| i.key_pressed(shortcut.key) && shortcut.matches(i.modifiers, shortcut.key)) {
                return Some(action.clone());
            }
        }
        None
    }

    pub fn all_shortcuts(&self) -> Vec<(String, Shortcut)> {
        self.shortcuts.iter().map(|(a, s)| (a.clone(), *s)).collect()
    }
}

impl Default for ShortcutManager {
    fn default() -> Self {
        Self::new()
    }
}