package dev.nova.devtools.ui;

import dev.nova.devtools.Project;
import dev.nova.devtools.config.Settings;
import javafx.beans.binding.Bindings;
import javafx.beans.property.*;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import java.nio.file.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Status bar at the bottom of the IDE.
 * Shows project info, file info, cursor position, encoding, line ending, theme, etc.
 */
public class StatusBar {

    private final HBox root = new HBox();
    private final Settings settings = Settings.getInstance();

    // Left side items
    private final Label projectLabel = new Label("No Project");
    private final Label fileLabel = new Label("No File");
    private final Label modifiedIndicator = new Label("");

    // Right side items
    private final Label cursorPosition = new Label("Ln 1, Col 1");
    private final Label encodingLabel = new Label("UTF-8");
    private final Label lineEndingLabel = new Label("LF");
    private final Label languageLabel = new Label("Plain Text");
    private final ComboBox<String> languageSelector = new ComboBox<>();
    private final Label themeLabel = new Label();
    private final Button themeButton = new Button();
    private final Label timeLabel = new Label();
    private final Label statusLabel = new Label("Ready");

    private Project currentProject;
    private Path currentFile;
    private boolean modified = false;

    public StatusBar() {
        initialize();
    }

    private void initialize() {
        root.getStyleClass().add("status-bar");
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(0, 10, 0, 10));
        root.setSpacing(15);
        root.setPrefHeight(24);
        root.setMinHeight(24);
        root.setMaxHeight(24);

        // Left side - Project and file info
        HBox leftBox = new HBox(10);
        leftBox.setAlignment(Pos.CENTER_LEFT);

        projectLabel.getStyleClass().add("status-project");
        fileLabel.getStyleClass().add("status-file");
        modifiedIndicator.getStyleClass().add("status-modified");
        modifiedIndicator.setText("●");
        modifiedIndicator.setVisible(false);

        leftBox.getChildren().addAll(projectLabel, fileLabel, modifiedIndicator);

        // Center - Status message
        HBox centerBox = new HBox();
        centerBox.setAlignment(Pos.CENTER);
        HBox.setHgrow(centerBox, Priority.ALWAYS);
        statusLabel.getStyleClass().add("status-message");
        centerBox.getChildren().add(statusLabel);

        // Right side - Editor info
        HBox rightBox = new HBox(15);
        rightBox.setAlignment(Pos.CENTER_RIGHT);

        cursorPosition.getStyleClass().add("status-cursor");
        cursorPosition.setOnMouseClicked(e -> showGoToLineDialog());

        encodingLabel.getStyleClass().add("status-item");
        encodingLabel.setOnMouseClicked(e -> showEncodingDialog());

        lineEndingLabel.getStyleClass().add("status-item");
        lineEndingLabel.setOnMouseClicked(e -> showLineEndingDialog());

        languageLabel.getStyleClass().add("status-item");
        languageLabel.setOnMouseClicked(e -> languageSelector.show());

        // Language selector (hidden, shown on click)
        languageSelector.getItems().addAll(
            "Plain Text", "NOVA", "Java", "JSON", "Markdown", "XML", "YAML", "Properties"
        );
        languageSelector.setVisible(false);
        languageSelector.setManaged(false);
        languageSelector.setOnAction(e -> {
            languageLabel.setText(languageSelector.getValue());
            languageSelector.hide();
        });
        languageSelector.focusedProperty().addListener((obs, old, newVal) -> {
            if (!newVal) languageSelector.hide();
        });

        themeButton.getStyleClass().add("status-theme-button");
        themeButton.setOnAction(e -> toggleTheme());
        updateThemeButton();

        timeLabel.getStyleClass().add("status-time");
        updateTime();
        // Update time every minute
        javafx.animation.AnimationTimer timer = new javafx.animation.AnimationTimer() {
            private long lastUpdate = 0;
            @Override
            public void handle(long now) {
                if (now - lastUpdate > 60_000_000_000L) { // 60 seconds
                    updateTime();
                    lastUpdate = now;
                }
            }
        };
        timer.start();

