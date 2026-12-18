package dev.nova.devtools.ui;

import dev.nova.devtools.Project;
import dev.nova.devtools.project.ProjectManager;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.input.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Sidebar with tabs for Explorer, Search, Source Control, Run, Extensions.
 * VS Code-style activity bar on the left.
 */
public class Sidebar {

    public enum TabType {
        EXPLORER("Explorer", "ctrl+shift+e"),
        SEARCH("Search", "ctrl+shift+f"),
        SOURCE_CONTROL("Source Control", "ctrl+shift+g"),
        RUN("Run and Debug", "ctrl+shift+d"),
        EXTENSIONS("Extensions", "ctrl+shift+x");

        public final String title;
        public final String shortcut;

        TabType(String title, String shortcut) {
            this.title = title;
            this.shortcut = shortcut;
        }
    }

    public enum Action {
        NEW_FILE, NEW_FOLDER, RENAME, DELETE, REFRESH, BUILD, RUN
    }

    private final VBox root = new VBox();
    private final VBox activityBar = new VBox();
    private final StackPane contentArea = new StackPane();
    private final TabPane contentTabs = new TabPane();

    private final Map<TabType, TabContent> tabContents = new EnumMap<>(TabType.class);
    private TabType currentTab = TabType.EXPLORER;
    private Project currentProject;
    private BiConsumer<Action, Object> actionHandler;
    private Consumer<Path> fileSelectionHandler;

    public Sidebar() {
        initialize();
    }

    private void initialize() {
        root.getStyleClass().add("sidebar-root");
        root.setPrefWidth(280);
        root.setMinWidth(200);
        root.setMaxWidth(400);

        // Activity bar (vertical tabs on left)
        activityBar.getStyleClass().add("activity-bar");
        activityBar.setSpacing(4);
        activityBar.setPadding(new Insets(8, 0, 8, 0));

        // Content area
        contentArea.getStyleClass().add("sidebar-content");
        VBox.setVgrow(contentArea, Priority.ALWAYS);

        // Tab contents
        initializeTabContents();

        // Content tabs (hidden tab bar, we use activity bar for switching)
        contentTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        contentTabs.getStyleClass().add("sidebar-tab-pane");
        for (TabContent tc : tabContents.values()) {
            contentTabs.getTabs().add(tc.tab);
        }
        contentArea.getChildren().add(contentTabs);

        // Build activity bar buttons
        for (TabType type : TabType.values()) {
            Button btn = createActivityButton(type);
            activityBar.getChildren().add(btn);
        }

        root.getChildren().addAll(activityBar, contentArea);

        // Default to explorer
        switchTab(TabType.EXPLORER);
    }

    private void initializeTabContents() {
        tabContents.put(TabType.EXPLORER, new ExplorerTabContent());
        tabContents.put(TabType.SEARCH, new SearchTabContent());
        tabContents.put(TabType.SOURCE_CONTROL, new SourceControlTabContent());
        tabContents.put(TabType.RUN, new RunTabContent());
        tabContents.put(TabType.EXTENSIONS, new ExtensionsTabContent());
    }

    private Button createActivityButton(TabType type) {
        Button btn = new Button();
        btn.getStyleClass().add("activity-button");
        btn.setTooltip(new Tooltip(type.title + " (" + type.shortcut + ")"));
        btn.setOnAction(e -> switchTab(type));

        // Icon would go here - using text for now
        Label label = new Label(getTabIcon(type));
        label.getStyleClass().add("activity-icon");
        btn.setGraphic(label);

        // Store reference for selection highlighting
        btn.setUserData(type);

        return btn;
    }

    private String getTabIcon(TabType type) {
        return switch (type) {
            case EXPLORER -> "📁";
            case SEARCH -> "🔍";
            case SOURCE_CONTROL -> "🌿";
            case RUN -> "▶";
            case EXTENSIONS -> "📦";
        };
    }

    private void switchTab(TabType type) {
        currentTab = type;
        contentTabs.getSelectionModel().select(tabContents.get(type).tab);

        // Update button styles
        for (var child : activityBar.getChildren()) {
            if (child instanceof Button btn) {
                TabType btnType = (TabType) btn.getUserData();
                btn.getStyleClass().remove("active");
                if (btnType == type) {
                    btn.getStyleClass().add("active");
                }
            }
        }

        // Refresh content
        tabContents.get(type).refresh();
    }

    public void setProject(Project project) {
        this.currentProject = project;
        // Refresh explorer
        if (tabContents.containsKey(TabType.EXPLORER)) {
            ((ExplorerTabContent) tabContents.get(TabType.EXPLORER)).setProject(project);
        }
        if (tabContents.containsKey(TabType.RUN)) {
            ((RunTabContent) tabContents.get(TabType.RUN)).setProject(project);
        }
    }

    public void clearProject() {
        this.currentProject = null;
        if (tabContents.containsKey(TabType.EXPLORER)) {
            ((ExplorerTabContent) tabContents.get(TabType.EXPLORER)).clearProject();
        }
    }

