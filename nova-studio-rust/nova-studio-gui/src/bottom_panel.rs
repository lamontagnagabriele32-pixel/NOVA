//! Bottom panel component for NOVA Studio

use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering};
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Vec2, Color32, RichText, Id, Key, Layout, Align};
use nova_studio_core::{AppState, TerminalSession, CompilerOutput, NovaSettings, NovaError};
use crate::main_window::BottomPanelState;
use portable_pty::{CommandBuilder, PtyPair, PtySize, native_pty_system, MasterPty, Child};
use std::io::{Read, Write, BufReader};
use std::thread;
use std::time::Duration;

pub struct BottomPanel {
    pub terminal_buffer: Vec<TerminalLine>,
    pub output_buffer: Vec<OutputLine>,
    pub debug_console_buffer: Vec<DebugLine>,
    pub problems: Vec<Problem>,
    pub terminal_input: String,
    pub terminal_history: Vec<String>,
    pub terminal_history_index: Option<usize>,
    pub scroll_to_bottom: bool,

    // Real PTY terminal - runs in background thread with channel communication
    terminal_tx: Option<std::sync::mpsc::Sender<TerminalCommand>>,
    terminal_receiver: Option<tokio::sync::mpsc::UnboundedReceiver<String>>,
    terminal_initialized: bool,

    // Channels for thread communication
    output_tx: tokio::sync::mpsc::UnboundedSender<OutputMessage>,
    output_rx: tokio::sync::mpsc::UnboundedReceiver<OutputMessage>,
}

/// Commands sent to the terminal background thread
#[derive(Debug)]
enum TerminalCommand {
    Start { cols: u16, rows: u16, output_tx: tokio::sync::mpsc::UnboundedSender<String> },
    Write(String),
    Resize(u16, u16),
    Stop,
}

// Make TerminalCommand Send + Sync for cross-thread communication
unsafe impl Send for TerminalCommand {}
unsafe impl Sync for TerminalCommand {}

#[derive(Clone, Debug)]
pub enum OutputMessage {
    TerminalOutput(String, TerminalStyle),
    Output(String, OutputLevel, String),
    Debug(String, DebugLevel),
    Problem(Problem),
    ClearProblems,
}

#[derive(Clone)]
pub struct TerminalLine {
    pub content: String,
    pub style: TerminalStyle,
    pub timestamp: std::time::SystemTime,
}

#[derive(Clone, PartialEq, Debug)]
pub enum TerminalStyle {
    Normal,
    Command,
    Output,
    Error,
    Warning,
    Success,
    Prompt,
}

#[derive(Clone)]
pub struct OutputLine {
    pub content: String,
    pub level: OutputLevel,
    pub timestamp: std::time::SystemTime,
    pub source: String,
}

#[derive(Clone, PartialEq, Debug)]
pub enum OutputLevel {
    Info,
    Warning,
    Error,
    Debug,
    Success,
}

#[derive(Clone)]
pub struct DebugLine {
    pub content: String,
    pub level: DebugLevel,
    pub timestamp: std::time::SystemTime,
}

#[derive(Clone, PartialEq, Debug)]
pub enum DebugLevel {
    Log,
    Info,
    Warn,
    Error,
}

#[derive(Clone, Debug)]
pub struct Problem {
    pub file: std::path::PathBuf,
    pub line: usize,
    pub column: usize,
    pub severity: ProblemSeverity,
    pub message: String,
    pub code: Option<String>,
}

#[derive(Clone, PartialEq, Debug)]
pub enum ProblemSeverity {
    Error,
    Warning,
    Info,
    Hint,
}

