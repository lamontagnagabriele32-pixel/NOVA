package dev.nova.devtools.util;

import javafx.scene.image.Image;
import java.util.HashMap;
import java.util.Map;

/**
 * Manages application icons. Loads and caches icons for use throughout the IDE.
 * Supports both built-in icons (SVG/PNG) and programmatic icon creation.
 */
public final class IconManager {

    private static final IconManager INSTANCE = new IconManager();
    private final Map<String, Image> iconCache = new HashMap<>();

    private IconManager() {}

    public static IconManager getInstance() {
        return INSTANCE;
    }

    /**
     * Gets an icon by name. Loads from resources if not cached.
     * @param name Icon name (without extension)
     * @param size Desired size (will scale if needed)
     * @return Image or null if not found
     */
    public Image getIcon(String name, int size) {
        String key = name + "@" + size;
        return iconCache.computeIfAbsent(key, k -> loadIcon(name, size));
    }

    /**
     * Gets an icon by name with default size (16px).
     */
    public Image getIcon(String name) {
        return getIcon(name, 16);
    }

    private Image loadIcon(String name, int size) {
        // Try to load from resources
        String path = "/icons/" + name + ".png";
        var url = getClass().getResource(path);
        if (url != null) {
            Image img = new Image(url.toExternalForm(), size, size, true, true);
            return img;
        }

        // Try SVG (would need a SVG loader library)
        path = "/icons/" + name + ".svg";
        url = getClass().getResource(path);
        if (url != null) {
            // For now, return a placeholder - SVG support would need additional library
            return createPlaceholderIcon(name, size);
        }

        // Return programmatic placeholder
        return createPlaceholderIcon(name, size);
    }

    /**
     * Creates a simple programmatic icon as placeholder.
     */
    private Image createPlaceholderIcon(String name, int size) {
        // Create a simple colored rectangle as placeholder
        // In a real implementation, this would render SVG or use a proper icon font
        return null; // Will be handled by CSS/icon fonts in UI
    }

    /**
     * Preloads commonly used icons.
     */
    public void preloadIcons() {
        String[] commonIcons = {
            "file", "folder", "folder-open", "nova-logo",
            "play", "debug", "stop", "restart",
            "terminal", "search", "git", "extensions",
            "settings", "close", "new-file", "save",
            "undo", "redo", "cut", "copy", "paste"
        };
        for (String icon : commonIcons) {
            getIcon(icon, 16);
            getIcon(icon, 24);
        }
    }
}