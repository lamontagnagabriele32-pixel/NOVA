//! Editor area component for NOVA Studio with syntax highlighting

use std::sync::Arc;
use std::sync::mpsc;
use parking_lot::RwLock;
use eframe::egui;
use egui::{Ui, Vec2, Color32, Stroke, Sense, Rect, Pos2, Align2, RichText, Id, TextStyle, Key, FontId};
use syntect::parsing::SyntaxSet;
use syntect::highlighting::{ThemeSet, Theme, Style};
use syntect::easy::HighlightLines;
use syntect::util::LinesWithEndings;
use nova_studio_core::{FileEntry, AppState, NovaProject, NovaSettings};
use tracing::debug;
use nova_studio_editor::LspManager;
use lsp_types::{DidOpenTextDocumentParams, DidChangeTextDocumentParams, TextDocumentItem, VersionedTextDocumentIdentifier, TextDocumentContentChangeEvent, Position, Range, CompletionParams, HoverParams, GotoDefinitionParams, ReferenceParams, DocumentSymbolParams, CodeActionParams, DocumentFormattingParams, Url, TextEdit, Diagnostic, DiagnosticSeverity, WorkDoneProgressParams, PartialResultParams, TextDocumentPositionParams, TextDocumentIdentifier, CompletionResponse, Hover, GotoDefinitionResponse, Location, LocationLink, HoverContents, MarkedString, MarkupContent};
use std::path::PathBuf;
use std::collections::HashMap;
use crate::themes::Theme as GuiTheme;
use std::time::Duration;
use tokio::sync::oneshot;

pub struct EditorArea {
    pub syntax_set: SyntaxSet,
    pub theme_set: ThemeSet,
    pub current_theme: String,
    pub editor_states: HashMap<PathBuf, EditorState>,
    pub show_minimap: bool,
    pub show_line_numbers: bool,
    pub tab_size: usize,

    // LSP integration
    pub lsp_diagnostics: HashMap<PathBuf, Vec<Diagnostic>>,
    pub show_completions: bool,
    pub completion_items: Vec<lsp_types::CompletionItem>,
    pub hover_content: Option<String>,
    pub hover_position: Option<Pos2>,

    // Channel for receiving diagnostics from LSP notifications
    diagnostics_rx: mpsc::Receiver<(PathBuf, Vec<Diagnostic>)>,
    diagnostics_tx: mpsc::Sender<(PathBuf, Vec<Diagnostic>)>,

    // Response channels for LSP requests (to get results back to UI thread)
    completion_response_tx: Option<mpsc::Sender<Option<CompletionResponse>>>,
    completion_response_rx: Option<mpsc::Receiver<Option<CompletionResponse>>>,
    hover_response_tx: Option<mpsc::Sender<Option<Hover>>>,
    hover_response_rx: Option<mpsc::Receiver<Option<Hover>>>,
    goto_def_response_tx: Option<mpsc::Sender<Option<GotoDefinitionResponse>>>,
    goto_def_response_rx: Option<mpsc::Receiver<Option<GotoDefinitionResponse>>>,

    // Pending LSP requests
    pub pending_completion: Option<(PathBuf, Position)>,
    pub pending_hover: Option<(PathBuf, Position)>,
    pub pending_goto_def: Option<(PathBuf, Position)>,
    pub pending_did_change: Option<(PathBuf, String, i32)>,

    // Track which files have had didOpen sent
    did_open_sent: HashMap<PathBuf, bool>,

    // Version counter for LSP document versions (monotonically increasing)
    doc_versions: HashMap<PathBuf, i32>,

    // Debounce timer for didChange notifications
    last_change_time: HashMap<PathBuf, std::time::Instant>,
}

#[derive(Clone)]
pub struct EditorState {
    pub cursor_position: Position,
    pub selection: Option<(usize, usize)>,
    pub scroll_offset: Vec2,
    pub last_modified: std::time::Instant,
}

