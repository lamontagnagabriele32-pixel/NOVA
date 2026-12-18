package dev.nova.devtools.extension;

import dev.nova.devtools.ui.MainWindow;
import dev.nova.devtools.ui.EditorArea;
import dev.nova.devtools.editor.NovaSyntaxEditor;
import dev.nova.devtools.Project;
import javafx.application.Platform;
import java.io.*;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Nova Extension API - allows third-party developers to create plugins for Nova Studio.
 * Extensions can:
 * - Add menu items and toolbar buttons
 * - Register custom file types and editors
 * - Hook into the build/run/debug lifecycle
 * - Provide custom language support
 * - Add sidebar views and panels
 * - Register commands and keybindings
 */
public final class ExtensionManager {

    private static ExtensionManager instance;
    private final Map<String, Extension> loadedExtensions = new ConcurrentHashMap<>();
    private final Map<String, ExtensionDescriptor> descriptors = new ConcurrentHashMap<>();
    private final List<ExtensionPoint> extensionPoints = new ArrayList<>();
    private final Path extensionsDir;
    private final MainWindow mainWindow;
    private final ClassLoader extensionClassLoader;
    private final EventBus eventBus = new EventBus();

    private ExtensionManager(MainWindow mainWindow) {
        this.mainWindow = mainWindow;
        this.extensionsDir = Paths.get(System.getProperty("user.home"), ".nova", "extensions");
        try {
            Files.createDirectories(extensionsDir);
        } catch (IOException e) {
            throw new RuntimeException("Failed to create extensions directory", e);
        }

        // Create a class loader for extensions
        this.extensionClassLoader = createExtensionClassLoader();

        // Register built-in extension points
        registerBuiltInExtensionPoints();
    }

    public static ExtensionManager getInstance() {
        return instance;
    }

    public static void initialize(MainWindow mainWindow) {
        instance = new ExtensionManager(mainWindow);
    }

    private ClassLoader createExtensionClassLoader() {
        try {
            // Collect all extension JARs
            List<URL> urls = new ArrayList<>();
            try (var stream = Files.list(extensionsDir)) {
                stream.filter(p -> p.toString().endsWith(".jar"))
                      .forEach(p -> {
                          try { urls.add(p.toUri().toURL()); } catch (IOException ignored) {}
                      });
            }
            return new URLClassLoader(urls.toArray(new URL[0]), getClass().getClassLoader());
        } catch (IOException e) {
            throw new RuntimeException("Failed to create extension class loader", e);
        }
    }

    public void loadExtensions() {
        try (var stream = Files.list(extensionsDir)) {
            stream.filter(p -> p.toString().endsWith(".jar"))
                  .forEach(this::loadExtension);
        } catch (IOException e) {
            System.err.println("[ExtensionManager] Failed to scan extensions directory: " + e);
        }
    }