    public void selectFile(Path file) {
        if (tabContents.containsKey(TabType.EXPLORER)) {
            ((ExplorerTabContent) tabContents.get(TabType.EXPLORER)).selectFile(file);
        }
    }

    public void setOnFileSelected(Consumer<Path> handler) {
        this.fileSelectionHandler = handler;
    }

    public void setOnProjectAction(BiConsumer<Action, Object> handler) {
        this.actionHandler = handler;
    }

    public VBox getRoot() {
        return root;
    }

    public void setVisible(boolean visible) {
        root.setVisible(visible);
        root.setManaged(visible);
    }

    public boolean isVisible() {
        return root.isVisible();
    }

    // Abstract tab content
    private abstract class TabContent {
        final Tab tab;
        final VBox content;

        TabContent(String title) {
            this.tab = new Tab(title);
            this.tab.setClosable(false);
            this.content = new VBox();
            this.content.setFillWidth(true);
            this.tab.setContent(content);
        }

        abstract void refresh();
    }

    // Explorer Tab
    private class ExplorerTabContent extends TabContent {
        private final TreeView<Path> treeView = new TreeView<>();
        private final ContextMenu contextMenu = new ContextMenu();
        private Project project;

        ExplorerTabContent() {
            super("EXPLORER");
            setupTreeView();
            setupContextMenu();
            content.getChildren().add(treeView);
            VBox.setVgrow(treeView, Priority.ALWAYS);
        }

        private void setupTreeView() {
            treeView.setShowRoot(false);
            treeView.getStyleClass().add("project-tree");
            treeView.setCellFactory(tv -> new TreeCell<>() {
                @Override
                protected void updateItem(Path item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        String name = item.getFileName().toString();
                        if (name.isEmpty()) name = item.toString();
                        setText(name);

                        // Icon based on file type
                        if (Files.isDirectory(item)) {
                            setGraphic(new Label("📁"));
                        } else {
                            setGraphic(new Label(getFileIcon(name)));
                        }
                    }
                }
            });

