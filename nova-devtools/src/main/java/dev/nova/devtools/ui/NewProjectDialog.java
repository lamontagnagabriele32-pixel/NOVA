package dev.nova.devtools.ui;

import dev.nova.devtools.project.ProjectManager;
import dev.nova.devtools.project.ProjectManager.ProjectTemplate;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Dialog for creating a new project from a template.
 */
public class NewProjectDialog extends Dialog<Path> {

    public NewProjectDialog(Window owner) {
        setTitle("Create New Project");
        setHeaderText("Select a template for your new NOVA mod project");
        initOwner(owner);

        // Set up dialog pane
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        getDialogPane().setMinWidth(500);

        VBox content = new VBox(15);
        content.setPadding(new Insets(20));
        content.setAlignment(Pos.TOP_LEFT);

        // Template selection
        Label templateLabel = new Label("Project Template:");
        templateLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");

        ToggleGroup templateGroup = new ToggleGroup();

        // Get templates from ProjectManager
        var templates = ProjectManager.getInstance().getTemplates();
        boolean first = true;
        VBox templateOptions = new VBox(8);
        templateOptions.setPadding(new Insets(10, 0, 10, 20));

        for (ProjectTemplate template : templates) {
            RadioButton rb = new RadioButton(template.name() + " — " + template.description());
            rb.setToggleGroup(templateGroup);
            rb.setUserData(template);
            rb.setWrapText(true);
            if (first) {
                rb.setSelected(true);
                first = false;
            }
            templateOptions.getChildren().add(rb);
        }

        // Library Mod Template (if not in templates)
        RadioButton libraryMod = new RadioButton("Library Mod — For creating dependencies/shared code");
        libraryMod.setToggleGroup(templateGroup);
        libraryMod.setWrapText(true);
        templateOptions.getChildren().add(libraryMod);

        // Project location
        Label locationLabel = new Label("Project Location:");
        locationLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");

        HBox locationBox = new HBox(10);
        TextField locationField = new TextField();
        locationField.setPromptText("Select or enter project directory...");
        locationField.setPrefWidth(300);
        HBox.setHgrow(locationField, Priority.ALWAYS);

        Button browseBtn = new Button("Browse...");
        browseBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select Project Directory");
            chooser.setInitialDirectory(new java.io.File(System.getProperty("user.home")));
            java.io.File dir = chooser.showOpenDialog(owner);
            if (dir != null) {
                locationField.setText(dir.getAbsolutePath());
            }
        });

        locationBox.getChildren().addAll(locationField, browseBtn);

        // Project name (auto-filled from directory)
        Label nameLabel = new Label("Project Name:");
        nameLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");

        TextField nameField = new TextField();
        nameField.setPromptText("Enter project name (lowercase, no spaces)...");
        nameField.setPrefWidth(300);

        // Auto-fill name from directory
        locationField.textProperty().addListener((obs, old, newVal) -> {
            if (newVal != null && !newVal.isEmpty()) {
                java.io.File f = new java.io.File(newVal);
                String name = f.getName().toLowerCase().replaceAll("[^a-z0-9_-]", "-");
                if (!name.isEmpty() && nameField.getText().isEmpty()) {
                    nameField.setText(name);
                }
            }
        });

        content.getChildren().addAll(
            templateLabel, templateOptions,
            new Separator(),
            locationLabel, locationBox,
            new Separator(),
            nameLabel, nameField
        );

        getDialogPane().setContent(content);

        // Result converter
        setResultConverter(btn -> {
            if (btn == ButtonType.OK) {
                String location = locationField.getText().trim();
                String name = nameField.getText().trim();
                ProjectTemplate template = (ProjectTemplate) templateGroup.getSelectedToggle().getUserData();

                if (location.isEmpty()) {
                    showError("Please select a project directory");
                    return null;
                }
                if (name.isEmpty()) {
                    showError("Please enter a project name");
                    return null;
                }
                if (!name.matches("^[a-z0-9_-]+$")) {
                    showError("Project name must be lowercase with only letters, numbers, underscores, and hyphens");
                    return null;
                }

                try {
                    Path projectDir = Path.of(location).resolve(name);

                    // Check if directory already exists
                    if (java.nio.file.Files.exists(projectDir)) {
                        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                        confirm.setTitle("Directory Exists");
                        confirm.setHeaderText("Directory already exists");
                        confirm.setContentText("The directory '" + projectDir + "' already exists. Overwrite?");
                        confirm.initOwner(owner);
                        Optional<ButtonType> result = confirm.showAndWait();
                        if (result.isEmpty() || result.get() != ButtonType.OK) {
                            return null;
                        }
                    }

                    // Create project from template
                    ProjectManager.getInstance().createProject(projectDir, template);

                    return projectDir;
                } catch (Exception e) {
                    showError("Failed to create project: " + e.getMessage());
                    return null;
                }
            }
            return null;
        });
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setTitle("Error");
        alert.setHeaderText(null);
        alert.initOwner(getOwner());
        alert.showAndWait();
    }
}