/// Terminal backend that runs in a dedicated thread to avoid Send issues with portable-pty types
fn terminal_backend_thread(
    rx: std::sync::mpsc::Receiver<TerminalCommand>,
    output_tx: tokio::sync::mpsc::UnboundedSender<String>,
) {
    use portable_pty::{CommandBuilder, PtySize, native_pty_system};
    use std::io::{Read, Write};
    use std::thread;
    use std::time::Duration;

    let mut master: Option<Box<dyn portable_pty::MasterPty + Send>> = None;
    let mut writer: Option<Box<dyn Write + Send>> = None;
    let mut child: Option<Box<dyn portable_pty::Child + Send>> = None;
    let mut reader_thread: Option<thread::JoinHandle<()>> = None;
    let running = Arc::new(AtomicBool::new(false));

    while let Ok(cmd) = rx.recv() {
        match cmd {
            TerminalCommand::Start { cols, rows, output_tx: term_output_tx } => {
                if running.load(Ordering::Relaxed) {
                    continue;
                }

                let pty_system = native_pty_system();
                let pair = match pty_system.openpty(PtySize {
                    rows,
                    cols,
                    pixel_width: 0,
                    pixel_height: 0,
                }) {
                    Ok(p) => p,
                    Err(e) => {
                        let _ = term_output_tx.send(format!("\r\n[Error opening PTY: {}]\r\n", e));
                        continue;
                    }
                };

                let mut cmd_builder = CommandBuilder::new(if cfg!(target_os = "windows") { "cmd.exe" } else { "bash" });
                if !cfg!(target_os = "windows") {
                    cmd_builder.arg("-l");
                }

                let child_process = match pair.slave.spawn_command(cmd_builder) {
                    Ok(c) => c,
                    Err(e) => {
                        let _ = term_output_tx.send(format!("\r\n[Error spawning shell: {}]\r\n", e));
                        continue;
                    }
                };

                writer = Some(match pair.master.take_writer() {
                    Ok(w) => w,
                    Err(e) => {
                        let _ = term_output_tx.send(format!("\r\n[Error getting writer: {}]\r\n", e));
                        continue;
                    }
                });
                master = Some(pair.master);
                child = Some(child_process);
                running.store(true, Ordering::Relaxed);

                let term_output_tx = term_output_tx.clone();
                let running_clone = Arc::clone(&running);
                let mut reader = match master.as_mut().unwrap().try_clone_reader() {
                    Ok(r) => r,
                    Err(e) => {
                        let _ = term_output_tx.send(format!("\r\n[Error getting reader: {}]\r\n", e));
                        continue;
                    }
                };

                reader_thread = Some(thread::spawn(move || {
                    let mut buf = [0u8; 4096];
                    while running_clone.load(Ordering::Relaxed) {
                        match reader.read(&mut buf) {
                            Ok(0) => break,
                            Ok(n) => {
                                if let Ok(text) = std::str::from_utf8(&buf[..n]) {
                                    let _ = term_output_tx.send(text.to_string());
                                }
                            }
                            Err(e) => {
                                if e.kind() != std::io::ErrorKind::WouldBlock
                                    && e.kind() != std::io::ErrorKind::Interrupted {
                                    break;
                                }
                            }
                        }
                        thread::sleep(Duration::from_millis(10));
                    }
                }));
            }
            TerminalCommand::Write(data) => {
                if let Some(writer) = &mut writer {
                    let _ = writer.write_all(data.as_bytes());
                    let _ = writer.flush();
                }
            }
            TerminalCommand::Resize(cols, rows) => {
                if let Some(master) = &mut master {
                    let _ = master.resize(PtySize {
                        rows,
                        cols,
                        pixel_width: 0,
                        pixel_height: 0,
                    });
                }
            }
            TerminalCommand::Stop => {
                running.store(false, Ordering::Relaxed);
                if let Some(mut child) = child.take() {
                    let _ = child.kill();
                }
                if let Some(thread) = reader_thread.take() {
                    let _ = thread.join();
                }
                writer = None;
                master = None;
                break;
            }
        }
    }
}

/// Thread-safe handle for sending messages to BottomPanel from background tasks
#[derive(Clone)]
pub struct BottomPanelHandle {
    tx: tokio::sync::mpsc::UnboundedSender<OutputMessage>,
}