    void loadExtension(Path jarPath) {
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            Manifest manifest = jar.getManifest();
            if (manifest == null) {
                System.err.println("[ExtensionManager] No manifest in " + jarPath);
                return;
            }

            String mainClass = manifest.getMainAttributes().getValue("Nova-Extension-Class");
            if (mainClass == null) {
                System.err.println("[ExtensionManager] No Nova-Extension-Class in manifest: " + jarPath);
                return;
            }

            String id = manifest.getMainAttributes().getValue("Nova-Extension-ID");
            String name = manifest.getMainAttributes().getValue("Nova-Extension-Name");
            String version = manifest.getMainAttributes().getValue("Nova-Extension-Version");
            String description = manifest.getMainAttributes().getValue("Nova-Extension-Description");

            if (id == null || name == null || version == null) {
                System.err.println("[ExtensionManager] Missing required manifest attributes in: " + jarPath);
                return;
            }

            ExtensionDescriptor descriptor = new ExtensionDescriptor(id, name, version, description, jarPath, mainClass);

            // Load the extension class
            Class<?> clazz = extensionClassLoader.loadClass(mainClass);
            Extension extension = (Extension) clazz.getDeclaredConstructor().newInstance();

            // Initialize the extension
            ExtensionContext context = new ExtensionContext(this, mainWindow, descriptor);
            extension.activate(context);

            loadedExtensions.put(id, extension);
            descriptors.put(id, descriptor);

            System.err.println("[ExtensionManager] Loaded extension: " + name + " (" + id + ") v" + version);

        } catch (Exception e) {
            System.err.println("[ExtensionManager] Failed to load extension " + jarPath + ": " + e);
        }
    }

    public void unloadExtension(String extensionId) {
        Extension extension = loadedExtensions.remove(extensionId);
        ExtensionDescriptor descriptor = descriptors.remove(extensionId);

        if (extension != null && descriptor != null) {
            try {
                ExtensionContext context = new ExtensionContext(this, mainWindow, descriptor);
                extension.deactivate(context);
                System.err.println("[ExtensionManager] Unloaded extension: " + descriptor.name());
            } catch (Exception e) {
                System.err.println("[ExtensionManager] Error unloading extension " + extensionId + ": " + e);
            }
        }
    }

    public void reloadExtension(String extensionId) {
        ExtensionDescriptor descriptor = descriptors.get(extensionId);
        if (descriptor != null) {
            unloadExtension(extensionId);
            loadExtension(descriptor.jarPath());
        }
    }

    public List<ExtensionDescriptor> getLoadedExtensions() {
        return new ArrayList<>(descriptors.values());
    }

    public Extension getExtension(String extensionId) {
        return loadedExtensions.get(extensionId);
    }

    // Extension point registration
    public void registerExtensionPoint(ExtensionPoint point) {
        extensionPoints.add(point);
    }

    public <T extends ExtensionPoint> Optional<T> getExtensionPoint(Class<T> type) {
        for (ExtensionPoint point : extensionPoints) {
            if (type.isInstance(point)) {
                return Optional.of(type.cast(point));
            }
        }
        return Optional.empty();
    }

    public EventBus getEventBus() {
        return eventBus;
    }

    private void registerBuiltInExtensionPoints() {
        // Menu extension point
        registerExtensionPoint(new MenuExtensionPoint(mainWindow));

        // Editor extension point
        registerExtensionPoint(new EditorExtensionPoint());

        // Project extension point
        registerExtensionPoint(new ProjectExtensionPoint());

        // Build extension point
        registerExtensionPoint(new BuildExtensionPoint());

        // Debug extension point
        registerExtensionPoint(new DebugExtensionPoint());

        // Sidebar extension point
        registerExtensionPoint(new SidebarExtensionPoint(mainWindow));
    }

    // Extension interfaces
    public interface Extension {
        void activate(ExtensionContext context);
        void deactivate(ExtensionContext context);
    }

    public record ExtensionDescriptor(
        String id,
        String name,
        String version,
        String description,
        Path jarPath,
        String mainClass
    ) {}

    public static class ExtensionContext {
        private final ExtensionManager manager;
        private final MainWindow mainWindow;
        private final ExtensionDescriptor descriptor;
        private final Map<String, Object> storage = new HashMap<>();

        public ExtensionContext(ExtensionManager manager, MainWindow mainWindow, ExtensionDescriptor descriptor) {
            this.manager = manager;
            this.mainWindow = mainWindow;
            this.descriptor = descriptor;
        }

        public MainWindow getMainWindow() { return mainWindow; }
        public ExtensionDescriptor getDescriptor() { return descriptor; }
        public ExtensionManager getManager() { return manager; }

        public <T> T getStorage(String key) {
            return (T) storage.get(key);
        }

        public void setStorage(String key, Object value) {
            storage.put(key, value);
        }

        public void subscribe(String eventType, EventListener listener) {
            manager.eventBus.subscribe(eventType, listener);
        }

        public void unsubscribe(String eventType, EventListener listener) {
            manager.eventBus.unsubscribe(eventType, listener);
        }

        public void publish(String eventType, Object data) {
            manager.eventBus.publish(eventType, data);
        }
    }

    // Extension Points
    public interface ExtensionPoint {
        String getId();
        String getName();
    }

    public static class MenuExtensionPoint implements ExtensionPoint {
        private final MainWindow mainWindow;
        private final Map<String, MenuContribution> contributions = new HashMap<>();

        public MenuExtensionPoint(MainWindow mainWindow) {
            this.mainWindow = mainWindow;
        }

        public void addMenuItem(String menuPath, MenuContribution contribution) {
            contributions.put(menuPath, contribution);
            // Apply to actual menu
            applyContribution(menuPath, contribution);
        }

        public void removeMenuItem(String menuPath) {
            contributions.remove(menuPath);
        }

        private void applyContribution(String menuPath, MenuContribution contribution) {
            Platform.runLater(() -> {
                // Implementation would add menu items to mainWindow's menu bar
            });
        }

        @Override public String getId() { return "nova.menu"; }
        @Override public String getName() { return "Menu Contributions"; }
    }

    public static class MenuContribution {
        public final String label;
        public final String accelerator;
        public final Runnable action;
        public final String icon;

        public MenuContribution(String label, String accelerator, Runnable action, String icon) {
            this.label = label;
            this.accelerator = accelerator;
            this.action = action;
            this.icon = icon;
        }
    }

    public static class EditorExtensionPoint implements ExtensionPoint {
        private final Map<String, EditorContribution> contributions = new HashMap<>();

        public void registerEditor(String fileExtension, EditorContribution contribution) {
            contributions.put(fileExtension, contribution);
        }

        public void unregisterEditor(String fileExtension) {
            contributions.remove(fileExtension);
        }

        public Optional<EditorContribution> getEditor(String fileExtension) {
            return Optional.ofNullable(contributions.get(fileExtension));
        }

        @Override public String getId() { return "nova.editor"; }
        @Override public String getName() { return "Editor Contributions"; }
    }

    public static class EditorContribution {
        public final String languageId;
        public final Class<? extends NovaSyntaxEditor> editorClass;
        public final String[] fileExtensions;

        public EditorContribution(String languageId, Class<? extends NovaSyntaxEditor> editorClass, String[] fileExtensions) {
            this.languageId = languageId;
            this.editorClass = editorClass;
            this.fileExtensions = fileExtensions;
        }
    }

    public static class ProjectExtensionPoint implements ExtensionPoint {
        private final List<ProjectTemplate> templates = new ArrayList<>();

        public void addTemplate(ProjectTemplate template) {
            templates.add(template);
        }

        public void removeTemplate(String templateId) {
            templates.removeIf(t -> t.id().equals(templateId));
        }

        public List<ProjectTemplate> getTemplates() {
            return List.copyOf(templates);
        }

        @Override public String getId() { return "nova.projectTemplates"; }
        @Override public String getName() { return "Project Templates"; }
    }

    public record ProjectTemplate(String id, String name, String description, Path templateDir) {}

    public static class BuildExtensionPoint implements ExtensionPoint {
        private final List<BuildStep> preBuildSteps = new ArrayList<>();
        private final List<BuildStep> postBuildSteps = new ArrayList<>();

        public void addPreBuildStep(BuildStep step) {
            preBuildSteps.add(step);
        }

        public void addPostBuildStep(BuildStep step) {
            postBuildSteps.add(step);
        }

        public List<BuildStep> getPreBuildSteps() { return List.copyOf(preBuildSteps); }
        public List<BuildStep> getPostBuildSteps() { return List.copyOf(postBuildSteps); }

        @Override public String getId() { return "nova.buildSteps"; }
        @Override public String getName() { return "Build Steps"; }
    }

    public interface BuildStep {
        String getName();
        boolean execute(Project project, BuildContext context);
    }

    public static class BuildContext {
        public final Path outputDir;
        public final Map<String, String> properties = new HashMap<>();

        public BuildContext(Path outputDir) {
            this.outputDir = outputDir;
        }
    }

    public static class DebugExtensionPoint implements ExtensionPoint {
        private final List<DebugConfigurationProvider> providers = new ArrayList<>();

        public void registerProvider(DebugConfigurationProvider provider) {
            providers.add(provider);
        }

        public List<DebugConfigurationProvider> getProviders() {
            return List.copyOf(providers);
        }

        @Override public String getId() { return "nova.debugConfigurations"; }
        @Override public String getName() { return "Debug Configurations"; }
    }

    public interface DebugConfigurationProvider {
        String getType();
        String getName();
        Map<String, Object> getDefaultConfiguration();
        boolean validateConfiguration(Map<String, Object> config);
    }

    public static class SidebarExtensionPoint implements ExtensionPoint {
        private final MainWindow mainWindow;
        private final Map<String, SidebarView> views = new HashMap<>();

        public SidebarExtensionPoint(MainWindow mainWindow) {
            this.mainWindow = mainWindow;
        }

        public void registerView(SidebarView view) {
            views.put(view.id(), view);
            // Add to sidebar
        }

        public void unregisterView(String viewId) {
            views.remove(viewId);
        }

        @Override public String getId() { return "nova.sidebarViews"; }
        @Override public String getName() { return "Sidebar Views"; }
    }

    public interface SidebarView {
        String id();
        String title();
        Object getContent(); // Returns a JavaFX Node
        default boolean isVisible() { return true; }
    }

    // Event Bus for inter-extension communication
    public static class EventBus {
        private final Map<String, List<EventListener>> listeners = new ConcurrentHashMap<>();

        public void subscribe(String eventType, EventListener listener) {
            listeners.computeIfAbsent(eventType, k -> new ArrayList<>()).add(listener);
        }

        public void unsubscribe(String eventType, EventListener listener) {
            List<EventListener> list = listeners.get(eventType);
            if (list != null) list.remove(listener);
        }

        public void publish(String eventType, Object data) {
            List<EventListener> list = listeners.get(eventType);
            if (list != null) {
                for (EventListener listener : list) {
                    try {
                        listener.onEvent(eventType, data);
                    } catch (Exception e) {
                        System.err.println("[EventBus] Error in listener for " + eventType + ": " + e);
                    }
                }
            }
        }
    }

    @FunctionalInterface
    public interface EventListener {
        void onEvent(String eventType, Object data);
    }
}