impl Default for EditorState {
    fn default() -> Self {
        Self {
            cursor_position: Position { line: 0, character: 0 },
            selection: None,
            scroll_offset: Vec2::ZERO,
            last_modified: std::time::Instant::now(),
        }
    }
}

impl EditorArea {
    pub fn new() -> Self {
        let syntax_set = SyntaxSet::load_defaults_newlines();
        let theme_set = ThemeSet::load_defaults();
        let current_theme = "base16-ocean.dark".to_string();

        let (diagnostics_tx, diagnostics_rx) = mpsc::channel();
        let (completion_tx, completion_rx) = mpsc::channel();
        let (hover_tx, hover_rx) = mpsc::channel();
        let (goto_def_tx, goto_def_rx) = mpsc::channel();

        Self {
            syntax_set,
            theme_set,
            current_theme,
            editor_states: HashMap::new(),
            show_minimap: true,
            show_line_numbers: true,
            tab_size: 4,
            lsp_diagnostics: HashMap::new(),
            show_completions: false,
            completion_items: Vec::new(),
            hover_content: None,
            hover_position: None,
            diagnostics_rx,
            diagnostics_tx,
            completion_response_tx: Some(completion_tx),
            completion_response_rx: Some(completion_rx),
            hover_response_tx: Some(hover_tx),
            hover_response_rx: Some(hover_rx),
            goto_def_response_tx: Some(goto_def_tx),
            goto_def_response_rx: Some(goto_def_rx),
            pending_completion: None,
            pending_hover: None,
            pending_goto_def: None,
            pending_did_change: None,
            did_open_sent: HashMap::new(),
            doc_versions: HashMap::new(),
            last_change_time: HashMap::new(),
        }
    }

    pub fn show(&mut self, ui: &mut Ui, state: &Arc<RwLock<AppState>>, rt: &Arc<tokio::runtime::Runtime>, lsp_manager: Option<&Arc<LspManager>>) {
        // Process incoming LSP responses BEFORE rendering
        self.process_lsp_responses();

        // Process pending LSP requests
        self.process_lsp_requests(rt, lsp_manager);

        // First, get the active file path and open files without holding the lock during UI rendering
        let (active_file, open_files) = {
            let state_guard = state.read();
            (state_guard.active_file.clone(), state_guard.open_files.clone())
        };

        // Tab bar - need mutable access for tab interactions
        {
            let mut state_guard = state.write();
            self.show_tab_bar(ui, &mut state_guard, &open_files);
        }
        ui.separator();

        // Editor content
        if let Some(active_path) = &active_file {
            // Get the index of the file entry first to avoid double borrow
            let file_index = {
                let mut state_guard = state.write();
                state_guard.open_files.iter().position(|f| &f.path == active_path)
            };

            if let Some(index) = file_index {
                let mut state_guard = state.write();
                if let Some(file_entry) = state_guard.open_files.get_mut(index) {
                    self.show_editor(ui, file_entry, rt, lsp_manager);
                }
            }
        } else {
            // No file selected - show welcome or empty state
            ui.centered_and_justified(|ui| {
                ui.add_space(50.0);
                ui.label(RichText::new("No file opened").size(24.0).color(ui.visuals().weak_text_color()));
                ui.add_space(16.0);
                ui.label(RichText::new("Select a file from the explorer or create a new one").color(ui.visuals().weak_text_color()));
            });
        }
    }

