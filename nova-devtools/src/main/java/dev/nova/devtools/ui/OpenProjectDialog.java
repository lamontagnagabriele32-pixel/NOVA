package dev.nova.devtools.ui;

import dev.nova.devtools.project.ProjectManager;
import dev.nova.devtools.project.ProjectManager.RecentProject;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Dialog for opening an existing project.
 */
public class OpenProjectDialog extends Dialog<Path> {

    public OpenProjectDialog(Window owner) {
        setTitle("Open Project");
        setHeaderText("Select a NOVA mod project to open");
        initOwner(owner);

        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        getDialogPane().setMinWidth(500);

        VBox content = new VBox(15);
        content.setPadding(new Insets(20));
        content.setAlignment(Pos.TOP_LEFT);

        Label instructionLabel = new Label("Select a project directory containing a 'nova.mod.json' manifest file:");
        instructionLabel.setWrapText(true);

        HBox pathBox = new HBox(10);
        TextField pathField = new TextField();
        pathField.setPromptText("Enter or browse for project directory...");
        pathField.setPrefWidth(350);
        HBox.setHgrow(pathField, Priority.ALWAYS);

        Button browseBtn = new Button("Browse...");
        browseBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Open Nova Project");
            chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Nova Project Manifest", "nova.mod.json")
            );
            chooser.setInitialDirectory(new java.io.File(System.getProperty("user.home")));
            java.io.File file = chooser.showOpenDialog(owner);
            if (file != null) {
                pathField.setText(file.getParentFile().getAbsolutePath());
            }
        });

        pathBox.getChildren().addAll(pathField, browseBtn);

        // Recent projects section
        Label recentLabel = new Label("Recent Projects:");
        recentLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");

        ListView<RecentProject> recentList = new ListView<>();
        recentList.setPrefHeight(150);
        recentList.setPlaceholder(new Label("No recent projects"));
        recentList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(RecentProject item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.displayName() + " — " + item.path());
                }
            }
        });

        // Load recent projects from ProjectManager
        ProjectManager pm = ProjectManager.getInstance();
        recentList.getItems().addAll(pm.getRecentProjects());

        recentList.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                RecentProject selected = recentList.getSelectionModel().getSelectedItem();
                if (selected != null) {
                    pathField.setText(selected.path().toString());
                }
            }
        });

        Button openRecentBtn = new Button("Open Selected");
        openRecentBtn.setOnAction(e -> {
            RecentProject selected = recentList.getSelectionModel().getSelectedItem();
            if (selected != null) {
                pathField.setText(selected.path().toString());
            }
        });

        VBox recentBox = new VBox(5, recentLabel, recentList, openRecentBtn);

        content.getChildren().addAll(instructionLabel, pathBox, new Separator(), recentBox);

        getDialogPane().setContent(content);

        setResultConverter(btn -> {
            if (btn == ButtonType.OK) {
                String path = pathField.getText().trim();
                if (path.isEmpty()) {
                    showError("Please select a project directory");
                    return null;
                }

                Path projectDir = Path.of(path);

                // Verify it's a valid NOVA project
                Path manifestFile = projectDir.resolve("nova.mod.json");
                if (!java.nio.file.Files.exists(manifestFile)) {
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                    confirm.setTitle("Not a NOVA Project");
                    confirm.setHeaderText("No nova.mod.json found");
                    confirm.setContentText("The selected directory doesn't appear to be a NOVA project. Open anyway?");
                    confirm.initOwner(owner);
                    Optional<ButtonType> result = confirm.showAndWait();
                    if (result.isEmpty() || result.get() != ButtonType.OK) {
                        return null;
                    }
                }

                return projectDir;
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