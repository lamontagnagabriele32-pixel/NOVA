package dev.nova.devtools.ui;

import dev.nova.devtools.editor.NovaSyntaxEditor;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.input.*;
import javafx.scene.web.WebView;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * Bottom panel with tabs for Terminal, Problems, Output, Debug Console, Package Manager, etc.
 * VS Code-style panel at the bottom of the IDE.
 */
public class BottomPanel {

    public enum PanelType {
        TERMINAL("Terminal"),
        PROBLEMS("Problems"),
        OUTPUT("Output"),
        DEBUG_CONSOLE("Debug Console"),
        PACKAGE_MANAGER("Package Manager"),
        TEMPLATE_MANAGER("Template Manager"),
        GUI_DESIGNER("GUI Designer"),
        WIKI("Wiki"),
        PLUGIN_MANAGER("Plugin Manager"),
        SETTINGS("Settings");

        public final String title;

        PanelType(String title) {
            this.title = title;
        }
    }

    private final VBox root = new VBox();
    private final TabPane tabPane = new TabPane();
    private final Map<PanelType, PanelContent> panels = new EnumMap<>(PanelType.class);
    private PanelType currentPanel = PanelType.OUTPUT;
    private final BooleanProperty visible = new SimpleBooleanProperty(true);

    // Terminal process
    private Process terminalProcess;
    private BufferedWriter terminalWriter;
    private Thread terminalReaderThread;
    private final StringBuilder terminalBuffer = new StringBuilder();
    private final Path terminalWorkingDir;

    public BottomPanel() {
        this.terminalWorkingDir = Paths.get(System.getProperty("user.dir"));
        initialize();
    }

    private void initialize() {
        root.getStyleClass().add("bottom-panel-root");
        root.setPrefHeight(200);
        root.setMinHeight(100);
        root.setMaxHeight(600);

        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabPane.getStyleClass().add("bottom-tab-pane");

        // Initialize all panels
        initializePanels();

        // Add tabs to tab pane
        for (PanelContent pc : panels.values()) {
            tabPane.getTabs().add(pc.tab);
        }

        root.getChildren().add(tabPane);
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        // Default to output panel
        showPanel(PanelType.OUTPUT);
    }

    private void initializePanels() {
        panels.put(PanelType.TERMINAL, new TerminalPanelContent());
        panels.put(PanelType.PROBLEMS, new ProblemsPanelContent());
        panels.put(PanelType.OUTPUT, new OutputPanelContent());
        panels.put(PanelType.DEBUG_CONSOLE, new DebugConsolePanelContent());
        panels.put(PanelType.PACKAGE_MANAGER, new PackageManagerPanelContent());
        panels.put(PanelType.TEMPLATE_MANAGER, new TemplateManagerPanelContent());
        panels.put(PanelType.GUI_DESIGNER, new GUIDesignerPanelContent());
        panels.put(PanelType.WIKI, new WikiPanelContent());
        panels.put(PanelType.PLUGIN_MANAGER, new PluginManagerPanelContent());
        panels.put(PanelType.SETTINGS, new SettingsPanelContent());
    }

    private void showPanel(PanelType type) {
        currentPanel = type;
        tabPane.getSelectionModel().select(panels.get(type).tab);
    }

    public void showTerminal() { showPanel(PanelType.TERMINAL); }
    public void showProblems() { showPanel(PanelType.PROBLEMS); }
    public void showOutput() { showPanel(PanelType.OUTPUT); }
    public void showDebugConsole() { showPanel(PanelType.DEBUG_CONSOLE); }
    public void showPackageManager() { showPanel(PanelType.PACKAGE_MANAGER); }
    public void showTemplateManager() { showPanel(PanelType.TEMPLATE_MANAGER); }
    public void showGUIDesigner() { showPanel(PanelType.GUI_DESIGNER); }
    public void showWiki() { showPanel(PanelType.WIKI); }
    public void showPluginManager() { showPanel(PanelType.PLUGIN_MANAGER); }
    public void showSettings() { showPanel(PanelType.SETTINGS); }