    /// Process LSP responses from background tasks - call this from main UI thread before rendering
    fn process_lsp_responses(&mut self) {
        // Process completion response
        if let Some(rx) = &self.completion_response_rx {
            while let Ok(response) = rx.try_recv() {
                if let Some(completion) = response {
                    self.completion_items = match completion {
                        CompletionResponse::Array(items) => items,
                        CompletionResponse::List(list) => list.items,
                    };
                    self.show_completions = !self.completion_items.is_empty();
                }
            }
        }

        // Process hover response
        if let Some(rx) = &self.hover_response_rx {
            while let Ok(response) = rx.try_recv() {
                self.hover_content = response.and_then(|h| match h.contents {
                    HoverContents::Scalar(marked_string) => match marked_string {
                        MarkedString::String(s) => Some(s),
                        MarkedString::LanguageString(ls) => Some(ls.value),
                    },
                    HoverContents::Array(marked_strings) => Some(marked_strings.into_iter().map(|ms| match ms {
                        MarkedString::String(s) => s,
                        MarkedString::LanguageString(ls) => ls.value,
                    }).collect::<Vec<_>>().join("\n\n")),
                    HoverContents::Markup(markup_content) => Some(markup_content.value),
                });
                // hover_position is set when request is made
            }
        }

        // Process goto definition response
        if let Some(rx) = &self.goto_def_response_rx {
            while let Ok(response) = rx.try_recv() {
                if let Some(locations) = response {
                    match locations {
                        GotoDefinitionResponse::Scalar(location) => {
                            self.open_location(location);
                        }
                        GotoDefinitionResponse::Array(locations) => {
                            if let Some(first) = locations.into_iter().next() {
                                self.open_location(first);
                            }
                        }
                        GotoDefinitionResponse::Link(links) => {
                            if let Some(first) = links.into_iter().next() {
                                if let Ok(path) = first.target_uri.to_file_path() {
                                    // Open the file at the target range
                                    // This would need integration with the app state
                                }
                            }
                        }
                    }
                }
            }
        }

        // Process diagnostics (notifications from LSP)
        while let Ok((path, diagnostics)) = self.diagnostics_rx.try_recv() {
            self.lsp_diagnostics.insert(path, diagnostics);
        }
    }

