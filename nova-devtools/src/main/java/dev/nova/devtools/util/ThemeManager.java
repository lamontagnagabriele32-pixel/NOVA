package dev.nova.devtools.util;

import javafx.scene.Scene;

/**
 * Manages application themes (dark/light) and provides consistent styling.
 * Centralizes all color definitions for easy maintenance.
 */
public final class ThemeManager {

    private static final ThemeManager INSTANCE = new ThemeManager();
    private Theme currentTheme = Theme.DARK;

    private ThemeManager() {}

    public static ThemeManager getInstance() {
        return INSTANCE;
    }

    public enum Theme {
        DARK,
        LIGHT
    }

    public Theme getCurrentTheme() {
        return currentTheme;
    }

    public void setTheme(Theme theme) {
        this.currentTheme = theme;
    }

    public void applyTheme(Scene scene) {
        scene.getStylesheets().clear();
        String cssPath = "/themes/" + (currentTheme == Theme.DARK ? "dark" : "light") + ".css";
        scene.getStylesheets().add(getClass().getResource(cssPath).toExternalForm());
    }

    // Color constants for programmatic use
    public static final String BG_PRIMARY = "#0f172a";
    public static final String BG_SECONDARY = "#1e293b";
    public static final String BG_TERTIARY = "#334155";
    public static final String BG_HOVER = "#475569";

    public static final String TEXT_PRIMARY = "#f8fafc";
    public static final String TEXT_SECONDARY = "#cbd5e1";
    public static final String TEXT_MUTED = "#94a3b8";

    public static final String BORDER = "#334155";
    public static final String BORDER_FOCUS = "#6366f1";

    public static final String ACCENT_PRIMARY = "#6366f1";
    public static final String ACCENT_PRIMARY_DARK = "#4f46e5";
    public static final String ACCENT_PRIMARY_LIGHT = "#818cf8";
    public static final String ACCENT_SECONDARY = "#06b6d4";
    public static final String ACCENT_SUCCESS = "#22c55e";
    public static final String ACCENT_WARNING = "#f59e0b";
    public static final String ACCENT_ERROR = "#ef4444";

    public static final String SHADOW_SM = "0 1px 2px rgba(0, 0, 0, 0.3)";
    public static final String SHADOW_MD = "0 4px 6px rgba(0, 0, 0, 0.4)";
    public static final String SHADOW_LG = "0 10px 15px rgba(0, 0, 0, 0.5)";

    public static final int RADIUS_SM = 4;
    public static final int RADIUS_MD = 8;
    public static final int RADIUS_LG = 12;

    public static final int SPACING_XS = 4;
    public static final int SPACING_SM = 8;
    public static final int SPACING_MD = 16;
    public static final int SPACING_LG = 24;
    public static final int SPACING_XL = 32;
}