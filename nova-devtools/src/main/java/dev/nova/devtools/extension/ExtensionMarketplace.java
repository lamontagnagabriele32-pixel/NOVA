package dev.nova.devtools.extension;

import javafx.application.Platform;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Nova Extension Marketplace - allows users to browse, install, and manage extensions.
 * Fetches extension metadata from a registry (can be local or remote).
 */
public class ExtensionMarketplace {

    private static final String DEFAULT_REGISTRY_URL = "https://registry.nova-mod.dev/api/v1";
    private static final String LOCAL_REGISTRY_PATH = "extensions/registry.json";

    private final ExtensionManager extensionManager;
    private final ObservableList<MarketplaceExtension> availableExtensions = FXCollections.observableArrayList();
    private final ObservableList<MarketplaceExtension> installedExtensions = FXCollections.observableArrayList();
    private final StringProperty searchQuery = new SimpleStringProperty("");
    private final StringProperty selectedCategory = new SimpleStringProperty("All");
    private final BooleanProperty loading = new SimpleBooleanProperty(false);
    private final StringProperty status = new SimpleStringProperty("Ready");

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String registryUrl = DEFAULT_REGISTRY_URL;

    public ExtensionMarketplace(ExtensionManager extensionManager) {
        this.extensionManager = extensionManager;
        refreshInstalledExtensions();
    }

    public VBox createMarketplaceUI() {
        VBox root = new VBox(10);
        root.setPadding(new Insets(10));
        root.getStyleClass().add("marketplace-root");

        // Toolbar
        HBox toolbar = createToolbar();

        // Main content area
        SplitPane splitPane = new SplitPane();
        splitPane.setOrientation(javafx.geometry.Orientation.HORIZONTAL);

        // Categories sidebar
        VBox categoriesPanel = createCategoriesPanel();
        categoriesPanel.setPrefWidth(200);
        categoriesPanel.setMinWidth(180);

        // Extensions list
        VBox extensionsPanel = createExtensionsPanel();

        splitPane.getItems().addAll(categoriesPanel, extensionsPanel);
        splitPane.setDividerPositions(0.2);

        // Status bar
        HBox statusBar = createStatusBar();

        root.getChildren().addAll(toolbar, splitPane, statusBar);
        VBox.setVgrow(splitPane, Priority.ALWAYS);

        // Load extensions from registry
        loadRegistry();

        return root;
    }

    private HBox createToolbar() {
        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(5));
        toolbar.getStyleClass().add("marketplace-toolbar");

        // Search field
        TextField searchField = new TextField();
        searchField.setPromptText("Search extensions...");
        searchField.setPrefWidth(300);
        searchField.textProperty().bindBidirectional(searchQuery);
        searchField.textProperty().addListener((obs, old, val) -> filterExtensions());

        // Category filter
        ComboBox<String> categoryCombo = new ComboBox<>();
        categoryCombo.getItems().addAll("All", "Language Support", "Themes", "Tools", "Debuggers", "Formatters", "Snippets", "Other");
        categoryCombo.getSelectionModel().select("All");
        categoryCombo.valueProperty().bindBidirectional(selectedCategory);
        categoryCombo.setOnAction(e -> filterExtensions());

        // Refresh button
        Button refreshBtn = new Button("Refresh");
        refreshBtn.setOnAction(e -> loadRegistry());
        refreshBtn.disableProperty().bind(loading);

        // Install from file button
        Button installFromFileBtn = new Button("Install from File...");
        installFromFileBtn.setOnAction(e -> installFromFile());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        toolbar.getChildren().addAll(
            new Label("Search:"), searchField,
            new Label("Category:"), categoryCombo,
            spacer,
            refreshBtn,
            installFromFileBtn
        );