        rightBox.getChildren().addAll(
            cursorPosition,
            new Separator() {{ setOrientation(javafx.geometry.Orientation.VERTICAL); }},
            encodingLabel,
            lineEndingLabel,
            languageLabel,
            themeButton,
            timeLabel
        );

        root.getChildren().addAll(leftBox, centerBox, rightBox);
    }

    private void updateTime() {
        timeLabel.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
    }

    private void updateThemeButton() {
        String theme = settings.theme.get();
        themeButton.setText(theme.equals("dark") ? "☀" : "🌙");
        themeButton.setTooltip(new Tooltip("Switch to " + (theme.equals("dark") ? "Light" : "Dark") + " Theme"));
    }

    private void toggleTheme() {
        dev.nova.devtools.util.ThemeManager.Theme newTheme =
            dev.nova.devtools.util.ThemeManager.getInstance().getCurrentTheme() == dev.nova.devtools.util.ThemeManager.Theme.DARK
            ? dev.nova.devtools.util.ThemeManager.Theme.LIGHT
            : dev.nova.devtools.util.ThemeManager.Theme.DARK;
        dev.nova.devtools.util.ThemeManager.getInstance().setTheme(newTheme);
        settings.theme.set(newTheme.name().toLowerCase());
        dev.nova.devtools.util.ThemeManager.getInstance().applyTheme(root.getScene());
        settings.save();
        updateThemeButton();
    }

    private void showGoToLineDialog() {
        // In real implementation, show a dialog to go to line
    }

    private void showEncodingDialog() {
        // Show encoding selection dialog
    }

    private void showLineEndingDialog() {
        // Show line ending selection dialog
    }

    public void setProject(Project project) {
        this.currentProject = project;
        if (project != null) {
            projectLabel.setText(project.manifest().id() + " v" + project.manifest().version());
            projectLabel.setTooltip(new Tooltip(project.dir().toString()));
        } else {
            projectLabel.setText("No Project");
            projectLabel.setTooltip(null);
        }
    }

    public void clearProject() {
        this.currentProject = null;
        projectLabel.setText("No Project");
        projectLabel.setTooltip(null);
    }

    public void setFile(Path file) {
        this.currentFile = file;
        if (file != null) {
            fileLabel.setText(file.getFileName().toString());
            fileLabel.setTooltip(new Tooltip(file.toString()));

            // Detect language from extension
            String ext = getFileExtension(file);
            String language = switch (ext) {
                case "nova" -> "NOVA";
                case "java" -> "Java";
                case "json" -> "JSON";
                case "md" -> "Markdown";
                case "xml" -> "XML";
                case "yaml", "yml" -> "YAML";
                case "properties" -> "Properties";
                case "txt" -> "Plain Text";
                default -> "Plain Text";
            };
            languageLabel.setText(language);
        } else {
            fileLabel.setText("No File");
            fileLabel.setTooltip(null);
            languageLabel.setText("Plain Text");
        }
        modifiedIndicator.setVisible(false);
        modified = false;
    }

    public void setModified(boolean modified) {
        this.modified = modified;
        modifiedIndicator.setVisible(modified);
        if (modified && currentFile != null) {
            fileLabel.setText(currentFile.getFileName() + " ●");
        } else if (currentFile != null) {
            fileLabel.setText(currentFile.getFileName().toString());
        }
    }

    public void setCursorPosition(int line, int column) {
        cursorPosition.setText("Ln " + line + ", Col " + column);
    }

    public void setStatus(String status) {
        statusLabel.setText(status);
    }

    public void clearStatus() {
        statusLabel.setText("Ready");
    }

    private String getFileExtension(Path file) {
        String name = file.getFileName().toString();
        int idx = name.lastIndexOf('.');
        return idx > 0 ? name.substring(idx + 1).toLowerCase() : "";
    }

    public HBox getRoot() {
        return root;
    }
}