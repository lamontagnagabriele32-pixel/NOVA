package dev.nova.devtools.config;

import javafx.beans.property.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Manages application settings with persistence.
 * Uses Java Preferences API for cross-platform settings storage.
 */
public final class Settings {

    private static final Settings INSTANCE = new Settings();
    private final Preferences prefs = Preferences.userNodeForPackage(Settings.class);
    private final Map<String, Object> defaults = new HashMap<>();

    // General settings
    public final StringProperty theme = new SimpleStringProperty("dark");
    public final BooleanProperty showLineNumbers = new SimpleBooleanProperty(true);
    public final BooleanProperty wordWrap = new SimpleBooleanProperty(false);
    public final IntegerProperty tabSize = new SimpleIntegerProperty(4);
    public final BooleanProperty insertSpaces = new SimpleBooleanProperty(true);
    public final StringProperty fontFamily = new SimpleStringProperty("JetBrains Mono");
    public final IntegerProperty fontSize = new SimpleIntegerProperty(13);

    // Editor settings
    public final BooleanProperty autoSave = new SimpleBooleanProperty(true);
    public final BooleanProperty autoComplete = new SimpleBooleanProperty(true);
    public final BooleanProperty bracketMatching = new SimpleBooleanProperty(true);
    public final BooleanProperty minimap = new SimpleBooleanProperty(false);

    // Terminal settings
    public final StringProperty shell = new SimpleStringProperty(System.getProperty("os.name").toLowerCase().contains("win") ? "cmd.exe" : "bash");
    public final IntegerProperty terminalFontSize = new SimpleIntegerProperty(12);

    // Build settings
    public final StringProperty javaHome = new SimpleStringProperty(System.getProperty("java.home"));
    public final BooleanProperty buildOnSave = new SimpleBooleanProperty(false);

    // Window state
    public final DoubleProperty windowX = new SimpleDoubleProperty(100);
    public final DoubleProperty windowY = new SimpleDoubleProperty(100);
    public final DoubleProperty windowWidth = new SimpleDoubleProperty(1200);
    public final DoubleProperty windowHeight = new SimpleDoubleProperty(800);
    public final BooleanProperty windowMaximized = new SimpleBooleanProperty(false);

    // Split pane positions
    public final DoubleProperty sidebarWidth = new SimpleDoubleProperty(280);
    public final DoubleProperty bottomPanelHeight = new SimpleDoubleProperty(200);
    public final DoubleProperty editorSplitPosition = new SimpleDoubleProperty(0.7);

    private Settings() {
        registerDefaults();
        load();
    }

    public static Settings getInstance() {
        return INSTANCE;
    }

    private void registerDefaults() {
        defaults.put("theme", "dark");
        defaults.put("showLineNumbers", true);
        defaults.put("wordWrap", false);
        defaults.put("tabSize", 4);
        defaults.put("insertSpaces", true);
        defaults.put("fontFamily", "JetBrains Mono");
        defaults.put("fontSize", 13);
        defaults.put("autoSave", true);
        defaults.put("autoComplete", true);
        defaults.put("bracketMatching", true);
        defaults.put("minimap", false);
        defaults.put("shell", System.getProperty("os.name").toLowerCase().contains("win") ? "cmd.exe" : "bash");
        defaults.put("terminalFontSize", 12);
        defaults.put("javaHome", System.getProperty("java.home"));
        defaults.put("buildOnSave", false);
        defaults.put("windowX", 100.0);
        defaults.put("windowY", 100.0);
        defaults.put("windowWidth", 1200.0);
        defaults.put("windowHeight", 800.0);
        defaults.put("windowMaximized", false);
        defaults.put("sidebarWidth", 280.0);
        defaults.put("bottomPanelHeight", 200.0);
        defaults.put("editorSplitPosition", 0.7);
    }