        return toolbar;
    }

    private VBox createCategoriesPanel() {
        VBox panel = new VBox(5);
        panel.setPadding(new Insets(10));
        panel.getStyleClass().add("marketplace-categories");

        Label title = new Label("Categories");
        title.setFont(Font.font("System", FontWeight.BOLD, 14));

        ListView<String> categoryList = new ListView<>();
        categoryList.getItems().addAll("All", "Language Support", "Themes", "Tools", "Debuggers", "Formatters", "Snippets", "Other");
        categoryList.getSelectionModel().select(selectedCategory.get());
        categoryList.getSelectionModel().selectedItemProperty().addListener((obs, old, val) -> {
            if (val != null) selectedCategory.set(val);
        });
        selectedCategory.addListener((obs, old, val) -> {
            categoryList.getSelectionModel().select(val);
        });
        categoryList.setPrefHeight(300);

        panel.getChildren().addAll(title, categoryList);
        return panel;
    }

    private VBox createExtensionsPanel() {
        VBox panel = new VBox(10);
        panel.setPadding(new Insets(10));
        panel.getStyleClass().add("marketplace-extensions");

        Label title = new Label("Available Extensions");
        title.setFont(Font.font("System", FontWeight.BOLD, 14));

        ListView<MarketplaceExtension> extensionsList = new ListView<>();
        extensionsList.setItems(availableExtensions);
        extensionsList.setCellFactory(lv -> new ExtensionListCell());
        extensionsList.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            if (selected != null) {
                showExtensionDetails(selected);
            }
        });
        VBox.setVgrow(extensionsList, Priority.ALWAYS);

        // Details panel (shown when extension is selected)
        VBox detailsPanel = new VBox(10);
        detailsPanel.setPadding(new Insets(10));
        detailsPanel.getStyleClass().add("marketplace-details");
        detailsPanel.setVisible(false);
        detailsPanel.setManaged(false);

        panel.getChildren().addAll(title, extensionsList, detailsPanel);
        return panel;
    }

    private HBox createStatusBar() {
        HBox statusBar = new HBox(10);
        statusBar.setPadding(new Insets(5));
        statusBar.getStyleClass().add("marketplace-statusbar");

        Label statusLabel = new Label();
        statusLabel.textProperty().bind(status);

        ProgressIndicator progress = new ProgressIndicator();
        progress.setMaxSize(16, 16);
        progress.visibleProperty().bind(loading);

        statusBar.getChildren().addAll(progress, statusLabel);
        return statusBar;
    }

    private void loadRegistry() {
        loading.set(true);
        status.set("Loading registry...");

        executor.submit(() -> {
            try {
                List<MarketplaceExtension> extensions = fetchRegistry();
                Platform.runLater(() -> {
                    availableExtensions.setAll(extensions);
                    filterExtensions();
                    loading.set(false);
                    status.set("Loaded " + extensions.size() + " extensions");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    loading.set(false);
                    status.set("Error: " + e.getMessage());
                    // Fall back to local registry
                    loadLocalRegistry();
                });
            }
        });
    }

    private void loadLocalRegistry() {
        try {
            Path localRegistry = Paths.get(LOCAL_REGISTRY_PATH);
            if (Files.exists(localRegistry)) {
                String json = Files.readString(localRegistry);
                List<MarketplaceExtension> extensions = parseRegistry(json);
                Platform.runLater(() -> {
                    availableExtensions.setAll(extensions);
                    filterExtensions();
                    status.set("Loaded " + extensions.size() + " extensions (local)");
                });
            } else {
                // Create sample registry
                createSampleRegistry();
            }
        } catch (Exception e) {
            status.set("Error loading local registry: " + e.getMessage());
        }
    }

    private List<MarketplaceExtension> fetchRegistry() throws IOException {
        URL url = new URL(registryUrl + "/extensions");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(30000);

        if (conn.getResponseCode() != 200) {
            throw new IOException("Registry returned HTTP " + conn.getResponseCode());
        }

        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder response = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) response.append(line);
            return parseRegistry(response.toString());
        }
    }

    private List<MarketplaceExtension> parseRegistry(String json) {
        // Simple JSON parsing - in production use a proper JSON library
        List<MarketplaceExtension> result = new ArrayList<>();
        // This is a simplified parser - real implementation would use Jackson/Gson
        return result;
    }

    private void createSampleRegistry() {
        List<MarketplaceExtension> samples = List.of(
            new MarketplaceExtension(
                "nova.theme.dracula", "Dracula Theme", "theme",
                "Official Dracula theme for Nova Studio", "1.0.0",
                "https://github.com/nova-mod/dracula-theme", "MIT",
                "A dark theme with Dracula colors", "theme", 150, 4.5
            ),
            new MarketplaceExtension(
                "nova.language.kotlin", "Kotlin Language Support", "language",
                "Kotlin syntax highlighting and IntelliSense", "2.1.0",
                "https://github.com/nova-mod/kotlin-support", "Apache-2.0",
                "Full Kotlin language support for Nova Studio", "language", 320, 4.8
            ),
            new MarketplaceExtension(
                "nova.debugger.advanced", "Advanced Debugger", "debugger",
                "Enhanced debugging with conditional breakpoints", "1.2.0",
                "https://github.com/nova-mod/advanced-debugger", "MIT",
                "Adds conditional breakpoints, log points, and more", "debugger", 89, 4.3
            ),
            new MarketplaceExtension(
                "nova.formatter.prettier", "Prettier Formatter", "formatter",
                "Format code with Prettier", "3.0.1",
                "https://github.com/nova-mod/prettier-formatter", "MIT",
                "Integrates Prettier code formatter", "formatter", 210, 4.6
            ),
            new MarketplaceExtension(
                "nova.snippets.minecraft", "Minecraft Snippets", "snippets",
                "Common Minecraft modding snippets", "1.0.0",
                "https://github.com/nova-mod/mc-snippets", "MIT",
                "Snippets for common Minecraft modding patterns", "snippets", 500, 4.9
            )
        );
        availableExtensions.setAll(samples);
        filterExtensions();
    }

    private void filterExtensions() {
        String query = searchQuery.get().toLowerCase();
        String category = selectedCategory.get();

        List<MarketplaceExtension> filtered = availableExtensions.stream()
            .filter(ext -> {
                if (!category.equals("All") && !ext.category().equals(category)) return false;
                if (query.isEmpty()) return true;
                return ext.name().toLowerCase().contains(query) ||
                       ext.description().toLowerCase().contains(query) ||
                       ext.id().toLowerCase().contains(query);
            })
            .toList();

        availableExtensions.setAll(filtered);
    }

    private void refreshInstalledExtensions() {
        List<ExtensionManager.ExtensionDescriptor> installed = extensionManager.getLoadedExtensions();
        List<MarketplaceExtension> marketplaceInstalled = installed.stream()
            .map(d -> new MarketplaceExtension(
                d.id(), d.name(), "installed", d.description(), d.version(),
                "", "", "", "installed", 0, 0
            ))
            .toList();
        installedExtensions.setAll(marketplaceInstalled);
    }

    private void showExtensionDetails(MarketplaceExtension ext) {
        // Implementation would show details in the details panel
        status.set("Selected: " + ext.name() + " v" + ext.version());
    }

    public void installExtension(MarketplaceExtension ext) {
        loading.set(true);
        status.set("Installing " + ext.name() + "...");

        executor.submit(() -> {
            try {
                Path jarPath = downloadExtension(ext);
                if (jarPath != null) {
                    installExtensionFromJar(jarPath);
                    Platform.runLater(() -> {
                        refreshInstalledExtensions();
                        loading.set(false);
                        status.set("Installed " + ext.name());
                    });
                }
            } catch (Exception e) {
                Platform.runLater(() -> {
                    loading.set(false);
                    status.set("Install failed: " + e.getMessage());
                });
            }
        });
    }

    private Path downloadExtension(MarketplaceExtension ext) throws IOException {
        // In production, download from the registry
        // For now, create a placeholder
        Path extensionsDir = Paths.get(System.getProperty("user.home"), ".nova", "extensions");
        Files.createDirectories(extensionsDir);
        return extensionsDir.resolve(ext.id() + "-" + ext.version() + ".jar");
    }

    private void installExtensionFromJar(Path jarPath) {
        extensionManager.loadExtension(jarPath);
    }

    private void installFromFile() {
        // Implementation would show file chooser and install selected JAR
    }

    public ObservableList<MarketplaceExtension> getAvailableExtensions() {
        return availableExtensions;
    }

    public ObservableList<MarketplaceExtension> getInstalledExtensions() {
        return installedExtensions;
    }

    public StringProperty searchQueryProperty() { return searchQuery; }
    public StringProperty selectedCategoryProperty() { return selectedCategory; }
    public BooleanProperty loadingProperty() { return loading; }
    public StringProperty statusProperty() { return status; }

    public void setRegistryUrl(String url) {
        this.registryUrl = url;
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    // Extension list cell renderer
    private static class ExtensionListCell extends ListCell<MarketplaceExtension> {
        @Override
        protected void updateItem(MarketplaceExtension item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
            } else {
                VBox box = new VBox(5);
                box.setPadding(new Insets(10));
                box.getStyleClass().add("extension-list-item");

                HBox header = new HBox(10);
                Label name = new Label(item.name() + " v" + item.version());
                name.setFont(Font.font("System", FontWeight.BOLD, 13));
                Label category = new Label(item.category());
                category.getStyleClass().add("extension-category");

                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);

                Label downloads = new Label(item.downloads() + " downloads");
                downloads.getStyleClass().add("extension-downloads");

                Label rating = new Label("★ " + item.rating());
                rating.getStyleClass().add("extension-rating");

                header.getChildren().addAll(name, category, spacer, downloads, rating);

                Label desc = new Label(item.description());
                desc.setWrapText(true);
                desc.getStyleClass().add("extension-description");

                HBox tags = new HBox(5);
                for (String tag : item.tags()) {
                    Label tagLabel = new Label(tag);
                    tagLabel.getStyleClass().add("extension-tag");
                    tags.getChildren().add(tagLabel);
                }

                box.getChildren().addAll(header, desc, tags);
                setGraphic(box);
            }
        }
    }

    public record MarketplaceExtension(
        String id,
        String name,
        String category,
        String description,
        String version,
        String repositoryUrl,
        String license,
        String longDescription,
        String icon,
        int downloads,
        double rating,
        String... tags
    ) {
        public MarketplaceExtension(String id, String name, String category, String description,
                                    String version, String repositoryUrl, String license,
                                    String longDescription, String icon, int downloads, double rating) {
            this(id, name, category, description, version, repositoryUrl, license, longDescription, icon, downloads, rating, new String[0]);
        }
    }
}