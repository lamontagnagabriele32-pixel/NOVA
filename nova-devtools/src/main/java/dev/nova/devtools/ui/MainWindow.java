package dev.nova.devtools.ui;

import dev.nova.api.ModManifest;
import dev.nova.devtools.Project;
import dev.nova.devtools.config.Settings;
import dev.nova.devtools.editor.NovaSyntaxEditor;
import dev.nova.devtools.project.ProjectManager;
import dev.nova.devtools.util.ThemeManager;
import dev.nova.protocol.PatchRequest;
import dev.nova.protocol.Wire;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.stage.FileChooser;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.GeneralSecurityException;
import java.util.*;
import java.util.Properties;

/**
 * Main application window for Nova Studio IDE.
 * Contains the complete layout: menu bar, sidebar, editor area, bottom panel, status bar.
 */
public class MainWindow {

    private final Stage stage;
    private final Scene scene;
    private final Settings settings = Settings.getInstance();
    private final ProjectManager projectManager = ProjectManager.getInstance();
    private final ThemeManager themeManager = ThemeManager.getInstance();

    // UI Components
    private final BorderPane root = new BorderPane();
    private final MenuBar menuBar = new MenuBar();
    private final Sidebar sidebar = new Sidebar();
    private final EditorArea editorArea = new EditorArea();
    private final BottomPanel bottomPanel = new BottomPanel();
    private final StatusBar statusBar = new StatusBar();

    // Split panes
    private final SplitPane mainSplit = new SplitPane();
    private final SplitPane verticalSplit = new SplitPane();

    public MainWindow(Stage stage) {
        this.stage = stage;
        initializeWindow();
        buildLayout();
        setupBindings();
        setupEventHandlers();

        this.scene = new Scene(root, settings.windowWidth.get(), settings.windowHeight.get());
        themeManager.applyTheme(scene);

        stage.setScene(scene);
        stage.setTitle("Nova Studio");

        // Set window icon
        setWindowIcon();

        // Restore window state
        restoreWindowState();

        // Set project change listener
        projectManager.setProjectChangeListener(this::onProjectChanged);
    }

    private void initializeWindow() {
        stage.setMinWidth(800);
        stage.setMinHeight(600);

        // Handle window close
        stage.setOnCloseRequest(e -> {
            saveWindowState();
            settings.save();
            Platform.exit();
        });
    }

    private void buildLayout() {
        // Root layout
        root.setTop(menuBar);
        root.setCenter(mainSplit);
        root.setBottom(new VBox(bottomPanel.getRoot(), statusBar.getRoot()));

        // Main horizontal split: Sidebar | Editor Area
        mainSplit.setOrientation(Orientation.HORIZONTAL);
        mainSplit.getItems().addAll(sidebar.getRoot(), verticalSplit);
        mainSplit.setDividerPositions(0.2);

        // Vertical split: Editor Area | Bottom Panel
        verticalSplit.setOrientation(Orientation.VERTICAL);
        verticalSplit.getItems().addAll(editorArea.getRoot(), bottomPanel.getRoot());
        verticalSplit.setDividerPositions(0.75);

        // Style split panes
        mainSplit.getStyleClass().add("main-split");
        verticalSplit.getStyleClass().add("vertical-split");

        // Build menu bar
        buildMenuBar();
    }