impl BottomPanelHandle {
    pub fn add_terminal_output(&self, content: String, style: TerminalStyle) {
        let _ = self.tx.send(OutputMessage::TerminalOutput(content, style));
    }

    pub fn add_output(&self, content: String, level: OutputLevel, source: String) {
        let _ = self.tx.send(OutputMessage::Output(content, level, source));
    }

    pub fn add_debug(&self, content: String, level: DebugLevel) {
        let _ = self.tx.send(OutputMessage::Debug(content, level));
    }

    pub fn add_problem(&self, problem: Problem) {
        let _ = self.tx.send(OutputMessage::Problem(problem));
    }

    pub fn clear_problems(&self) {
        let _ = self.tx.send(OutputMessage::ClearProblems);
    }
}

impl BottomPanel {
    pub fn new() -> Self {
        let (output_tx, output_rx) = tokio::sync::mpsc::unbounded_channel();
        Self {
            terminal_buffer: Vec::new(),
            output_buffer: Vec::new(),
            debug_console_buffer: Vec::new(),
            problems: Vec::new(),
            terminal_input: String::new(),
            terminal_history: Vec::new(),
            terminal_history_index: None,
            scroll_to_bottom: true,
            terminal_tx: None,
            terminal_receiver: None,
            terminal_initialized: false,
            output_tx,
            output_rx,
        }
    }

    pub fn handle(&self) -> BottomPanelHandle {
        BottomPanelHandle {
            tx: self.output_tx.clone(),
        }
    }

