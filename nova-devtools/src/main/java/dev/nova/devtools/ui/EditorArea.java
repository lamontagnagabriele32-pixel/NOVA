package dev.nova.devtools.ui;

import dev.nova.devtools.Project;
import dev.nova.devtools.editor.NovaSyntaxEditor;
import dev.nova.devtools.lsp.NovaLspClient;
import javafx.application.Platform;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.concurrent.CompletableFuture;

/**
 * Central editor area with tabbed file editing.
 * Supports multiple open files, syntax highlighting, and editor features.
 */
public class EditorArea {

    private final StackPane root = new StackPane();
    private final TabPane tabPane = new TabPane();
    private final VBox welcomeScreen = new VBox();

    private Project currentProject;
    private final Map<Tab, EditorTab> tabMap = new HashMap<>();
    private final ObservableList<EditorTab> openTabs = FXCollections.observableArrayList();

    private Consumer<Path> fileOpenedHandler;
    private Consumer<Path> fileSavedHandler;
    private Runnable contentChangedHandler;

    public EditorArea() {
        initialize();
    }

    private void initialize() {
        root.getStyleClass().add("editor-area-root");

        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.SELECTED_TAB);
        tabPane.getStyleClass().add("editor-tab-pane");

        // Welcome screen
        setupWelcomeScreen();

        // Show welcome screen initially
        root.getChildren().add(welcomeScreen);