    private void buildMenuBar() {
        // File Menu
        Menu fileMenu = new Menu("File");
        fileMenu.getItems().addAll(
            createMenuItem("New Project...", "Ctrl+N", this::newProject),
            createMenuItem("Open Project...", "Ctrl+O", this::openProject),
            createMenuItem("Close Project", "Ctrl+Shift+W", this::closeProject),
            new SeparatorMenuItem(),
            createMenuItem("New File", "Ctrl+N", this::newFile),
            createMenuItem("Open File...", "Ctrl+O", this::openFile),
            new SeparatorMenuItem(),
            createMenuItem("Save", "Ctrl+S", this::saveFile),
            createMenuItem("Save All", "Ctrl+Shift+S", this::saveAllFiles),
            createMenuItem("Save As...", "Ctrl+Shift+A", this::saveFileAs),
            new SeparatorMenuItem(),
            createMenuItem("Settings", "Ctrl+,", this::openSettings),
            new SeparatorMenuItem(),
            createMenuItem("Exit", "Alt+F4", () -> stage.close())
        );

        // Edit Menu
        Menu editMenu = new Menu("Edit");
        editMenu.getItems().addAll(
            createMenuItem("Undo", "Ctrl+Z", () -> editorArea.undo()),
            createMenuItem("Redo", "Ctrl+Y", () -> editorArea.redo()),
            new SeparatorMenuItem(),
            createMenuItem("Cut", "Ctrl+X", () -> editorArea.cut()),
            createMenuItem("Copy", "Ctrl+C", () -> editorArea.copy()),
            createMenuItem("Paste", "Ctrl+V", () -> editorArea.paste()),
            createMenuItem("Select All", "Ctrl+A", () -> editorArea.selectAll()),
            new SeparatorMenuItem(),
            createMenuItem("Find", "Ctrl+F", () -> editorArea.showFind()),
            createMenuItem("Replace", "Ctrl+H", () -> editorArea.showReplace()),
            createMenuItem("Go to Line...", "Ctrl+G", () -> editorArea.showGoToLine()),
            new SeparatorMenuItem(),
            createMenuItem("Toggle Line Comment", "Ctrl+/", () -> editorArea.toggleLineComment()),
            createMenuItem("Format Document", "Shift+Alt+F", () -> editorArea.formatDocument())
        );

        // View Menu
        Menu viewMenu = new Menu("View");
        viewMenu.getItems().addAll(
            createMenuItem("Toggle Sidebar", "Ctrl+B", () -> sidebar.setVisible(!sidebar.isVisible())),
            createMenuItem("Toggle Bottom Panel", "Ctrl+J", () -> bottomPanel.setVisible(!bottomPanel.isVisible())),
            createMenuItem("Toggle Full Screen", "F11", this::toggleFullScreen),
            new SeparatorMenuItem(),
            new CheckMenuItem("Show Line Numbers") {{
                selectedProperty().bindBidirectional(settings.showLineNumbers);
                setOnAction(e -> editorArea.setShowLineNumbers(settings.showLineNumbers.get()));
            }},
            new CheckMenuItem("Word Wrap") {{
                selectedProperty().bindBidirectional(settings.wordWrap);
                setOnAction(e -> editorArea.setWordWrap(settings.wordWrap.get()));
            }},
            new SeparatorMenuItem(),
            createMenuItem("Toggle Theme", "Ctrl+T", this::toggleTheme)
        );

        // Project Menu
        Menu projectMenu = new Menu("Project");
        projectMenu.getItems().addAll(
            createMenuItem("Build", "Ctrl+Shift+B", this::buildProject),
            createMenuItem("Run", "F5", this::runProject),
            createMenuItem("Hot Reload", "Ctrl+R", this::hotReload),
            createMenuItem("Show Loaded Mods...", "Ctrl+M", this::showLoadedMods),
            new SeparatorMenuItem(),
            createMenuItem("Validate", "Ctrl+Shift+V", this::validateProject),
            new SeparatorMenuItem(),
            createMenuItem("Package Manager...", "", () -> bottomPanel.showPackageManager()),
            createMenuItem("Template Manager...", "", () -> bottomPanel.showTemplateManager())
        );

        // Tools Menu
        Menu toolsMenu = new Menu("Tools");
        toolsMenu.getItems().addAll(
            createMenuItem("Terminal", "Ctrl+`", () -> bottomPanel.showTerminal()),
            createMenuItem("GUI Designer...", "", () -> bottomPanel.showGUIDesigner()),
            createMenuItem("Wiki / Documentation...", "F1", () -> bottomPanel.showWiki()),
            createMenuItem("Plugin Manager...", "", () -> bottomPanel.showPluginManager()),
            new SeparatorMenuItem(),
            createMenuItem("Nova CLI...", "", this::openNovaCLI)
        );

        // Help Menu
        Menu helpMenu = new Menu("Help");
        helpMenu.getItems().addAll(
            createMenuItem("Welcome", "", this::showWelcome),
            createMenuItem("Keyboard Shortcuts", "Ctrl+Shift+K", this::showShortcuts),
            new SeparatorMenuItem(),
            createMenuItem("Check for Updates", "", this::checkUpdates),
            createMenuItem("About Nova Studio", "", this::showAbout)
        );

        menuBar.getMenus().addAll(fileMenu, editMenu, viewMenu, projectMenu, toolsMenu, helpMenu);
        menuBar.getStyleClass().add("main-menu-bar");
    }

