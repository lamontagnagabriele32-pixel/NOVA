package dev.nova.devtools;

import dev.nova.devtools.config.Settings;
import dev.nova.devtools.extension.ExtensionManager;
import dev.nova.devtools.project.ProjectManager;
import dev.nova.devtools.ui.MainWindow;
import dev.nova.devtools.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Nova Studio - The official IDE for NOVA mod development.
 * Professional-grade IDE with sidebar, tabbed editor, bottom panel, status bar.
 */
public final class NovaStudio extends Application {

    private MainWindow mainWindow;
    private Settings settings;
    private ProjectManager projectManager;
    private ExtensionManager extensionManager;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void init() {
        // Initialize settings
        settings = Settings.getInstance();

        // Initialize project manager
        projectManager = ProjectManager.getInstance();

        // Initialize theme
        ThemeManager.getInstance().setTheme(
            ThemeManager.Theme.valueOf(settings.theme.get().toUpperCase())
        );
    }

    @Override
    public void start(Stage stage) {
        // Create main window - it handles all UI and menu actions internally
        mainWindow = new MainWindow(stage);

        // Initialize extension manager
        ExtensionManager.initialize(mainWindow);
        extensionManager = ExtensionManager.getInstance();
        extensionManager.loadExtensions();

        // Setup project manager listener to sync with MainWindow
        projectManager.setProjectChangeListener(project -> {
            // MainWindow already handles project changes via its own listener
            // This is just for any additional NovaStudio-level handling
        });

        // Handle close request
        stage.setOnCloseRequest(e -> {
            // MainWindow handles saveWindowState and settings.save in its close handler
            shutdown();
        });
    }

    private void shutdown() {
        // Save settings
        settings.save();

        // Close project
        projectManager.closeProject();

        // Shutdown extension manager
        if (extensionManager != null) {
            for (ExtensionManager.ExtensionDescriptor desc : extensionManager.getLoadedExtensions()) {
                extensionManager.unloadExtension(desc.id());
            }
        }

        Platform.exit();
    }
}