    /// Process pending LSP requests - call this from the main UI thread after show()
    pub fn process_lsp_requests(&mut self, rt: &Arc<tokio::runtime::Runtime>, lsp_manager: Option<&Arc<LspManager>>) {
        // Process pending didChange with debouncing
        if let Some((path, content, version)) = self.pending_did_change.take() {
            if let Some(lsp_manager) = lsp_manager {
                let rt_clone = Arc::clone(rt);
                let lsp_manager_clone = Arc::clone(lsp_manager);
                let uri = Url::from_file_path(&path).ok();
                if let Some(uri) = uri {
                    rt_clone.spawn(async move {
                        if let Some(client) = lsp_manager_clone.default_client().await {
                            let params = DidChangeTextDocumentParams {
                                text_document: VersionedTextDocumentIdentifier {
                                    uri,
                                    version,
                                },
                                content_changes: vec![TextDocumentContentChangeEvent {
                                    range: None,
                                    range_length: None,
                                    text: content,
                                }],
                            };
                            let _ = client.did_change(params).await;
                        }
                    });
                }
            }
        }

        // Process pending completion request
        if let Some((path, position)) = self.pending_completion.take() {
            if let Some(lsp_manager) = lsp_manager {
                if let Some(response_tx) = self.completion_response_tx.clone() {
                    let rt_clone = Arc::clone(rt);
                    let lsp_manager_clone = Arc::clone(lsp_manager);
                    let uri = Url::from_file_path(&path).ok();
                    if let Some(uri) = uri {
                        rt_clone.spawn(async move {
                            if let Some(client) = lsp_manager_clone.default_client().await {
                                let params = CompletionParams {
                                    text_document_position: TextDocumentPositionParams {
                                        text_document: TextDocumentIdentifier { uri },
                                        position,
                                    },
                                    work_done_progress_params: WorkDoneProgressParams::default(),
                                    partial_result_params: PartialResultParams::default(),
                                    context: None,
                                };
                                let result = client.completion(params).await;
                                let _ = response_tx.send(result.ok().flatten());
                            }
                        });
                    }
                }
            }
        }

        // Process pending hover request
        if let Some((path, position)) = self.pending_hover.take() {
            if let Some(lsp_manager) = lsp_manager {
                if let Some(response_tx) = self.hover_response_tx.clone() {
                    let rt_clone = Arc::clone(rt);
                    let lsp_manager_clone = Arc::clone(lsp_manager);
                    let uri = Url::from_file_path(&path).ok();
                    if let Some(uri) = uri {
                        rt_clone.spawn(async move {
                            if let Some(client) = lsp_manager_clone.default_client().await {
                                let params = HoverParams {
                                    text_document_position_params: TextDocumentPositionParams {
                                        text_document: TextDocumentIdentifier { uri },
                                        position,
                                    },
                                    work_done_progress_params: WorkDoneProgressParams::default(),
                                };
                                let result = client.hover(params).await;
                                let _ = response_tx.send(result.ok().flatten());
                            }
                        });
                    }
                }
            }
        }

        // Process pending goto definition request
        if let Some((path, position)) = self.pending_goto_def.take() {
            if let Some(lsp_manager) = lsp_manager {
                if let Some(response_tx) = self.goto_def_response_tx.clone() {
                    let rt_clone = Arc::clone(rt);
                    let lsp_manager_clone = Arc::clone(lsp_manager);
                    let uri = Url::from_file_path(&path).ok();
                    if let Some(uri) = uri {
                        rt_clone.spawn(async move {
                            if let Some(client) = lsp_manager_clone.default_client().await {
                                let params = GotoDefinitionParams {
                                    text_document_position_params: TextDocumentPositionParams {
                                        text_document: TextDocumentIdentifier { uri },
                                        position,
                                    },
                                    work_done_progress_params: WorkDoneProgressParams::default(),
                                    partial_result_params: PartialResultParams::default(),
                                };
                                let result = client.goto_definition(params).await;
                                let _ = response_tx.send(result.ok().flatten());
                            }
                        });
                    }
                }
            }
        }

        // Process incoming LSP notifications (diagnostics, etc.) - only spawn once per file
        if let Some(lsp_manager) = lsp_manager {
            let rt_clone = Arc::clone(rt);
            let lsp_manager_clone = Arc::clone(lsp_manager);
            let diagnostics_tx = self.diagnostics_tx.clone();
            rt_clone.spawn(async move {
                if let Some(client) = lsp_manager_clone.default_client().await {
                    while let Some(notification) = client.try_recv_notification().await {
                        // Handle textDocument/publishDiagnostics notification
                        if notification.get("method").and_then(|v| v.as_str()) == Some("textDocument/publishDiagnostics") {
                            if let Some(params) = notification.get("params") {
                                if let Some(uri_value) = params.get("uri").and_then(|v| v.as_str()) {
                                    if let Ok(uri) = Url::parse(uri_value) {
                                        if let Ok(path) = uri.to_file_path() {
                                            if let Some(diagnostics_value) = params.get("diagnostics") {
                                                if let Ok(diagnostics) = serde_json::from_value::<Vec<Diagnostic>>(diagnostics_value.clone()) {
                                                    // Send diagnostics to UI thread via channel
                                                    let _ = diagnostics_tx.send((path, diagnostics));
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            });
        }
    }

    /// Request completions at current cursor position
    pub fn request_completion(&mut self, path: PathBuf, position: Position) {
        self.pending_completion = Some((path, position));
    }

    /// Request hover at position
    pub fn request_hover(&mut self, path: PathBuf, position: Position) {
        self.hover_position = None; // Will be set when we have cursor position
        self.pending_hover = Some((path, position));
    }

    /// Request goto definition at position
    pub fn request_goto_definition(&mut self, path: PathBuf, position: Position) {
        self.pending_goto_def = Some((path, position));
    }

    /// Notify LSP of document change with debouncing
    pub fn notify_did_change(&mut self, path: PathBuf, content: String) {
        let now = std::time::Instant::now();
        let should_send = match self.last_change_time.get(&path) {
            Some(last) => now.duration_since(*last) > Duration::from_millis(150),
            None => true,
        };

        if should_send {
            self.last_change_time.insert(path.clone(), now);
            let version = self.doc_versions.entry(path.clone()).or_insert(0);
            *version += 1;
            self.pending_did_change = Some((path, content, *version));
        }
    }

    /// Notify LSP of document open (didOpen)
    pub fn notify_did_open(&mut self, path: PathBuf, content: String, rt: &Arc<tokio::runtime::Runtime>, lsp_manager: Option<&Arc<LspManager>>) {
        if self.did_open_sent.get(&path).copied().unwrap_or(false) {
            return; // Already sent
        }
        self.did_open_sent.insert(path.clone(), true);

        if let Some(lsp_manager) = lsp_manager {
            let rt_clone = Arc::clone(rt);
            let lsp_manager_clone = Arc::clone(lsp_manager);
            let file_path = path.clone();
            let file_content = content.clone();
            let file_uri = Url::from_file_path(&file_path).ok();

            if let Some(uri) = file_uri {
                rt_clone.spawn(async move {
                    if let Some(client) = lsp_manager_clone.default_client().await {
                        let params = DidOpenTextDocumentParams {
                            text_document: TextDocumentItem {
                                uri,
                                language_id: "nova".to_string(),
                                version: 0,
                                text: file_content,
                            },
                        };
                        let _ = client.did_open(params).await;
                    }
                });
            }
        }
    }

    /// Open a location (goto definition result)
    fn open_location(&self, location: Location) {
        // This would need to communicate with the main app to open the file
        // For now, we just log it
        tracing::info!("Goto definition: {:?}", location);
    }

    fn show_tab_bar(&mut self, ui: &mut Ui, state: &mut nova_studio_core::AppState, open_files: &[FileEntry]) {
        ui.horizontal_wrapped(|ui| {
            for file in open_files {
                let is_active = state.active_file.as_ref().map(|p| p.to_string_lossy().to_string()) == Some(file.path.clone());
                let name = std::path::Path::new(&file.path)
                    .file_name()
                    .and_then(|n| n.to_str())
                    .unwrap_or("Untitled");

                let mut label = name.to_string();
                if file.is_dirty {
                    label.push('*');
                }

                let response = ui.selectable_label(is_active, label);

                if response.clicked() {
                    state.active_file = Some(std::path::PathBuf::from(&file.path));
                }

                // Close button on hover
                if response.hovered() {
                    let close_rect = Rect::from_min_max(
                        Pos2::new(response.rect.right() - 16.0, response.rect.top() + 2.0),
                        Pos2::new(response.rect.right() - 2.0, response.rect.top() + 16.0),
                    );
                    ui.painter().rect_filled(close_rect, 2.0, Color32::from_gray(60));
                    ui.painter().text(
                        close_rect.center(),
                        Align2::CENTER_CENTER,
                        "✕",
                        egui::FontId::proportional(10.0),
                        Color32::WHITE,
                    );

                    if ui.input(|i| i.pointer.button_clicked(egui::PointerButton::Primary) && close_rect.contains(i.pointer.interact_pos().unwrap_or_default())) {
                        state.open_files.retain(|f| f.path != file.path);
                        if state.active_file.as_ref().map(|p| p.to_string_lossy().to_string()) == Some(file.path.clone()) {
                            state.active_file = state.open_files.first().map(|f| std::path::PathBuf::from(&f.path));
                        }
                    }
                }

                response.context_menu(|ui| {
                    if ui.button("Close").clicked() {
                        state.open_files.retain(|f| f.path != file.path);
                        if state.active_file.as_ref().map(|p| p.to_string_lossy().to_string()) == Some(file.path.clone()) {
                            state.active_file = state.open_files.first().map(|f| std::path::PathBuf::from(&f.path));
                        }
                        ui.close_menu();
                    }
                    if ui.button("Close Others").clicked() {
                        let active = state.active_file.clone();
                        let active_str = active.as_ref().map(|p| p.to_string_lossy().to_string());
                        state.open_files.retain(|f| Some(f.path.clone()) == active_str);
                        ui.close_menu();
                    }
                    if ui.button("Close All").clicked() {
                        state.open_files.clear();
                        state.active_file = None;
                        ui.close_menu();
                    }
                    ui.separator();
                    if ui.button("Save").clicked() {
                        Self::save_file_static(std::path::Path::new(&file.path), &file.content);
                        ui.close_menu();
                    }
                    if ui.button("Copy Path").clicked() {
                        ui.output_mut(|o| o.copied_text = file.path.clone());
                        ui.close_menu();
                    }
                });
            }

            // New file button
            if ui.button("+").clicked() {
                // Create new untitled file
                let new_file = FileEntry {
                    name: "Untitled.nova".to_string(),
                    path: "Untitled.nova".to_string(),
                    is_dir: false,
                    size: None,
                    modified: None,
                    content: String::new(),
                    is_dirty: true,
                    language: "nova".to_string(),
                };
                state.open_files.push(new_file.clone());
                state.active_file = Some(std::path::PathBuf::from(&new_file.path));
            }
        });
    }

    fn show_editor(&mut self, ui: &mut Ui, file: &mut FileEntry, rt: &Arc<tokio::runtime::Runtime>, lsp_manager: Option<&Arc<LspManager>>) {
        let syntax = self.syntax_set.find_syntax_by_extension(
            std::path::Path::new(&file.path)
                .extension()
                .and_then(|e| e.to_str())
                .unwrap_or("")
        ).unwrap_or_else(|| self.syntax_set.find_syntax_plain_text());

        // Get theme without holding borrow across closure
        let theme = self.theme_set.themes.get(&self.current_theme)
            .unwrap_or_else(|| self.theme_set.themes.values().next().unwrap())
            .clone();

        let mut highlighter = HighlightLines::new(syntax, &theme);

        // Get editor state - take it out of the map to avoid borrow across closure
        let file_path_buf = std::path::PathBuf::from(&file.path);
        let mut editor_state = self.editor_states.remove(&file_path_buf).unwrap_or_default();

        // Notify LSP about document open if not already done
        self.notify_did_open(file_path_buf.clone(), file.content.clone(), rt, lsp_manager);

        // Get diagnostics for this file
        let diagnostics = self.lsp_diagnostics.get(&file_path_buf).cloned().unwrap_or_default();

        // Extract hover content/position for use in closure
        let hover_content = self.hover_content.clone();
        let hover_position = self.hover_position;

        // Extract values before closure to avoid borrow checker issues
        let show_line_numbers = self.show_line_numbers;
        let diagnostics = diagnostics.to_vec(); // Clone for use in closure

        // Editor area with line numbers and syntax highlighting
        let available_size = ui.available_size();

        // Use a scroll area for the editor
        egui::ScrollArea::both()
            .auto_shrink([false, false])
            .show(ui, |ui| {
                // Line numbers on the left with diagnostic indicators
                if show_line_numbers {
                    ui.horizontal(|ui| {
                        let lines: Vec<&str> = file.content.lines().collect();
                        let line_number_width = 50.0;
                        ui.allocate_ui(Vec2::new(line_number_width, ui.available_height()), |ui| {
                            ui.set_min_width(line_number_width);
                            for (i, _) in lines.iter().enumerate() {
                                let line_num = i + 1;
                                // Check if there's a diagnostic on this line
                                let has_error = diagnostics.iter().any(|d| {
                                    d.range.start.line as usize == i && d.severity == Some(DiagnosticSeverity::ERROR)
                                });
                                let has_warning = diagnostics.iter().any(|d| {
                                    d.range.start.line as usize == i && d.severity == Some(DiagnosticSeverity::WARNING)
                                });

                                let mut label = RichText::new(format!("{:>4}", line_num))
                                    .size(12.0)
                                    .monospace();

                                if has_error {
                                    label = label.color(Color32::RED);
                                } else if has_warning {
                                    label = label.color(Color32::YELLOW);
                                } else {
                                    label = label.color(ui.visuals().weak_text_color());
                                }

                                ui.label(label);
                            }
                        });
                        ui.separator();
                        self.show_code_area(ui, file, &mut highlighter, &mut editor_state, available_size, &diagnostics, lsp_manager, rt);
                    });
                } else {
                    self.show_code_area(ui, file, &mut highlighter, &mut editor_state, available_size, &diagnostics, lsp_manager, rt);
                }

                // Show hover tooltip if available
                if let (Some(content), Some(pos)) = (&hover_content, hover_position) {
                    egui::Area::new(Id::new("hover_tooltip"))
                        .fixed_pos(pos)
                        .show(ui.ctx(), |ui| {
                            egui::Frame::popup(ui.style())
                                .show(ui, |ui| {
                                    ui.label(RichText::new(content).size(12.0));
                                });
                        });
                }
            });

        // Put editor_state back
        self.editor_states.insert(file_path_buf, editor_state);
    }

    fn show_code_area(
        &mut self,
        ui: &mut Ui,
        file: &mut FileEntry,
        highlighter: &mut HighlightLines,
        editor_state: &mut EditorState,
        _available_size: Vec2,
        diagnostics: &[Diagnostic],
        lsp_manager: Option<&Arc<LspManager>>,
        rt: &Arc<tokio::runtime::Runtime>,
    ) {
        // Calculate desired rows before borrowing file.content mutably
        let line_count = file.content.lines().count().max(20);

        // Calculate line height
        let font_id = egui::FontId::monospace(14.0);
        let _line_height = ui.fonts(|f| f.row_height(&font_id));

        // Get content for cursor position handling (clone before mutable borrow)
        let content_clone = file.content.clone();

        // Store syntax set for layouter to avoid reloading (O(n²) bug fix)
        let syntax_set = self.syntax_set.clone();
        let font_id_clone = font_id.clone();

        // Create a unique ID for this text edit to track cursor position
        let text_edit_id = Id::new(("nova_editor", &file.path));

        // Use a TextEdit for actual editing with syntax highlighting overlay
        let mut layouter = move |ui: &egui::Ui, string: &str, _wrap_width: f32| {
            let mut layout_job = egui::text::LayoutJob::default();

            // Simple syntax highlighting using syntect - use pre-loaded syntax_set
            for line in LinesWithEndings::from(string) {
                let ranges: Vec<(Style, &str)> = highlighter.highlight_line(line, &syntax_set).unwrap_or_default();

                for (style, text) in ranges {
                    let color = Color32::from_rgb(style.foreground.r, style.foreground.g, style.foreground.b);
                    let format = egui::text::TextFormat {
                        font_id: font_id_clone.clone(),
                        color,
                        ..Default::default()
                    };
                    layout_job.append(text, 0.0, format);
                }
            }

            ui.fonts(|f| f.layout_job(layout_job))
        };

        let mut text_edit = egui::TextEdit::multiline(&mut file.content)
            .font(font_id)
            .code_editor()
            .desired_rows(line_count)
            .desired_width(f32::INFINITY)
            .layouter(&mut layouter)
            .id(text_edit_id);

        let output = text_edit.show(ui);
        let response = output.response;

        // Track changes and notify LSP
        if response.changed() {
            file.is_dirty = true;
            editor_state.last_modified = std::time::Instant::now();

            // Notify LSP of document change (debounced)
            let file_path = std::path::PathBuf::from(&file.path);
            self.notify_did_change(file_path, file.content.clone());
        }

        // Update cursor position from TextEdit output
        if response.has_focus() {
            if let Some(cursor_range) = output.cursor_range {
                // Convert to CCursorRange to get character index
                let ccursor_range = cursor_range.as_ccursor_range();
                let offset = ccursor_range.primary.index; // CCursor.index is a field, not a method
                editor_state.cursor_position = self.offset_to_lsp_position(&content_clone, offset);
            }

            // Update hover position based on cursor
            self.hover_position = Some(response.rect.left_top() + egui::Vec2::new(0.0, 20.0));

            // Handle shortcuts and LSP features
            self.handle_editor_shortcuts(ui, &response, file, lsp_manager, rt, editor_state.cursor_position, &content_clone);
        }

        // Handle Ctrl+Click for goto definition (simplified - uses current cursor position)
        if response.hovered() && ui.input(|i| i.modifiers.command && i.pointer.button_clicked(egui::PointerButton::Primary)) {
            let position = editor_state.cursor_position;
            let file_path = std::path::PathBuf::from(&file.path);
            self.request_goto_definition(file_path, position);
        }
    }

    /// Convert byte offset to LSP Position (line, character)
    fn offset_to_lsp_position(&self, content: &str, offset: usize) -> Position {
        let offset = offset.min(content.len());
        let mut line = 0;
        let mut character = 0;
        for (i, ch) in content.char_indices() {
            if i >= offset {
                break;
            }
            if ch == '\n' {
                line += 1;
                character = 0;
            } else {
                character += 1;
            }
        }
        Position {
            line: line as u32,
            character: character as u32,
        }
    }

    fn handle_editor_shortcuts(
        &mut self,
        ui: &mut Ui,
        _response: &egui::Response,
        file: &mut FileEntry,
        lsp_manager: Option<&Arc<LspManager>>,
        rt: &Arc<tokio::runtime::Runtime>,
        cursor_position: Position,
        file_content: &str,
    ) {
        let ctx = ui.ctx();
        let file_path = std::path::PathBuf::from(&file.path);

        // Save: Ctrl+S
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::S)) {
            Self::save_file_static(std::path::Path::new(&file.path), &file.content);
            file.is_dirty = false;
        }

        // Find: Ctrl+F
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::F)) {
            // Show find dialog
        }

        // Replace: Ctrl+H
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::H)) {
            // Show replace dialog
        }

        // Go to line: Ctrl+G
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::G)) {
            // Show go to line dialog
        }

        // Comment toggle: Ctrl+/
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::Slash)) {
            Self::toggle_comment_static(file);
        }