    public void clearOutput() {
        ((OutputPanelContent) panels.get(PanelType.OUTPUT)).clear();
    }

    public void appendOutput(String text) {
        ((OutputPanelContent) panels.get(PanelType.OUTPUT)).append(text);
    }

    public void clearProblems() {
        ((ProblemsPanelContent) panels.get(PanelType.PROBLEMS)).clear();
    }

    public void addProblem(EditorArea.Diagnostic diagnostic) {
        ((ProblemsPanelContent) panels.get(PanelType.PROBLEMS)).addProblem(diagnostic);
    }

    public TerminalPanelContent getTerminal() {
        return (TerminalPanelContent) panels.get(PanelType.TERMINAL);
    }

    public void setVisible(boolean visible) {
        this.visible.set(visible);
        root.setVisible(visible);
        root.setManaged(visible);
    }

    public boolean isVisible() {
        return visible.get();
    }

    public BooleanProperty visibleProperty() {
        return visible;
    }

    public VBox getRoot() {
        return root;
    }

    // Abstract panel content
    private abstract class PanelContent {
        final Tab tab;
        final VBox content;

        PanelContent(String title) {
            this.tab = new Tab(title);
            this.tab.setClosable(false);
            this.content = new VBox();
            this.content.setFillWidth(true);
            this.tab.setContent(content);
        }

        void refresh() {}
    }

    // Terminal Panel
    class TerminalPanelContent extends PanelContent {
        private final TextArea output = new TextArea();
        private final TextField input = new TextField();
        private final HBox inputBox = new HBox();
        private final Label promptLabel = new Label("$ ");

        TerminalPanelContent() {
            super("TERMINAL");

            output.setEditable(false);
            output.setWrapText(true);
            output.getStyleClass().add("terminal-output");
            output.setFont(javafx.scene.text.Font.font("JetBrains Mono", 12));

            input.getStyleClass().add("terminal-input");
            input.setFont(javafx.scene.text.Font.font("JetBrains Mono", 12));
            input.setOnAction(e -> executeCommand(input.getText()));

            promptLabel.getStyleClass().add("terminal-prompt");

            inputBox.getChildren().addAll(promptLabel, input);
            inputBox.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(input, Priority.ALWAYS);

            content.getChildren().addAll(output, inputBox);
            VBox.setVgrow(output, Priority.ALWAYS);

            // Start terminal
            startTerminal();
        }

        private void startTerminal() {
            try {
                String shell = System.getProperty("os.name").toLowerCase().contains("win") ? "cmd.exe" : "bash";
                ProcessBuilder pb = new ProcessBuilder(shell);
                pb.directory(terminalWorkingDir.toFile());
                pb.redirectErrorStream(true);

                terminalProcess = pb.start();
                terminalWriter = new BufferedWriter(new OutputStreamWriter(terminalProcess.getOutputStream()));

                terminalReaderThread = new Thread(() -> {
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(terminalProcess.getInputStream()))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            final String outputLine = line;
                            javafx.application.Platform.runLater(() -> {
                                output.appendText(outputLine + "\n");
                                // Auto-scroll
                                output.setScrollTop(Double.MAX_VALUE);
                            });
                        }
                    } catch (IOException e) {
                        // Terminal closed
                    }
                });
                terminalReaderThread.setDaemon(true);
                terminalReaderThread.start();