            treeView.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2) {
                    TreeItem<Path> item = treeView.getSelectionModel().getSelectedItem();
                    if (item != null && Files.isRegularFile(item.getValue())) {
                        if (fileSelectionHandler != null) {
                            fileSelectionHandler.accept(item.getValue());
                        }
                    }
                }
            });

            // Drag and drop support
            treeView.setOnDragDetected(e -> {
                TreeItem<Path> item = treeView.getSelectionModel().getSelectedItem();
                if (item != null) {
                    Dragboard db = treeView.startDragAndDrop(TransferMode.COPY);
                    ClipboardContent cc = new ClipboardContent();
                    cc.putFiles(java.util.Collections.singletonList(item.getValue().toFile()));
                    db.setContent(cc);
                    e.consume();
                }
            });
        }

        private void setupContextMenu() {
            MenuItem newFile = new MenuItem("New File");
            newFile.setOnAction(e -> {
                if (actionHandler != null) actionHandler.accept(Action.NEW_FILE, null);
            });

            MenuItem newFolder = new MenuItem("New Folder");
            newFolder.setOnAction(e -> {
                if (actionHandler != null) actionHandler.accept(Action.NEW_FOLDER, null);
            });

            MenuItem rename = new MenuItem("Rename");
            rename.setOnAction(e -> {
                if (actionHandler != null) actionHandler.accept(Action.RENAME, null);
            });

            MenuItem delete = new MenuItem("Delete");
            delete.setOnAction(e -> {
                if (actionHandler != null) actionHandler.accept(Action.DELETE, null);
            });

            MenuItem refresh = new MenuItem("Refresh");
            refresh.setOnAction(e -> {
                if (actionHandler != null) actionHandler.accept(Action.REFRESH, null);
            });

            contextMenu.getItems().addAll(newFile, newFolder, new SeparatorMenuItem(), rename, delete, new SeparatorMenuItem(), refresh);
            treeView.setContextMenu(contextMenu);
        }

        private String getFileIcon(String name) {
            if (name.endsWith(".nova")) return "📄";
            if (name.endsWith(".java")) return "☕";
            if (name.endsWith(".json")) return "📋";
            if (name.endsWith(".md")) return "📝";
            if (name.endsWith(".png") || name.endsWith(".jpg")) return "🖼";
            return "📄";
        }

        void setProject(Project project) {
            this.project = project;
            loadProjectTree(project.dir());
        }

        void clearProject() {
            this.project = null;
            treeView.setRoot(null);
        }

        void refresh() {
            if (project != null) {
                loadProjectTree(project.dir());
            }
        }

        void selectFile(Path file) {
            // Find and select the tree item
            findAndSelect(treeView.getRoot(), file);
        }

        private void loadProjectTree(Path dir) {
            TreeItem<Path> root = new TreeItem<>(dir);
            root.setExpanded(true);
            buildTree(root, dir);
            treeView.setRoot(root);
        }

        private void buildTree(TreeItem<Path> parent, Path dir) {
            try (var stream = Files.list(dir)) {
                List<Path> children = stream
                    .filter(p -> !p.getFileName().toString().startsWith(".") && !p.getFileName().toString().equals("build"))
                    .sorted(Comparator.comparing(p -> (Files.isDirectory(p) ? "0" : "1") + p.getFileName().toString().toLowerCase()))
                    .toList();

                for (Path child : children) {
                    if (Files.isDirectory(child)) {
                        TreeItem<Path> item = new TreeItem<>(child);
                        item.setExpanded(false);
                        parent.getChildren().add(item);
                        buildTree(item, child);
                    } else {
                        String name = child.getFileName().toString();
                        if (name.endsWith(".nova") || name.endsWith(".java") || name.endsWith(".json") || name.endsWith(".md") || name.endsWith(".png") || name.endsWith(".txt")) {
                            parent.getChildren().add(new TreeItem<>(child));
                        }
                    }
                }
            } catch (Exception e) {
                // Ignore
            }
        }

        private void findAndSelect(TreeItem<Path> root, Path target) {
            if (root == null) return;
            if (root.getValue() != null && root.getValue().equals(target)) {
                treeView.getSelectionModel().select(root);
                treeView.scrollTo(treeView.getRow(root));
                return;
            }
            for (TreeItem<Path> child : root.getChildren()) {
                findAndSelect(child, target);
            }
        }
    }

    // Search Tab
    private class SearchTabContent extends TabContent {
        private final TextField searchField = new TextField();
        private final ListView<String> results = new ListView<>();

        SearchTabContent() {
            super("SEARCH");
            searchField.setPromptText("Search in files...");
            searchField.getStyleClass().add("search-field");

            VBox searchBox = new VBox(5, new Label("Search:"), searchField);
            searchBox.setPadding(new Insets(10));

            results.getStyleClass().add("search-results");

            content.getChildren().addAll(searchBox, results);
            VBox.setVgrow(results, Priority.ALWAYS);
        }

        @Override
        void refresh() {
            // TODO: Implement search
        }
    }

    // Source Control Tab
    private class SourceControlTabContent extends TabContent {
        SourceControlTabContent() {
            super("SOURCE CONTROL");
            Label label = new Label("Source Control\n\nGit integration coming soon...");
            label.setStyle("-fx-text-fill: #94a3b8; -fx-padding: 20;");
            label.setAlignment(Pos.CENTER);
            content.getChildren().add(label);
            VBox.setVgrow(label, Priority.ALWAYS);
        }

        @Override
        void refresh() {}
    }

    // Run Tab
    private class RunTabContent extends TabContent {
        private final Button runBtn = new Button("Run (F5)");
        private final Button debugBtn = new Button("Debug");
        private final Button buildBtn = new Button("Build (Ctrl+Shift+B)");
        private final Button reloadBtn = new Button("Hot Reload (Ctrl+R)");
        private Project project;

        RunTabContent() {
            super("RUN");
            runBtn.setMaxWidth(Double.MAX_VALUE);
            debugBtn.setMaxWidth(Double.MAX_VALUE);
            buildBtn.setMaxWidth(Double.MAX_VALUE);
            reloadBtn.setMaxWidth(Double.MAX_VALUE);

            runBtn.getStyleClass().add("run-button");
            buildBtn.getStyleClass().add("run-button");
            reloadBtn.getStyleClass().add("run-button");

            runBtn.setOnAction(e -> {
                if (actionHandler != null) actionHandler.accept(Action.RUN, null);
            });
            buildBtn.setOnAction(e -> {
                if (actionHandler != null) actionHandler.accept(Action.BUILD, null);
            });

            content.setPadding(new Insets(20));
            content.setSpacing(10);
            content.setAlignment(Pos.TOP_CENTER);
            content.getChildren().addAll(
                new Label("Run and Debug"),
                new Separator(),
                runBtn,
                debugBtn,
                new Separator(),
                buildBtn,
                reloadBtn
            );
        }

        void setProject(Project project) {
            this.project = project;
        }

        @Override
        void refresh() {}
    }

    // Extensions Tab
    private class ExtensionsTabContent extends TabContent {
        ExtensionsTabContent() {
            super("EXTENSIONS");
            Label label = new Label("Extensions\n\nExtension marketplace coming soon...");
            label.setStyle("-fx-text-fill: #94a3b8; -fx-padding: 20;");
            label.setAlignment(Pos.CENTER);
            content.getChildren().add(label);
            VBox.setVgrow(label, Priority.ALWAYS);
        }

        @Override
        void refresh() {}
    }

    /**
     * Refreshes the current tab content.
     */
    public void refresh() {
        tabContents.get(currentTab).refresh();
    }

    /**
     * Creates a new folder in the project.
     */
    public void createNewFolder() {
        if (actionHandler != null) {
            actionHandler.accept(Action.NEW_FOLDER, null);
        }
    }

    /**
     * Renames the selected file/folder.
     */
    public void renameSelected() {
        if (actionHandler != null) {
            actionHandler.accept(Action.RENAME, null);
        }
    }

    /**
     * Deletes the selected file/folder.
     */
    public void deleteSelected() {
        if (actionHandler != null) {
            actionHandler.accept(Action.DELETE, null);
        }
    }
}