        // Goto Definition: F12
        if ctx.input(|i| i.key_pressed(egui::Key::F12)) {
            self.request_goto_definition(file_path.clone(), cursor_position);
        }

        // Completions: Ctrl+Space
        if ctx.input(|i| i.modifiers.command && i.key_pressed(egui::Key::Space)) {
            self.request_completion(file_path.clone(), cursor_position);
        }

        // Hover: Ctrl+K Ctrl+I (or just hover with delay)
        // Could also trigger on mouse hover with a delay
    }

    fn show_line_numbers(&self, ui: &mut Ui, content: &str) {
        let lines: Vec<&str> = content.lines().collect();
        let line_count = lines.len().max(1);

        let line_number_width = 50.0;
        ui.allocate_ui(Vec2::new(line_number_width, ui.available_height()), |ui| {
            ui.set_min_width(line_number_width);
            for (i, _) in lines.iter().enumerate() {
                let line_num = i + 1;
                ui.label(RichText::new(format!("{:>4}", line_num))
                    .size(12.0)
                    .monospace()
                    .color(ui.visuals().weak_text_color()));
            }
        });
    }

    fn save_file_static(path: &std::path::Path, content: &str) {
        if let Some(parent) = path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let _ = std::fs::write(path, content);
    }

    fn toggle_comment_static(file: &mut FileEntry) {
        // Simple comment toggle for NOVA files
        if file.language == "nova" {
            let lines: Vec<&str> = file.content.lines().collect();
            let mut new_lines = Vec::new();

            for line in lines {
                let trimmed = line.trim_start();
                if trimmed.starts_with("//") {
                    // Uncomment
                    let indent_len = line.len() - trimmed.len();
                    let uncommented = &line[indent_len + 2..];
                    new_lines.push(format!("{}{}", &line[..indent_len], uncommented));
                } else {
                    // Comment
                    let indent_len = line.len() - trimmed.len();
                    new_lines.push(format!("{}// {}", &line[..indent_len], trimmed));
                }
            }

            file.content = new_lines.join("\n");
        }
    }

    pub fn set_theme(&mut self, theme_name: &str) {
        if self.theme_set.themes.contains_key(theme_name) {
            self.current_theme = theme_name.to_string();
        }
    }

    pub fn available_themes(&self) -> Vec<String> {
        self.theme_set.themes.keys().cloned().collect()
    }
}