                output.appendText("Terminal started at " + terminalWorkingDir + "\n$ ");
            } catch (IOException e) {
                output.appendText("Failed to start terminal: " + e.getMessage() + "\n");
            }
        }

        public void executeCommand(String command) {
            if (terminalWriter == null) return;

            output.appendText(command + "\n");
            input.clear();

            try {
                terminalWriter.write(command + "\n");
                terminalWriter.flush();
            } catch (IOException e) {
                output.appendText("Error: " + e.getMessage() + "\n$ ");
            }
        }

        public void setWorkingDir(Path dir) {
            // Would need to restart terminal
        }

        @Override
        void refresh() {
            input.requestFocus();
        }
    }

    // Problems Panel
    class ProblemsPanelContent extends PanelContent {
        private final TableView<ProblemItem> table = new TableView<>();
        private final ObservableList<ProblemItem> items = FXCollections.observableArrayList();

        ProblemsPanelContent() {
            super("PROBLEMS");

            TableColumn<ProblemItem, String> severityCol = new TableColumn<>("");
            severityCol.setCellValueFactory(cell -> cell.getValue().severityProperty());
            severityCol.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        setText(item);
                    }
                }
            });
            severityCol.setPrefWidth(30);
            severityCol.setResizable(false);

            TableColumn<ProblemItem, String> messageCol = new TableColumn<>("Message");
            messageCol.setCellValueFactory(cell -> cell.getValue().messageProperty());
            messageCol.setPrefWidth(400);

            TableColumn<ProblemItem, String> fileCol = new TableColumn<>("File");
            fileCol.setCellValueFactory(cell -> cell.getValue().fileProperty());
            fileCol.setPrefWidth(200);

            TableColumn<ProblemItem, Integer> lineCol = new TableColumn<>("Line");
            lineCol.setCellValueFactory(cell -> cell.getValue().lineProperty().asObject());
            lineCol.setPrefWidth(60);

            table.getColumns().addAll(severityCol, messageCol, fileCol, lineCol);
            table.setItems(items);
            table.getStyleClass().add("problems-table");
            table.setPlaceholder(new Label("No problems found"));

            table.setRowFactory(tv -> new TableRow<>() {
                @Override
                protected void updateItem(ProblemItem item, boolean empty) {
                    super.updateItem(item, empty);
                    if (item != null) {
                        setOnMouseClicked(e -> {
                            if (e.getClickCount() == 2) {
                                // Open file at line
                            }
                        });
                    }
                }
            });

            content.getChildren().add(table);
            VBox.setVgrow(table, Priority.ALWAYS);
        }

        void addProblem(EditorArea.Diagnostic diagnostic) {
            String severityIcon = switch (diagnostic.getSeverity()) {
                case ERROR -> "✗";
                case WARNING -> "⚠";
                case INFO -> "ℹ";
                case HINT -> "💡";
            };

            Path filePath = Paths.get(diagnostic.getFile());
            String fileName = filePath.getFileName().toString();

            items.add(new ProblemItem(
                severityIcon,
                diagnostic.getMessage(),
                fileName,
                diagnostic.getLine()
            ));
        }

        void clear() {
            items.clear();
        }

        @Override
        void refresh() {}
    }

    public static class ProblemItem {
        private final StringProperty severity = new SimpleStringProperty();
        private final StringProperty message = new SimpleStringProperty();
        private final StringProperty file = new SimpleStringProperty();
        private final IntegerProperty line = new SimpleIntegerProperty();

        public ProblemItem(String severity, String message, String file, int line) {
            this.severity.set(severity);
            this.message.set(message);
            this.file.set(file);
            this.line.set(line);
        }

        public StringProperty severityProperty() { return severity; }
        public StringProperty messageProperty() { return message; }
        public StringProperty fileProperty() { return file; }
        public IntegerProperty lineProperty() { return line; }
    }

    // Output Panel
    class OutputPanelContent extends PanelContent {
        private final TextArea output = new TextArea();

        OutputPanelContent() {
            super("OUTPUT");

            output.setEditable(false);
            output.setWrapText(true);
            output.getStyleClass().add("output-area");
            output.setFont(javafx.scene.text.Font.font("JetBrains Mono", 11));

            content.getChildren().add(output);
            VBox.setVgrow(output, Priority.ALWAYS);
        }

        void append(String text) {
            output.appendText(text);
            output.setScrollTop(Double.MAX_VALUE);
        }

        void clear() {
            output.clear();
        }

        @Override
        void refresh() {}
    }

    // Debug Console Panel
    class DebugConsolePanelContent extends PanelContent {
        private final TextArea output = new TextArea();
        private final TextField input = new TextField();

        DebugConsolePanelContent() {
            super("DEBUG CONSOLE");

            output.setEditable(false);
            output.setWrapText(true);
            output.getStyleClass().add("debug-output");

            input.setPromptText("Debug expression...");
            input.setOnAction(e -> {
                output.appendText("> " + input.getText() + "\n");
                output.appendText("[Debug evaluation not implemented]\n");
                input.clear();
            });

            HBox inputBox = new HBox(new Label("> "), input);
            HBox.setHgrow(input, Priority.ALWAYS);

            content.getChildren().addAll(output, inputBox);
            VBox.setVgrow(output, Priority.ALWAYS);
        }

        @Override
        void refresh() {}
    }

    // Package Manager Panel
    class PackageManagerPanelContent extends PanelContent {
        private final TextField searchField = new TextField();
        private final ListView<String> packages = new ListView<>();
        private final Button refreshBtn = new Button("Refresh");
        private final Button installBtn = new Button("Install Selected");

        PackageManagerPanelContent() {
            super("PACKAGE MANAGER");

            searchField.setPromptText("Search packages...");

            HBox toolbar = new HBox(10, searchField, refreshBtn, installBtn);
            toolbar.setPadding(new Insets(10));

            packages.getStyleClass().add("package-list");
            packages.setPlaceholder(new Label("No packages found. Click Refresh to load."));

            refreshBtn.setOnAction(e -> refreshPackages());
            installBtn.setOnAction(e -> installSelected());

            content.getChildren().addAll(toolbar, packages);
            VBox.setVgrow(packages, Priority.ALWAYS);
        }

        private void refreshPackages() {
            packages.getItems().clear();
            packages.getItems().add("Loading packages from CurseForge...");

            // In real implementation, use CurseForgeClient
            new Thread(() -> {
                try {
                    Thread.sleep(1000);
                    javafx.application.Platform.runLater(() -> {
                        packages.getItems().clear();
                        packages.getItems().addAll(
                            "nova-core - Core NOVA API",
                            "nova-utils - Utility functions",
                            "nova-gui - GUI framework",
                            "nova-network - Networking library",
                            "nova-storage - Data storage"
                        );
                    });
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }).start();
        }

        private void installSelected() {
            String selected = packages.getSelectionModel().getSelectedItem();
            if (selected != null) {
                // Install package
            }
        }

        @Override
        void refresh() {
            refreshPackages();
        }
    }

    // Template Manager Panel
    class TemplateManagerPanelContent extends PanelContent {
        private final ListView<String> templates = new ListView<>();

        TemplateManagerPanelContent() {
            super("TEMPLATE MANAGER");

            templates.getItems().addAll(
                "Basic Mod - Simple item and block",
                "Advanced Mod - Multiple content types",
                "Empty Mod - Minimal structure",
                "Library Mod - For dependencies"
            );
            templates.setPlaceholder(new Label("No templates available"));

            content.getChildren().add(templates);
            VBox.setVgrow(templates, Priority.ALWAYS);
        }

        @Override
        void refresh() {}
    }

    // GUI Designer Panel
    class GUIDesignerPanelContent extends PanelContent {
        GUIDesignerPanelContent() {
            super("GUI DESIGNER");

            Label label = new Label("GUI Designer\n\nVisual GUI designer for in-game interfaces.\nDrag and drop components to create custom screens.");
            label.setStyle("-fx-text-fill: #94a3b8; -fx-padding: 20;");
            label.setAlignment(Pos.CENTER);

            content.getChildren().add(label);
            VBox.setVgrow(label, Priority.ALWAYS);
        }

        @Override
        void refresh() {}
    }

    // Wiki Panel
    class WikiPanelContent extends PanelContent {
        private final WebView webView = new WebView();

        WikiPanelContent() {
            super("WIKI");

            webView.getEngine().loadContent("""
                <html>
                <body style="background:#0f172a;color:#f8fafc;font-family:sans-serif;padding:20px;">
                    <h1>Nova Studio Documentation</h1>
                    <h2>Getting Started</h2>
                    <p>Welcome to Nova Studio! This is the official IDE for NOVA mod development.</p>
                    <h2>Key Features</h2>
                    <ul>
                        <li>Syntax highlighting for .nova files</li>
                        <li>Project management and templates</li>
                        <li>Integrated build and run system</li>
                        <li>Live hot reloading</li>
                        <li>Package manager with CurseForge integration</li>
                        <li>GUI designer for in-game interfaces</li>
                    </ul>
                    <h2>NOVA Language</h2>
                    <p>NOVA is a domain-specific language for Minecraft modding.</p>
                    <pre style="background:#1e293b;padding:10px;border-radius:4px;">
mod "mymod" {
    name = "My Mod"
    version = "1.0.0"
}

item my_item {
    name = "My Item"
    texture = "mymod:item/my_item"
}

on game_start() {
    log("Mod loaded!")
}
                    </pre>
                </body>
                </html>
                """);

            content.getChildren().add(webView);
            VBox.setVgrow(webView, Priority.ALWAYS);
        }

        @Override
        void refresh() {}
    }

    // Plugin Manager Panel
    class PluginManagerPanelContent extends PanelContent {
        private final ListView<String> plugins = new ListView<>();

        PluginManagerPanelContent() {
            super("PLUGIN MANAGER");

            plugins.getItems().addAll(
                "Nova Language Support (built-in)",
                "Nova Debugger (built-in)",
                "Git Integration (built-in)",
                "Minecraft Asset Viewer (built-in)"
            );
            plugins.setPlaceholder(new Label("No plugins installed"));

            content.getChildren().add(plugins);
            VBox.setVgrow(plugins, Priority.ALWAYS);
        }

        @Override
        void refresh() {}
    }

    // Settings Panel
    class SettingsPanelContent extends PanelContent {
        private final dev.nova.devtools.config.Settings settings = dev.nova.devtools.config.Settings.getInstance();

        SettingsPanelContent() {
            super("SETTINGS");

            ScrollPane scroll = new ScrollPane();
            VBox settingsContent = new VBox(20);
            settingsContent.setPadding(new Insets(20));

            // Editor settings
            settingsContent.getChildren().add(createSection("Editor", createEditorSettings()));

            // Terminal settings
            settingsContent.getChildren().add(createSection("Terminal", createTerminalSettings()));

            // Appearance settings
            settingsContent.getChildren().add(createSection("Appearance", createAppearanceSettings()));

            scroll.setContent(settingsContent);
            scroll.setFitToWidth(true);
            scroll.getStyleClass().add("settings-scroll");

            content.getChildren().add(scroll);
            VBox.setVgrow(scroll, Priority.ALWAYS);
        }

        private VBox createSection(String title, VBox content) {
            VBox section = new VBox(10);
            Label titleLabel = new Label(title);
            titleLabel.getStyleClass().add("settings-section-title");
            section.getChildren().addAll(titleLabel, new Separator(), content);
            return section;
        }

        private VBox createEditorSettings() {
            VBox box = new VBox(10);

            CheckBox lineNumbers = new CheckBox("Show Line Numbers");
            lineNumbers.selectedProperty().bindBidirectional(settings.showLineNumbers);

            CheckBox wordWrap = new CheckBox("Word Wrap");
            wordWrap.selectedProperty().bindBidirectional(settings.wordWrap);

            CheckBox autoComplete = new CheckBox("Auto Complete");
            autoComplete.selectedProperty().bindBidirectional(settings.autoComplete);

            CheckBox bracketMatching = new CheckBox("Bracket Matching");
            bracketMatching.selectedProperty().bindBidirectional(settings.bracketMatching);

            HBox tabSizeBox = new HBox(10, new Label("Tab Size:"));
            TextField tabSizeField = new TextField(String.valueOf(settings.tabSize.get()));
            tabSizeField.setPrefWidth(60);
            tabSizeField.textProperty().addListener((obs, old, newVal) -> {
                try {
                    int val = Integer.parseInt(newVal);
                    if (val >= 1 && val <= 16) settings.tabSize.set(val);
                } catch (NumberFormatException ignored) {}
            });
            settings.tabSize.addListener((obs, old, newVal) -> tabSizeField.setText(String.valueOf(newVal)));
            tabSizeBox.getChildren().add(tabSizeField);

            CheckBox insertSpaces = new CheckBox("Insert Spaces");
            insertSpaces.selectedProperty().bindBidirectional(settings.insertSpaces);

            box.getChildren().addAll(lineNumbers, wordWrap, autoComplete, bracketMatching, tabSizeBox, insertSpaces);
            return box;
        }

        private VBox createTerminalSettings() {
            VBox box = new VBox(10);

            HBox shellBox = new HBox(10, new Label("Shell:"), new TextField());
            ((TextField) shellBox.getChildren().get(1)).textProperty().bindBidirectional(settings.shell);

            HBox fontSizeBox = new HBox(10, new Label("Font Size:"));
            TextField terminalFontSizeField = new TextField(String.valueOf(settings.terminalFontSize.get()));
            terminalFontSizeField.setPrefWidth(60);
            terminalFontSizeField.textProperty().addListener((obs, old, newVal) -> {
                try {
                    int val = Integer.parseInt(newVal);
                    if (val >= 8 && val <= 24) settings.terminalFontSize.set(val);
                } catch (NumberFormatException ignored) {}
            });
            settings.terminalFontSize.addListener((obs, old, newVal) -> terminalFontSizeField.setText(String.valueOf(newVal)));
            fontSizeBox.getChildren().add(terminalFontSizeField);

            box.getChildren().addAll(shellBox, fontSizeBox);
            return box;
        }

        private VBox createAppearanceSettings() {
            VBox box = new VBox(10);

            ComboBox<String> themeCombo = new ComboBox<>(FXCollections.observableArrayList("dark", "light"));
            themeCombo.valueProperty().bindBidirectional(settings.theme);
            themeCombo.setOnAction(e -> {
                dev.nova.devtools.util.ThemeManager.getInstance().setTheme(
                    dev.nova.devtools.util.ThemeManager.Theme.valueOf(settings.theme.get().toUpperCase())
                );
                dev.nova.devtools.util.ThemeManager.getInstance().applyTheme(root.getScene());
            });

            HBox themeBox = new HBox(10, new Label("Theme:"), themeCombo);

            HBox fontFamilyBox = new HBox(10, new Label("Font Family:"), new TextField());
            ((TextField) fontFamilyBox.getChildren().get(1)).textProperty().bindBidirectional(settings.fontFamily);

            HBox fontSizeBox = new HBox(10, new Label("Font Size:"));
            TextField fontSizeField = new TextField(String.valueOf(settings.fontSize.get()));
            fontSizeField.setPrefWidth(60);
            fontSizeField.textProperty().addListener((obs, old, newVal) -> {
                try {
                    int val = Integer.parseInt(newVal);
                    if (val >= 8 && val <= 24) settings.fontSize.set(val);
                } catch (NumberFormatException ignored) {}
            });
            settings.fontSize.addListener((obs, old, newVal) -> fontSizeField.setText(String.valueOf(newVal)));
            fontSizeBox.getChildren().add(fontSizeField);

            box.getChildren().addAll(themeBox, fontFamilyBox, fontSizeBox);
            return box;
        }

        @Override
        void refresh() {}
    }
}