    public void load() {
        theme.set(prefs.get("theme", (String) defaults.get("theme")));
        showLineNumbers.set(prefs.getBoolean("showLineNumbers", (Boolean) defaults.get("showLineNumbers")));
        wordWrap.set(prefs.getBoolean("wordWrap", (Boolean) defaults.get("wordWrap")));
        tabSize.set(prefs.getInt("tabSize", (Integer) defaults.get("tabSize")));
        insertSpaces.set(prefs.getBoolean("insertSpaces", (Boolean) defaults.get("insertSpaces")));
        fontFamily.set(prefs.get("fontFamily", (String) defaults.get("fontFamily")));
        fontSize.set(prefs.getInt("fontSize", (Integer) defaults.get("fontSize")));
        autoSave.set(prefs.getBoolean("autoSave", (Boolean) defaults.get("autoSave")));
        autoComplete.set(prefs.getBoolean("autoComplete", (Boolean) defaults.get("autoComplete")));
        bracketMatching.set(prefs.getBoolean("bracketMatching", (Boolean) defaults.get("bracketMatching")));
        minimap.set(prefs.getBoolean("minimap", (Boolean) defaults.get("minimap")));
        shell.set(prefs.get("shell", (String) defaults.get("shell")));
        terminalFontSize.set(prefs.getInt("terminalFontSize", (Integer) defaults.get("terminalFontSize")));
        javaHome.set(prefs.get("javaHome", (String) defaults.get("javaHome")));
        buildOnSave.set(prefs.getBoolean("buildOnSave", (Boolean) defaults.get("buildOnSave")));
        windowX.set(prefs.getDouble("windowX", (Double) defaults.get("windowX")));
        windowY.set(prefs.getDouble("windowY", (Double) defaults.get("windowY")));
        windowWidth.set(prefs.getDouble("windowWidth", (Double) defaults.get("windowWidth")));
        windowHeight.set(prefs.getDouble("windowHeight", (Double) defaults.get("windowHeight")));
        windowMaximized.set(prefs.getBoolean("windowMaximized", (Boolean) defaults.get("windowMaximized")));
        sidebarWidth.set(prefs.getDouble("sidebarWidth", (Double) defaults.get("sidebarWidth")));
        bottomPanelHeight.set(prefs.getDouble("bottomPanelHeight", (Double) defaults.get("bottomPanelHeight")));
        editorSplitPosition.set(prefs.getDouble("editorSplitPosition", (Double) defaults.get("editorSplitPosition")));
    }

    public void save() {
        prefs.put("theme", theme.get());
        prefs.putBoolean("showLineNumbers", showLineNumbers.get());
        prefs.putBoolean("wordWrap", wordWrap.get());
        prefs.putInt("tabSize", tabSize.get());
        prefs.putBoolean("insertSpaces", insertSpaces.get());
        prefs.put("fontFamily", fontFamily.get());
        prefs.putInt("fontSize", fontSize.get());
        prefs.putBoolean("autoSave", autoSave.get());
        prefs.putBoolean("autoComplete", autoComplete.get());
        prefs.putBoolean("bracketMatching", bracketMatching.get());
        prefs.putBoolean("minimap", minimap.get());
        prefs.put("shell", shell.get());
        prefs.putInt("terminalFontSize", terminalFontSize.get());
        prefs.put("javaHome", javaHome.get());
        prefs.putBoolean("buildOnSave", buildOnSave.get());
        prefs.putDouble("windowX", windowX.get());
        prefs.putDouble("windowY", windowY.get());
        prefs.putDouble("windowWidth", windowWidth.get());
        prefs.putDouble("windowHeight", windowHeight.get());
        prefs.putBoolean("windowMaximized", windowMaximized.get());
        prefs.putDouble("sidebarWidth", sidebarWidth.get());
        prefs.putDouble("bottomPanelHeight", bottomPanelHeight.get());
        prefs.putDouble("editorSplitPosition", editorSplitPosition.get());

        try {
            prefs.flush();
        } catch (BackingStoreException e) {
            System.err.println("Failed to save settings: " + e.getMessage());
        }
    }

    public void resetToDefaults() {
        theme.set((String) defaults.get("theme"));
        showLineNumbers.set((Boolean) defaults.get("showLineNumbers"));
        wordWrap.set((Boolean) defaults.get("wordWrap"));
        tabSize.set((Integer) defaults.get("tabSize"));
        insertSpaces.set((Boolean) defaults.get("insertSpaces"));
        fontFamily.set((String) defaults.get("fontFamily"));
        fontSize.set((Integer) defaults.get("fontSize"));
        autoSave.set((Boolean) defaults.get("autoSave"));
        autoComplete.set((Boolean) defaults.get("autoComplete"));
        bracketMatching.set((Boolean) defaults.get("bracketMatching"));
        minimap.set((Boolean) defaults.get("minimap"));
        shell.set((String) defaults.get("shell"));
        terminalFontSize.set((Integer) defaults.get("terminalFontSize"));
        javaHome.set((String) defaults.get("javaHome"));
        buildOnSave.set((Boolean) defaults.get("buildOnSave"));
        windowX.set((Double) defaults.get("windowX"));
        windowY.set((Double) defaults.get("windowY"));
        windowWidth.set((Double) defaults.get("windowWidth"));
        windowHeight.set((Double) defaults.get("windowHeight"));
        windowMaximized.set((Boolean) defaults.get("windowMaximized"));
        sidebarWidth.set((Double) defaults.get("sidebarWidth"));
        bottomPanelHeight.set((Double) defaults.get("bottomPanelHeight"));
        editorSplitPosition.set((Double) defaults.get("editorSplitPosition"));
        save();
    }