        // Tab close handler - listen to tabs list changes
        tabPane.getTabs().addListener((javafx.collections.ListChangeListener<Tab>) change -> {
            while (change.next()) {
                if (change.wasRemoved()) {
                    for (Tab tab : change.getRemoved()) {
                        EditorTab editorTab = tabMap.remove(tab);
                        if (editorTab != null) {
                            openTabs.remove(editorTab);
                            if (editorTab.isModified() && !editorTab.isUntitled()) {
                                // Ask to save
                            }
                            // Shutdown LSP client for this tab
                            editorTab.shutdownLsp();
                        }
                    }
                    if (tabPane.getTabs().isEmpty()) {
                        showWelcomeScreen();
                    }
                }
            }
        });
    }

    private void setupWelcomeScreen() {
        welcomeScreen.getStyleClass().add("welcome-screen");
        welcomeScreen.setAlignment(Pos.CENTER);
        welcomeScreen.setSpacing(20);
        welcomeScreen.setPadding(new Insets(40));

        Label title = new Label("Nova Studio");
        title.getStyleClass().add("welcome-title");

        Label subtitle = new Label("The Official IDE for NOVA Mod Development");
        subtitle.getStyleClass().add("welcome-subtitle");

        VBox buttons = new VBox(10);
        buttons.setAlignment(Pos.CENTER);

        Button newProjectBtn = new Button("Create New Project");
        newProjectBtn.getStyleClass().addAll("welcome-button", "primary");
        newProjectBtn.setOnAction(e -> {
            if (fileOpenedHandler != null) {
                // Trigger new project dialog
            }
        });

        Button openProjectBtn = new Button("Open Existing Project");
        openProjectBtn.getStyleClass().add("welcome-button");
        openProjectBtn.setOnAction(e -> {
            // Trigger open project dialog
        });

        Button openExamplesBtn = new Button("Open Examples");
        openExamplesBtn.getStyleClass().add("welcome-button");
        openExamplesBtn.setOnAction(e -> {
            // Open examples folder
        });

        buttons.getChildren().addAll(newProjectBtn, openProjectBtn, openExamplesBtn);

        // Recent projects
        VBox recentBox = new VBox(5);
        recentBox.setAlignment(Pos.CENTER);
        Label recentLabel = new Label("Recent Projects");
        recentLabel.getStyleClass().add("welcome-section-title");
        recentBox.getChildren().add(recentLabel);

        welcomeScreen.getChildren().addAll(title, subtitle, buttons, recentBox);
    }

    public void showWelcomeScreen() {
        root.getChildren().clear();
        root.getChildren().add(welcomeScreen);
    }

    public void setProject(Project project) {
        this.currentProject = project;
        if (project != null) {
            root.getChildren().clear();
            root.getChildren().add(tabPane);
        }
    }

    public void clearProject() {
        this.currentProject = null;
        closeAllTabs();
        showWelcomeScreen();
    }

    public void openFile(Path file) {
        // Check if already open
        for (Map.Entry<Tab, EditorTab> entry : tabMap.entrySet()) {
            if (entry.getValue().getFile().equals(file)) {
                tabPane.getSelectionModel().select(entry.getKey());
                return;
            }
        }

        try {
            String content = Files.readString(file);
            EditorTab editorTab = new EditorTab(file, content);

            Tab tab = new Tab(file.getFileName().toString());
            tab.setTooltip(new Tooltip(file.toString()));
            tab.setContextMenu(createTabContextMenu(tab, file));

            tab.setContent(editorTab.editor);
            tabMap.put(tab, editorTab);
            openTabs.add(editorTab);

            tabPane.getTabs().add(tab);
            tabPane.getSelectionModel().select(tab);

            if (root.getChildren().contains(welcomeScreen)) {
                root.getChildren().clear();
                root.getChildren().add(tabPane);
            }

            if (fileOpenedHandler != null) {
                fileOpenedHandler.accept(file);
            }
        } catch (Exception e) {
            showError("Failed to open file", e.getMessage());
        }
    }

    private ContextMenu createTabContextMenu(Tab tab, Path file) {
        ContextMenu menu = new ContextMenu();

        MenuItem save = new MenuItem("Save");
        save.setOnAction(e -> saveTab(tab));

        MenuItem saveAs = new MenuItem("Save As...");
        saveAs.setOnAction(e -> saveTabAs(tab));

        MenuItem close = new MenuItem("Close");
        close.setOnAction(e -> tabPane.getTabs().remove(tab));

        MenuItem closeOthers = new MenuItem("Close Others");
        closeOthers.setOnAction(e -> closeOtherTabs(tab));

        MenuItem closeAll = new MenuItem("Close All");
        closeAll.setOnAction(e -> closeAllTabs());

        MenuItem copyPath = new MenuItem("Copy Path");
        copyPath.setOnAction(e -> {
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(
                java.util.Collections.singletonMap(javafx.scene.input.DataFormat.FILES, java.util.Collections.singletonList(file.toFile()))
            );
        });

        MenuItem revealInExplorer = new MenuItem("Reveal in Explorer");
        revealInExplorer.setOnAction(e -> {
            try {
                java.awt.Desktop.getDesktop().open(file.getParent().toFile());
            } catch (Exception ex) {
                // Ignore
            }
        });

        menu.getItems().addAll(save, saveAs, new SeparatorMenuItem(), close, closeOthers, closeAll, new SeparatorMenuItem(), copyPath, revealInExplorer);
        return menu;
    }

    public void saveCurrentFile() {
        Tab tab = tabPane.getSelectionModel().getSelectedItem();
        if (tab != null) {
            saveTab(tab);
        }
    }

    public void saveAllFiles() {
        for (Tab tab : tabPane.getTabs()) {
            saveTab(tab);
        }
    }

    public void saveCurrentFileAs() {
        Tab tab = tabPane.getSelectionModel().getSelectedItem();
        if (tab != null) {
            saveTabAs(tab);
        }
    }

    private void saveTab(Tab tab) {
        EditorTab editorTab = tabMap.get(tab);
        if (editorTab == null) return;

        Path file = editorTab.getFile();
        if (editorTab.isUntitled()) {
            saveTabAs(tab);
        } else {
            try {
                Files.writeString(file, editorTab.editor.getText());
                editorTab.setModified(false);
                updateTabTitle(tab, file, false);

                if (fileSavedHandler != null) {
                    fileSavedHandler.accept(file);
                }
            } catch (Exception e) {
                showError("Failed to save file", e.getMessage());
            }
        }
    }

    private void saveTabAs(Tab tab) {
        EditorTab editorTab = tabMap.get(tab);
        if (editorTab == null) return;

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save File As");
        chooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("Nova Files", "*.nova"),
            new FileChooser.ExtensionFilter("Java Files", "*.java"),
            new FileChooser.ExtensionFilter("JSON Files", "*.json"),
            new FileChooser.ExtensionFilter("All Files", "*.*")
        );
        if (editorTab.getFile() != null) {
            chooser.setInitialDirectory(editorTab.getFile().getParent().toFile());
            chooser.setInitialFileName(editorTab.getFile().getFileName().toString());
        }

        File file = chooser.showSaveDialog(root.getScene().getWindow());
        if (file != null) {
            try {
                Files.writeString(file.toPath(), editorTab.editor.getText());
                editorTab.setFile(file.toPath());
                editorTab.setModified(false);
                updateTabTitle(tab, file.toPath(), false);

                if (fileSavedHandler != null) {
                    fileSavedHandler.accept(file.toPath());
                }
            } catch (Exception e) {
                showError("Failed to save file", e.getMessage());
            }
        }
    }

    private void updateTabTitle(Tab tab, Path file, boolean modified) {
        String name = file.getFileName().toString();
        tab.setText(name + (modified ? " ●" : ""));
        tab.setTooltip(new Tooltip(file.toString()));
    }

    public void closeAllTabs() {
        List<Tab> tabsToClose = new ArrayList<>(tabPane.getTabs());
        for (Tab tab : tabsToClose) {
            EditorTab editorTab = tabMap.get(tab);
            if (editorTab != null) {
                editorTab.shutdownLsp();
            }
            tabPane.getTabs().remove(tab);
        }
        tabMap.clear();
        openTabs.clear();
    }

    public void closeOtherTabs(Tab keepTab) {
        List<Tab> tabsToClose = new ArrayList<>();
        for (Tab tab : tabPane.getTabs()) {
            if (tab != keepTab) {
                tabsToClose.add(tab);
            }
        }
        for (Tab tab : tabsToClose) {
            EditorTab editorTab = tabMap.get(tab);
            if (editorTab != null) {
                editorTab.shutdownLsp();
            }
            tabPane.getTabs().remove(tab);
        }
    }

    public void createNewFile() {
        EditorTab editorTab = new EditorTab(null, "");
        editorTab.setUntitled(true);

        Tab tab = new Tab("Untitled ●");
        tab.setContextMenu(createTabContextMenu(tab, null));
        tab.setContent(editorTab.editor);

        tabMap.put(tab, editorTab);
        openTabs.add(editorTab);

        tabPane.getTabs().add(tab);
        tabPane.getSelectionModel().select(tab);

        if (root.getChildren().contains(welcomeScreen)) {
            root.getChildren().clear();
            root.getChildren().add(tabPane);
        }
    }

    public void undo() {
        getCurrentEditor().ifPresent(e -> e.undo());
    }

    public void redo() {
        getCurrentEditor().ifPresent(e -> e.redo());
    }

    public void cut() {
        getCurrentEditor().ifPresent(e -> e.cut());
    }

    public void copy() {
        getCurrentEditor().ifPresent(e -> e.copy());
    }

    public void paste() {
        getCurrentEditor().ifPresent(e -> e.paste());
    }

    public void selectAll() {
        getCurrentEditor().ifPresent(e -> e.selectAll());
    }

    public void showFind() {
        getCurrentEditor().ifPresent(e -> {
            // Show find dialog
        });
    }

    public void showReplace() {
        getCurrentEditor().ifPresent(e -> {
            // Show replace dialog
        });
    }

    public void showGoToLine() {
        getCurrentEditor().ifPresent(e -> {
            // Show go to line dialog
        });
    }

    public void toggleLineComment() {
        getCurrentEditor().ifPresent(NovaSyntaxEditor::toggleLineComment);
    }

    public void formatDocument() {
        getCurrentEditor().ifPresent(NovaSyntaxEditor::formatDocument);
    }

    public void setShowLineNumbers(boolean show) {
        for (EditorTab editorTab : tabMap.values()) {
            editorTab.editor.setShowLineNumbers(show);
        }
    }

    public void setWordWrap(boolean wrap) {
        for (EditorTab editorTab : tabMap.values()) {
            editorTab.editor.setWrapText(wrap);
        }
    }

    private Optional<NovaSyntaxEditor> getCurrentEditor() {
        Tab tab = tabPane.getSelectionModel().getSelectedItem();
        if (tab != null) {
            EditorTab editorTab = tabMap.get(tab);
            if (editorTab != null) {
                return Optional.of(editorTab.editor);
            }
        }
        return Optional.empty();
    }

    public CompletableFuture<List<Diagnostic>> validateCurrentFile() {
        return getCurrentEditor()
            .map(editor -> CompletableFuture.supplyAsync(() -> {
                // Run Nova compiler check
                return validateWithNovaCompiler(editor.getText());
            }))
            .orElseGet(() -> CompletableFuture.completedFuture(List.of()));
    }

    private List<Diagnostic> validateWithNovaCompiler(String text) {
        // In real implementation, call NovaCompiler.check()
        // For now, return empty list
        return List.of();
    }

    public void setOnFileOpened(Consumer<Path> handler) {
        this.fileOpenedHandler = handler;
    }

    public void setOnFileSaved(Consumer<Path> handler) {
        this.fileSavedHandler = handler;
    }

    public void setOnContentChanged(Runnable handler) {
        this.contentChangedHandler = handler;
    }

    public StackPane getRoot() {
        return root;
    }

    public TabPane getTabPane() {
        return tabPane;
    }

    public List<EditorTab> getOpenTabs() {
        return List.copyOf(openTabs);
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    public static class EditorTab {
        private final NovaSyntaxEditor editor;
        private Path file;
        private boolean modified = false;
        private boolean untitled = false;
        private NovaLspClient lspClient;
        private int version = 1;
        private boolean initialized = false;

        public EditorTab(Path file, String content) {
            this.file = file;
            this.editor = new NovaSyntaxEditor();
            this.editor.setText(content);

            // Initialize LSP client for Nova files
            if (file != null && file.toString().endsWith(".nova")) {
                this.lspClient = new NovaLspClient(editor, file.toString());
                // Start LSP server - will connect to the language server
                // For now, we'll use the stdio mode with the compiled server JAR
                // In production, this would be configured via settings
                String serverJar = findLspServerJar();
                if (serverJar != null) {
                    lspClient.startStdio(serverJar);
                    setupLspHandlers();
                }
            }

            this.editor.textProperty().addListener((obs, old, newVal) -> {
                if (!modified && !newVal.equals(old)) {
                    setModified(true);
                }
                // Notify LSP of changes
                if (lspClient != null && initialized) {
                    lspClient.didChange(newVal, version++);
                }
            });
        }

        private void setupLspHandlers() {
            if (lspClient == null) return;

            lspClient.setDiagnosticsHandler(diagnostics -> {
                // Update editor with diagnostics (squiggly lines, error markers)
                // This would integrate with the editor's UI
                Platform.runLater(() -> {
                    // Apply diagnostics to editor
                    applyDiagnostics(diagnostics);
                });
            });

            // Mark as initialized after a short delay to allow server startup
            new Thread(() -> {
                try { Thread.sleep(500); } catch (InterruptedException ignored) {}
                initialized = true;
            }).start();
        }

        private void applyDiagnostics(List<NovaLspClient.Diagnostic> diagnostics) {
            // In a full implementation, this would show squiggly lines and error markers
            // For now, we just log them
            for (NovaLspClient.Diagnostic d : diagnostics) {
                System.err.println("[LSP Diagnostic] Line " + d.line + ": " + d.message);
            }
        }

        private String findLspServerJar() {
            // Look for the LSP server JAR in the build output
            String[] paths = {
                "nova-devtools/build/libs/nova-devtools-lsp.jar",
                "../nova-devtools/build/libs/nova-devtools-lsp.jar",
                "build/libs/nova-devtools-lsp.jar"
            };
            for (String path : paths) {
                File f = new File(path);
                if (f.exists()) return f.getAbsolutePath();
            }
            return null;
        }

        public NovaSyntaxEditor getEditor() { return editor; }
        public Path getFile() { return file; }
        public void setFile(Path file) { this.file = file; }
        public boolean isModified() { return modified; }
        public void setModified(boolean modified) {
            this.modified = modified;
            updateTabTitle();
        }
        public boolean isUntitled() { return untitled; }
        public void setUntitled(boolean untitled) { this.untitled = untitled; }

        private void updateTabTitle() {
            // Tab title update would be handled by EditorArea
        }

        public void shutdownLsp() {
            if (lspClient != null) {
                lspClient.shutdown();
            }
        }
    }

    public static class Diagnostic {
        public enum Severity { ERROR, WARNING, INFO, HINT }

        private final Severity severity;
        private final String message;
        private final int line;
        private final int column;
        private final int endLine;
        private final int endColumn;
        private final String file;

        public Diagnostic(Severity severity, String message, int line, int column, String file) {
            this(severity, message, line, column, line, column, file);
        }

        public Diagnostic(Severity severity, String message, int line, int column, int endLine, int endColumn, String file) {
            this.severity = severity;
            this.message = message;
            this.line = line;
            this.column = column;
            this.endLine = endLine;
            this.endColumn = endColumn;
            this.file = file;
        }

        public Severity getSeverity() { return severity; }
        public String getMessage() { return message; }
        public int getLine() { return line; }
        public int getColumn() { return column; }
        public int getEndLine() { return endLine; }
        public int getEndColumn() { return endColumn; }
        public String getFile() { return file; }
    }
}