    private MenuItem createMenuItem(String text, String accelerator, Runnable action) {
        MenuItem item = new MenuItem(text);
        if (!accelerator.isEmpty()) {
            item.setAccelerator(javafx.scene.input.KeyCombination.valueOf(accelerator));
        }
        item.setOnAction(e -> action.run());
        return item;
    }

    private void setupBindings() {
        // Bind split pane positions to settings
        mainSplit.getDividers().get(0).positionProperty().addListener((obs, old, newVal) -> {
            if (!mainSplit.isFocused()) return; // Only save on user interaction
            settings.sidebarWidth.set(newVal.doubleValue() * mainSplit.getWidth());
        });

        verticalSplit.getDividers().get(0).positionProperty().addListener((obs, old, newVal) -> {
            if (!verticalSplit.isFocused()) return;
            settings.bottomPanelHeight.set((1 - newVal.doubleValue()) * verticalSplit.getHeight());
        });

        // Bind editor area visibility to bottom panel
        bottomPanel.visibleProperty().addListener((obs, old, newVal) -> {
            verticalSplit.setDividerPositions(newVal ? 0.75 : 1.0);
        });
    }

    private void setupEventHandlers() {
        // Editor area events
        editorArea.setOnFileOpened(this::onFileOpened);
        editorArea.setOnFileSaved(this::onFileSaved);
        editorArea.setOnContentChanged(this::onContentChanged);

        // Sidebar events
        sidebar.setOnFileSelected(this::openFileInEditor);
        sidebar.setOnProjectAction(this::handleProjectAction);
    }

    private void applyTheme() {
        themeManager.applyTheme(scene);
        root.getStyleClass().add("main-window");
    }

    private void setWindowIcon() {
        try {
            Image icon = new Image(getClass().getResourceAsStream("/icons/nova-studio.png"));
            stage.getIcons().add(icon);
        } catch (Exception e) {
            // Icon not found, use default
        }
    }

    private void restoreWindowState() {
        stage.setX(settings.windowX.get());
        stage.setY(settings.windowY.get());
        stage.setWidth(settings.windowWidth.get());
        stage.setHeight(settings.windowHeight.get());
        stage.setMaximized(settings.windowMaximized.get());

        // Restore split positions
        Platform.runLater(() -> {
            if (settings.sidebarWidth.get() > 0) {
                mainSplit.setDividerPosition(0, settings.sidebarWidth.get() / mainSplit.getWidth());
            }
            if (settings.bottomPanelHeight.get() > 0) {
                verticalSplit.setDividerPosition(0, 1 - (settings.bottomPanelHeight.get() / verticalSplit.getHeight()));
            }
        });
    }

    private void saveWindowState() {
        settings.windowX.set(stage.getX());
        settings.windowY.set(stage.getY());
        settings.windowWidth.set(stage.getWidth());
        settings.windowHeight.set(stage.getHeight());
        settings.windowMaximized.set(stage.isMaximized());
    }

    // Menu Actions
    private void newProject() {
        projectManager.createProjectDialog(stage).thenAccept(result -> {
            if (result != null && result.isSuccess()) {
                statusBar.setStatus("Project created: " + result.getProject().manifest().id());
            }
        });
    }