    public void exportSettings(Path path) throws IOException {
        Properties props = new Properties();
        props.setProperty("theme", theme.get());
        props.setProperty("showLineNumbers", String.valueOf(showLineNumbers.get()));
        props.setProperty("wordWrap", String.valueOf(wordWrap.get()));
        props.setProperty("tabSize", String.valueOf(tabSize.get()));
        props.setProperty("insertSpaces", String.valueOf(insertSpaces.get()));
        props.setProperty("fontFamily", fontFamily.get());
        props.setProperty("fontSize", String.valueOf(fontSize.get()));
        props.setProperty("autoSave", String.valueOf(autoSave.get()));
        props.setProperty("autoComplete", String.valueOf(autoComplete.get()));
        props.setProperty("bracketMatching", String.valueOf(bracketMatching.get()));
        props.setProperty("minimap", String.valueOf(minimap.get()));
        props.setProperty("shell", shell.get());
        props.setProperty("terminalFontSize", String.valueOf(terminalFontSize.get()));
        props.setProperty("javaHome", javaHome.get());
        props.setProperty("buildOnSave", String.valueOf(buildOnSave.get()));
        props.setProperty("windowX", String.valueOf(windowX.get()));
        props.setProperty("windowY", String.valueOf(windowY.get()));
        props.setProperty("windowWidth", String.valueOf(windowWidth.get()));
        props.setProperty("windowHeight", String.valueOf(windowHeight.get()));
        props.setProperty("windowMaximized", String.valueOf(windowMaximized.get()));
        props.setProperty("sidebarWidth", String.valueOf(sidebarWidth.get()));
        props.setProperty("bottomPanelHeight", String.valueOf(bottomPanelHeight.get()));
        props.setProperty("editorSplitPosition", String.valueOf(editorSplitPosition.get()));
        try (OutputStream out = Files.newOutputStream(path)) {
            props.store(out, "Nova Studio Settings Export");
        }
    }

    public void importSettings(Path path) throws IOException {
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            props.load(in);
        }
        if (props.containsKey("theme")) theme.set(props.getProperty("theme"));
        if (props.containsKey("showLineNumbers")) showLineNumbers.set(Boolean.parseBoolean(props.getProperty("showLineNumbers")));
        if (props.containsKey("wordWrap")) wordWrap.set(Boolean.parseBoolean(props.getProperty("wordWrap")));
        if (props.containsKey("tabSize")) tabSize.set(Integer.parseInt(props.getProperty("tabSize")));
        if (props.containsKey("insertSpaces")) insertSpaces.set(Boolean.parseBoolean(props.getProperty("insertSpaces")));
        if (props.containsKey("fontFamily")) fontFamily.set(props.getProperty("fontFamily"));
        if (props.containsKey("fontSize")) fontSize.set(Integer.parseInt(props.getProperty("fontSize")));
        if (props.containsKey("autoSave")) autoSave.set(Boolean.parseBoolean(props.getProperty("autoSave")));
        if (props.containsKey("autoComplete")) autoComplete.set(Boolean.parseBoolean(props.getProperty("autoComplete")));
        if (props.containsKey("bracketMatching")) bracketMatching.set(Boolean.parseBoolean(props.getProperty("bracketMatching")));
        if (props.containsKey("minimap")) minimap.set(Boolean.parseBoolean(props.getProperty("minimap")));
        if (props.containsKey("shell")) shell.set(props.getProperty("shell"));
        if (props.containsKey("terminalFontSize")) terminalFontSize.set(Integer.parseInt(props.getProperty("terminalFontSize")));
        if (props.containsKey("javaHome")) javaHome.set(props.getProperty("javaHome"));
        if (props.containsKey("buildOnSave")) buildOnSave.set(Boolean.parseBoolean(props.getProperty("buildOnSave")));
        if (props.containsKey("windowX")) windowX.set(Double.parseDouble(props.getProperty("windowX")));
        if (props.containsKey("windowY")) windowY.set(Double.parseDouble(props.getProperty("windowY")));
        if (props.containsKey("windowWidth")) windowWidth.set(Double.parseDouble(props.getProperty("windowWidth")));
        if (props.containsKey("windowHeight")) windowHeight.set(Double.parseDouble(props.getProperty("windowHeight")));
        if (props.containsKey("windowMaximized")) windowMaximized.set(Boolean.parseBoolean(props.getProperty("windowMaximized")));
        if (props.containsKey("sidebarWidth")) sidebarWidth.set(Double.parseDouble(props.getProperty("sidebarWidth")));
        if (props.containsKey("bottomPanelHeight")) bottomPanelHeight.set(Double.parseDouble(props.getProperty("bottomPanelHeight")));
        if (props.containsKey("editorSplitPosition")) editorSplitPosition.set(Double.parseDouble(props.getProperty("editorSplitPosition")));
        save();
    }

    /**
     * Gets a raw string preference value.
     */
    public String getRawPreference(String key, String defaultValue) {
        return prefs.get(key, defaultValue);
    }

    /**
     * Sets a raw string preference value.
     */
    public void setRawPreference(String key, String value) {
        prefs.put(key, value);
        try {
            prefs.flush();
        } catch (BackingStoreException e) {
            System.err.println("Failed to save preference: " + e.getMessage());
        }
    }
}