    pub fn show(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>, active_panel: &mut BottomPanelState, rt: &Arc<tokio::runtime::Runtime>) {
        // Process any pending messages from background threads
        while let Ok(msg) = self.output_rx.try_recv() {
            match msg {
                OutputMessage::TerminalOutput(content, style) => {
                    self.terminal_buffer.push(TerminalLine {
                        content,
                        style,
                        timestamp: std::time::SystemTime::now(),
                    });
                    if self.terminal_buffer.len() > 10000 {
                        self.terminal_buffer.drain(0..1000);
                    }
                }
                OutputMessage::Output(content, level, source) => {
                    self.output_buffer.push(OutputLine {
                        content,
                        level,
                        timestamp: std::time::SystemTime::now(),
                        source,
                    });
                    if self.output_buffer.len() > 10000 {
                        self.output_buffer.drain(0..1000);
                    }
                }
                OutputMessage::Debug(content, level) => {
                    self.debug_console_buffer.push(DebugLine {
                        content,
                        level,
                        timestamp: std::time::SystemTime::now(),
                    });
                    if self.debug_console_buffer.len() > 10000 {
                        self.debug_console_buffer.drain(0..1000);
                    }
                }
                OutputMessage::Problem(problem) => {
                    self.problems.push(problem);
                }
                OutputMessage::ClearProblems => {
                    self.problems.clear();
                }
            }
        }

        // Process any pending terminal output
        if let Some(receiver) = &mut self.terminal_receiver {
            while let Ok(text) = receiver.try_recv() {
                self.terminal_buffer.push(TerminalLine {
                    content: text,
                    style: TerminalStyle::Output,
                    timestamp: std::time::SystemTime::now(),
                });
                if self.terminal_buffer.len() > 10000 {
                    self.terminal_buffer.drain(0..1000);
                }
            }
        }

        // Tab bar
        ui.horizontal(|ui| {
            self.show_tab_button(ui, "Terminal", BottomPanelState::Terminal, *active_panel);
            self.show_tab_button(ui, "Output", BottomPanelState::Output, *active_panel);
            self.show_tab_button(ui, "Debug Console", BottomPanelState::DebugConsole, *active_panel);
            self.show_tab_button(ui, "Problems", BottomPanelState::Problems, *active_panel);

            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                // Clear button
                if ui.button("🗑 Clear").clicked() {
                    self.clear_current(active_panel);
                }

                // Settings
                ui.menu_button("⚙", |ui| {
                    if ui.button("Word Wrap").clicked() { ui.close_menu(); }
                    if ui.button("Scroll Lock").clicked() { ui.close_menu(); }
                    if ui.button("Max Lines: 10000").clicked() { ui.close_menu(); }
                });
            });
        });

        ui.separator();

        // Content area
        match active_panel {
            BottomPanelState::Terminal => self.show_terminal(ui, state, rt),
            BottomPanelState::Output => self.show_output(ui, state),
            BottomPanelState::DebugConsole => self.show_debug_console(ui, state),
            BottomPanelState::Problems => self.show_problems(ui, state),
        }
    }

    fn show_tab_button(&self, ui: &mut Ui, label: &str, panel: BottomPanelState, active: BottomPanelState) {
        let is_active = panel == active;
        let response = ui.selectable_label(is_active, label);

        if response.clicked() {
            // Panel change handled by caller
        }
    }

    fn clear_current(&mut self, active_panel: &BottomPanelState) {
        match active_panel {
            BottomPanelState::Terminal => self.terminal_buffer.clear(),
            BottomPanelState::Output => self.output_buffer.clear(),
            BottomPanelState::DebugConsole => self.debug_console_buffer.clear(),
            BottomPanelState::Problems => self.problems.clear(),
        }
    }

    fn show_terminal(&mut self, ui: &mut Ui, _state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>) {
        // Initialize PTY terminal if not already done
        if !self.terminal_initialized {
            let (cmd_tx, cmd_rx) = std::sync::mpsc::channel();
            let (out_tx, out_rx) = tokio::sync::mpsc::unbounded_channel();
            let out_tx_for_thread = out_tx.clone();
            self.terminal_receiver = Some(out_rx);
            self.terminal_tx = Some(cmd_tx);
            self.terminal_initialized = true;

            // Start terminal backend thread (using std thread to avoid blocking tokio runtime)
            let rt_clone = Arc::clone(rt);
            std::thread::spawn(move || {
                // We need a runtime for the output_tx channel
                let _guard = rt_clone.enter();
                terminal_backend_thread(cmd_rx, out_tx_for_thread);
            });

            // Send start command
            if let Some(tx) = &self.terminal_tx {
                let _ = tx.send(TerminalCommand::Start {
                    cols: 80,
                    rows: 24,
                    output_tx: out_tx
                });
            }
        }

        // Terminal output area
        egui::ScrollArea::vertical()
            .auto_shrink([false, false])
            .stick_to_bottom(self.scroll_to_bottom)
            .show(ui, |ui| {
                ui.set_min_width(ui.available_width());

                for line in &self.terminal_buffer {
                    self.render_terminal_line(ui, line);
                }

                // Input line
                ui.horizontal(|ui| {
                    // Prompt
                    let cwd = std::env::current_dir().unwrap_or_default();
                    let prompt = format!("{} $ ", cwd.display());
                    ui.label(RichText::new(prompt).monospace().color(Color32::from_rgb(100, 200, 100)));

                    // Input field
                    let response = ui.add(
                        egui::TextEdit::singleline(&mut self.terminal_input)
                            .font(egui::FontId::monospace(13.0))
                            .desired_width(f32::INFINITY)
                            .hint_text("Enter command...")
                    );

                    // Handle Enter key
                    if response.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                        self.send_to_terminal(&self.terminal_input.clone());
                    }

                    // Handle up/down for history
                    if response.has_focus() {
                        if ui.input(|i| i.key_pressed(Key::ArrowUp)) {
                            self.history_up();
                        }
                        if ui.input(|i| i.key_pressed(Key::ArrowDown)) {
                            self.history_down();
                        }
                    }

                    // Auto-focus input
                    if !response.has_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                        response.request_focus();
                    }
                });
            });
    }

    fn send_to_terminal(&mut self, command: &str) {
        if command.trim().is_empty() {
            return;
        }

        // Add to history
        self.terminal_history.push(command.to_string());
        self.terminal_history_index = None;

        // Show command in terminal (echo)
        self.terminal_buffer.push(TerminalLine {
            content: command.to_string(),
            style: TerminalStyle::Command,
            timestamp: std::time::SystemTime::now(),
        });

        // Clear input
        self.terminal_input.clear();

        // Send to PTY via channel
        if let Some(tx) = &self.terminal_tx {
            let cmd = command.to_string() + "\r\n";
            let _ = tx.send(TerminalCommand::Write(cmd));
        }

        // Scroll to bottom
        self.scroll_to_bottom = true;
    }

    fn history_up(&mut self) {
        if self.terminal_history.is_empty() {
            return;
        }

        let idx = self.terminal_history_index.map_or(self.terminal_history.len() - 1, |i| {
            if i > 0 { i - 1 } else { 0 }
        });

        self.terminal_history_index = Some(idx);
        self.terminal_input = self.terminal_history[idx].clone();
    }

    fn history_down(&mut self) {
        if let Some(idx) = self.terminal_history_index {
            if idx + 1 < self.terminal_history.len() {
                self.terminal_history_index = Some(idx + 1);
                self.terminal_input = self.terminal_history[idx + 1].clone();
            } else {
                self.terminal_history_index = None;
                self.terminal_input.clear();
            }
        }
    }

    fn render_terminal_line(&self, ui: &mut Ui, line: &TerminalLine) {
        let color = match line.style {
            TerminalStyle::Normal => ui.visuals().text_color(),
            TerminalStyle::Command => Color32::from_rgb(200, 200, 100),
            TerminalStyle::Output => ui.visuals().text_color(),
            TerminalStyle::Error => Color32::from_rgb(255, 100, 100),
            TerminalStyle::Warning => Color32::from_rgb(255, 200, 100),
            TerminalStyle::Success => Color32::from_rgb(100, 255, 100),
            TerminalStyle::Prompt => Color32::from_rgb(100, 200, 100),
        };

        ui.label(RichText::new(&line.content).monospace().color(color).size(13.0));
    }

    fn show_output(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>) {
        egui::ScrollArea::vertical()
            .auto_shrink([false, false])
            .stick_to_bottom(true)
            .show(ui, |ui| {
                ui.set_min_width(ui.available_width());

                for line in &self.output_buffer {
                    self.render_output_line(ui, line);
                }
            });
    }

    fn render_output_line(&self, ui: &mut Ui, line: &OutputLine) {
        let (color, prefix) = match line.level {
            OutputLevel::Info => (ui.visuals().text_color(), "ℹ"),
            OutputLevel::Warning => (Color32::from_rgb(255, 200, 100), "⚠"),
            OutputLevel::Error => (Color32::from_rgb(255, 100, 100), "✕"),
            OutputLevel::Debug => (Color32::from_rgb(150, 150, 150), "🔍"),
            OutputLevel::Success => (Color32::from_rgb(100, 255, 100), "✓"),
        };

        let timestamp_str = format!("{:?}", line.timestamp);
        let time_str = timestamp_str.split('.').next().unwrap_or("");

        ui.horizontal(|ui| {
            ui.label(RichText::new(format!("[{}] {}", time_str, prefix)).color(color).size(11.0));
            ui.label(RichText::new(&line.source).color(Color32::from_rgb(150, 150, 255)).size(11.0));
            ui.label(RichText::new(&line.content).color(color).size(11.0));
        });
    }

    fn show_debug_console(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>) {
        egui::ScrollArea::vertical()
            .auto_shrink([false, false])
            .stick_to_bottom(true)
            .show(ui, |ui| {
                ui.set_min_width(ui.available_width());

                for line in &self.debug_console_buffer {
                    self.render_debug_line(ui, line);
                }
            });
    }

    fn render_debug_line(&self, ui: &mut Ui, line: &DebugLine) {
        let (color, prefix) = match line.level {
            DebugLevel::Log => (ui.visuals().text_color(), "►"),
            DebugLevel::Info => (Color32::from_rgb(100, 200, 255), "ℹ"),
            DebugLevel::Warn => (Color32::from_rgb(255, 200, 100), "⚠"),
            DebugLevel::Error => (Color32::from_rgb(255, 100, 100), "✕"),
        };

        ui.label(RichText::new(format!("{} {}", prefix, line.content)).monospace().color(color).size(12.0));
    }

    fn show_problems(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>) {
        // Toolbar
        ui.horizontal(|ui| {
            ui.label(RichText::new(format!("{} problems", self.problems.len())).strong());
            ui.separator();
            if ui.button("Errors").clicked() {}
            if ui.button("Warnings").clicked() {}
            if ui.button("Infos").clicked() {}
        });

        ui.separator();

        // Problems list
        egui::ScrollArea::vertical()
            .auto_shrink([false, false])
            .show(ui, |ui| {
                ui.set_min_width(ui.available_width());

                if self.problems.is_empty() {
                    ui.centered_and_justified(|ui| {
                        ui.add_space(20.0);
                        ui.label(RichText::new("No problems").color(ui.visuals().weak_text_color()));
                    });
                } else {
                    // Group by file
                    let mut by_file: std::collections::HashMap<std::path::PathBuf, Vec<&Problem>> = std::collections::HashMap::new();
                    for problem in &self.problems {
                        by_file.entry(problem.file.clone()).or_default().push(problem);
                    }

                    for (file, problems) in by_file {
                        ui.collapsing(file.display().to_string(), |ui| {
                            for problem in problems {
                                self.render_problem(ui, problem);
                            }
                        });
                    }
                }
            });
    }

    fn render_problem(&self, ui: &mut Ui, problem: &Problem) {
        let (icon, color) = match problem.severity {
            ProblemSeverity::Error => ("✕", Color32::from_rgb(255, 100, 100)),
            ProblemSeverity::Warning => ("⚠", Color32::from_rgb(255, 200, 100)),
            ProblemSeverity::Info => ("ℹ", Color32::from_rgb(100, 200, 255)),
            ProblemSeverity::Hint => ("💡", Color32::from_rgb(150, 255, 150)),
        };

        ui.horizontal(|ui| {
            ui.label(RichText::new(icon).color(color));
            ui.label(RichText::new(&problem.message).color(color).size(12.0));
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                ui.label(RichText::new(format!("{}:{}", problem.line, problem.column)).color(ui.visuals().weak_text_color()).size(11.0));
            });
        });

        if let Some(code) = &problem.code {
            ui.label(RichText::new(format!("  [{}]", code)).color(ui.visuals().weak_text_color()).size(10.0));
        }
    }

    // Public methods (for direct UI thread access)
    pub fn add_terminal_output(&mut self, content: String, style: TerminalStyle) {
        self.terminal_buffer.push(TerminalLine {
            content,
            style,
            timestamp: std::time::SystemTime::now(),
        });

        if self.terminal_buffer.len() > 10000 {
            self.terminal_buffer.drain(0..1000);
        }
    }

    pub fn add_output(&mut self, content: String, level: OutputLevel, source: String) {
        self.output_buffer.push(OutputLine {
            content,
            level,
            timestamp: std::time::SystemTime::now(),
            source,
        });

        if self.output_buffer.len() > 10000 {
            self.output_buffer.drain(0..1000);
        }
    }

    pub fn add_debug(&mut self, content: String, level: DebugLevel) {
        self.debug_console_buffer.push(DebugLine {
            content,
            level,
            timestamp: std::time::SystemTime::now(),
        });

        if self.debug_console_buffer.len() > 10000 {
            self.debug_console_buffer.drain(0..1000);
        }
    }

    pub fn add_problem(&mut self, problem: Problem) {
        self.problems.push(problem);
    }

    pub fn clear_problems(&mut self) {
        self.problems.clear();
    }

    pub fn set_problems(&mut self, problems: Vec<Problem>) {
        self.problems = problems;
    }
}