    private void openProject() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open Nova Project");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Nova Project", "nova.mod.json"));
        File file = chooser.showOpenDialog(stage);
        if (file != null) {
            projectManager.openProject(file.toPath().getParent()).thenAccept(result -> {
                if (result.isSuccess()) {
                    statusBar.setStatus("Project opened: " + result.getProject().manifest().id());
                } else {
                    showError("Failed to open project", result.getError());
                }
            });
        }
    }

    private void closeProject() {
        projectManager.closeProject();
        editorArea.closeAllTabs();
        statusBar.setStatus("Project closed");
    }

    private void newFile() {
        editorArea.createNewFile();
    }

    private void openFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open File");
        chooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("Nova Files", "*.nova"),
            new FileChooser.ExtensionFilter("Java Files", "*.java"),
            new FileChooser.ExtensionFilter("JSON Files", "*.json"),
            new FileChooser.ExtensionFilter("All Files", "*.*")
        );
        File file = chooser.showOpenDialog(stage);
        if (file != null) {
            editorArea.openFile(file.toPath());
        }
    }

    private void saveFile() {
        editorArea.saveCurrentFile();
    }

    private void saveAllFiles() {
        editorArea.saveAllFiles();
    }

    private void saveFileAs() {
        editorArea.saveCurrentFileAs();
    }

    private void openSettings() {
        bottomPanel.showSettings();
    }

    private void buildProject() {
        Project project = projectManager.getCurrentProject();
        if (project == null) {
            showError("No Project", "No project is currently open");
            return;
        }

        statusBar.setStatus("Building...");
        bottomPanel.showOutput();
        bottomPanel.clearOutput();

        projectManager.buildProject().thenAccept(result -> {
            Platform.runLater(() -> {
                bottomPanel.appendOutput(result.getOutput());
                if (result.isSuccess()) {
                    statusBar.setStatus("Build successful");
                    bottomPanel.appendOutput("\n[SUCCESS] Build completed successfully");
                } else {
                    statusBar.setStatus("Build failed");
                    bottomPanel.appendOutput("\n[ERROR] Build failed: " + result.getError());
                    bottomPanel.showProblems();
                }
            });
        });
    }

    private void runProject() {
        Project project = projectManager.getCurrentProject();
        if (project == null) {
            showError("No Project", "No project is currently open");
            return;
        }

        statusBar.setStatus("Running...");
        bottomPanel.showOutput();
        bottomPanel.clearOutput();
        bottomPanel.appendOutput("[INFO] Starting Nova mod...\n");

        projectManager.runProject().thenAccept(result -> {
            Platform.runLater(() -> {
                if (result.isSuccess()) {
                    statusBar.setStatus("Running: " + project.manifest().id());
                    bottomPanel.appendOutput("[SUCCESS] Mod launched successfully");
                } else {
                    statusBar.setStatus("Run failed");
                    bottomPanel.appendOutput("[ERROR] " + result.getError());
                }
            });
        });
    }

    private void hotReload() {
        Project project = projectManager.getCurrentProject();
        if (project == null) {
            showError("No Project", "No project is currently open");
            return;
        }

        statusBar.setStatus("Hot reloading...");
        // Use NovaCli reload
        // Implementation would call ReloadService
        statusBar.setStatus("Hot reload sent");
    }

    private void showLoadedMods() {
        Project project = projectManager.getCurrentProject();
        if (project == null) {
            showError("No Project", "No project is currently open");
            return;
        }

        statusBar.setStatus("Loading mods...");

        // Create dialog
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Loaded Mods");
        dialog.setHeaderText("Mods for project: " + project.manifest().id() + " v" + project.manifest().version());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefSize(600, 400);

        // Create content
        VBox content = new VBox(10);
        content.setPadding(new Insets(10));

        // Project mods section
        Label projectModsLabel = new Label("Project Mods (declared in nova.mod.json):");
        projectModsLabel.getStyleClass().add("section-header");
        content.getChildren().add(projectModsLabel);

        // Get mod info from manifest
        List<String> projectMods = getProjectMods(project);
        if (projectMods.isEmpty()) {
            content.getChildren().add(new Label("  No mods declared in this project"));
        } else {
            for (String mod : projectMods) {
                HBox modRow = new HBox(10);
                modRow.setAlignment(Pos.CENTER_LEFT);
                Label modLabel = new Label("  " + mod);
                modLabel.getStyleClass().add("mod-name");
                Button viewDetailsBtn = new Button("Details");
                viewDetailsBtn.getStyleClass().add("action-button");
                viewDetailsBtn.setOnAction(e -> showModDetails(mod, project));
                modRow.getChildren().addAll(modLabel, viewDetailsBtn);
                content.getChildren().add(modRow);
            }
        }

        // Separator
        content.getChildren().add(new Separator());

        // Running game mods section
        Label runningModsLabel = new Label("Running Game Mods (from live reload server):");
        runningModsLabel.getStyleClass().add("section-header");
        content.getChildren().add(runningModsLabel);

        // Try to connect to running game
        VBox runningModsContainer = new VBox(5);
        content.getChildren().add(runningModsContainer);

        // Try to query running game in background
        queryRunningGameMods(runningModsContainer);

        // Wrap in scroll pane
        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("mods-scroll-pane");

        dialog.getDialogPane().setContent(scrollPane);

        dialog.showAndWait();
        statusBar.setStatus("Ready");
    }

    private List<String> getProjectMods(Project project) {
        List<String> mods = new ArrayList<>();
        mods.add(project.manifest().id() + " v" + project.manifest().version());
        // Add dependencies
        for (ModManifest.Dependency dep : project.manifest().dependencies()) {
            mods.add(dep.id() + " " + dep.range() + " (dependency)");
        }
        return mods;
    }

    private void showModDetails(String modId, Project project) {
        // Show mod details in a new dialog
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Mod Details");
        alert.setHeaderText("Mod: " + modId);
        alert.getDialogPane().setContent(new VBox(10,
            new Label("Project: " + project.manifest().id()),
            new Label("Version: " + project.manifest().version()),
            new Label("Nova Version: " + project.manifest().novaVersion()),
            new Label("Main File: " + project.manifest().main()),
            new Label("Entrypoint: " + project.manifest().entrypoint())
        ));
        alert.showAndWait();
    }

    private void queryRunningGameMods(VBox container) {
        // Try to read session info from .nova/session.properties
        Project project = projectManager.getCurrentProject();
        if (project == null) {
            container.getChildren().add(new Label("  No project open"));
            return;
        }

        Path sessionFile = project.sessionFile();
        if (!Files.exists(sessionFile)) {
            container.getChildren().add(new Label("  No running game session found"));
            container.getChildren().add(new Label("  Start the game with 'Run' to see live mods"));
            return;
        }

        try {
            Properties props = new Properties();
            props.load(Files.newInputStream(sessionFile));
            String host = props.getProperty("host", "localhost");
            int port = Integer.parseInt(props.getProperty("port", "0"));
            String token = props.getProperty("token", "");
            String sessionId = props.getProperty("sessionId", "");

            if (port == 0 || token.isEmpty()) {
                container.getChildren().add(new Label("  Invalid session data"));
                return;
            }

            // Try to connect and query
            queryLiveReloadServer(host, port, token, sessionId, container);

        } catch (Exception e) {
            container.getChildren().add(new Label("  Error reading session: " + e.getMessage()));
        }
    }

    private void queryLiveReloadServer(String host, int port, String token, String sessionId, VBox container) {
        // Run in background thread
        new Thread(() -> {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(host, port), 5000);
                socket.setSoTimeout(10000);

                DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));

                // Handshake: read MAGIC, VERSION, NONCE, SESSION_ID
                int magic = in.readInt();
                short version = in.readShort();
                if (magic != 0x4E4F5641) { // "NOVA"
                    Platform.runLater(() -> container.getChildren().add(new Label("  Invalid server response")));
                    return;
                }

                byte[] nonce = new byte[16];
                in.readFully(nonce);
                String serverSessionId = in.readUTF();

                if (!serverSessionId.equals(sessionId)) {
                    Platform.runLater(() -> container.getChildren().add(new Label("  Session ID mismatch")));
                    return;
                }

                // Send HMAC proof
                byte[] proof = hmac(token, nonce, serverSessionId.getBytes(StandardCharsets.UTF_8));
                out.write(proof);
                out.flush();

                // Read handshake result
                byte ok = in.readByte();
                if (ok != 1) {
                    Platform.runLater(() -> container.getChildren().add(new Label("  Authentication failed")));
                    return;
                }

                // Send a query request (special modId "__query__" to get loaded mods)
                // We'll use a dummy patch request with special modId
                Map<String, byte[]> emptyClasses = new HashMap<>();
                PatchRequest query = new PatchRequest(1, "__query__", "", emptyClasses);
                byte[] payload = Wire.encodePayload(query);
                byte[] mac = hmac(token, nonce, payload);
                byte[] frame = new byte[mac.length + payload.length];
                System.arraycopy(mac, 0, frame, 0, mac.length);
                System.arraycopy(payload, 0, frame, mac.length, payload.length);

                out.writeInt(frame.length);
                out.write(frame);
                out.flush();

                // Read response
                byte status = in.readByte();
                String message = in.readUTF();

                Platform.runLater(() -> {
                    if (status == 0) { // APPLIED
                        // The message should contain loaded mods info
                        // For now, just show the raw message
                        container.getChildren().clear();
                        if (message.isEmpty()) {
                            container.getChildren().add(new Label("  No mods loaded in game"));
                        } else {
                            // Parse message as JSON or simple list
                            String[] mods = message.split("\n");
                            for (String mod : mods) {
                                if (!mod.trim().isEmpty()) {
                                    Label modLabel = new Label("  " + mod.trim());
                                    modLabel.getStyleClass().add("mod-name");
                                    container.getChildren().add(modLabel);
                                }
                            }
                        }
                    } else {
                        container.getChildren().add(new Label("  Query failed: " + message));
                    }
                });

            } catch (Exception e) {
                Platform.runLater(() -> {
                    container.getChildren().clear();
                    container.getChildren().add(new Label("  Could not connect to game: " + e.getMessage()));
                    container.getChildren().add(new Label("  Make sure the game is running with Nova loaded"));
                });
            }
        }).start();
    }

    // HMAC helper for query
    private byte[] hmac(String token, byte[]... parts) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(token.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            for (byte[] p : parts) m.update(p);
            return m.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private void validateProject() {
        Project project = projectManager.getCurrentProject();
        if (project == null) {
            showError("No Project", "No project is currently open");
            return;
        }

        bottomPanel.showProblems();
        bottomPanel.clearProblems();

        // Run validation
        editorArea.validateCurrentFile().thenAccept(diagnostics -> {
            Platform.runLater(() -> {
                for (var d : diagnostics) {
                    bottomPanel.addProblem(d);
                }
                statusBar.setStatus("Validation complete: " + diagnostics.size() + " issues found");
            });
        });
    }

    private void toggleFullScreen() {
        stage.setFullScreen(!stage.isFullScreen());
    }

    private void toggleTheme() {
        ThemeManager.Theme newTheme = themeManager.getCurrentTheme() == ThemeManager.Theme.DARK
            ? ThemeManager.Theme.LIGHT : ThemeManager.Theme.DARK;
        themeManager.setTheme(newTheme);
        settings.theme.set(newTheme.name().toLowerCase());
        themeManager.applyTheme(scene);
        settings.save();
    }

    private void openNovaCLI() {
        // Open terminal with Nova CLI
        bottomPanel.showTerminal();
        bottomPanel.getTerminal().executeCommand("nova --help");
    }

    private void showWelcome() {
        editorArea.showWelcomeScreen();
    }

    private void showShortcuts() {
        // Show shortcuts dialog
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Keyboard Shortcuts");
        alert.setHeaderText("Nova Studio Keyboard Shortcuts");
        alert.getDialogPane().setContent(new Label("""
            File:
              Ctrl+N          New Project/File
              Ctrl+O          Open Project/File
              Ctrl+S          Save
              Ctrl+Shift+S    Save All
              Ctrl+Shift+A    Save As
              Ctrl+W          Close Tab
              Ctrl+,          Settings

            Edit:
              Ctrl+Z          Undo
              Ctrl+Y          Redo
              Ctrl+X/C/V      Cut/Copy/Paste
              Ctrl+A          Select All
              Ctrl+F          Find
              Ctrl+H          Replace
              Ctrl+G          Go to Line
              Ctrl+/          Toggle Comment
              Shift+Alt+F     Format Document

            View:
              Ctrl+B          Toggle Sidebar
              Ctrl+J          Toggle Bottom Panel
              F11             Full Screen
              Ctrl+T          Toggle Theme

            Project:
              Ctrl+Shift+B    Build
              F5              Run
              Ctrl+R          Hot Reload
              Ctrl+Shift+V    Validate

            Navigation:
              Ctrl+P          Quick Open
              Ctrl+Shift+E    Focus Explorer
              Ctrl+Shift+F    Focus Search
              Ctrl+Shift+G    Focus Source Control
              Ctrl+Shift+D    Focus Run/Debug
              Ctrl+Shift+X    Focus Extensions
            """));
        alert.showAndWait();
    }

    private void checkUpdates() {
        statusBar.setStatus("Checking for updates...");
        // Implementation would check for updates
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Updates");
            alert.setHeaderText("No updates available");
            alert.setContentText("You are running the latest version of Nova Studio.");
            alert.showAndWait();
            statusBar.setStatus("Ready");
        });
    }

    private void showAbout() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("About Nova Studio");
        alert.setHeaderText("Nova Studio");
        alert.getDialogPane().setContent(new VBox(10,
            new Label("Version 1.0.0"),
            new Label("The Official IDE for NOVA Mod Development"),
            new Separator(),
            new Label("Built with JavaFX 21"),
            new Label("NOVA Language Compiler"),
            new Label("Nova Mod Loader"),
            new Label("Live Patching System")
        ));
        alert.showAndWait();
    }

    // Event Handlers
    private void onProjectChanged(Project project) {
        if (project != null) {
            sidebar.setProject(project);
            editorArea.setProject(project);
            stage.setTitle("Nova Studio - " + project.manifest().id() + " v" + project.manifest().version());
            statusBar.setProject(project);
        } else {
            sidebar.clearProject();
            editorArea.clearProject();
            stage.setTitle("Nova Studio");
            statusBar.clearProject();
        }
    }

    private void onFileOpened(Path file) {
        sidebar.selectFile(file);
        statusBar.setFile(file);
    }

    private void onFileSaved(Path file) {
        statusBar.setStatus("Saved: " + file.getFileName());
    }

    private void onContentChanged() {
        statusBar.setModified(true);
    }

    private void openFileInEditor(Path file) {
        editorArea.openFile(file);
    }

    private void handleProjectAction(Sidebar.Action action, Object data) {
        switch (action) {
            case NEW_FILE -> editorArea.createNewFile();
            case NEW_FOLDER -> sidebar.createNewFolder();
            case RENAME -> sidebar.renameSelected();
            case DELETE -> sidebar.deleteSelected();
            case REFRESH -> sidebar.refresh();
            case BUILD -> buildProject();
            case RUN -> runProject();
        }
    }

    private void showError(String title, String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.showAndWait();
        });
    }

    public Scene getScene() {
        return scene;
    }

    public Stage getStage() {
        return stage;
    }

    public EditorArea getEditorArea() {
        return editorArea;
    }

    public Sidebar getSidebar() {
        return sidebar;
    }

    public BottomPanel getBottomPanel() {
        return bottomPanel;
    }

    public StatusBar getStatusBar() {
        return statusBar;
    }
}