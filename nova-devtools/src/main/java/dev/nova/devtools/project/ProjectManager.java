package dev.nova.devtools.project;

import dev.nova.devtools.Project;
import dev.nova.devtools.config.Settings;
import dev.nova.devtools.ui.NewProjectDialog;
import dev.nova.devtools.util.ThemeManager;
import javafx.application.Platform;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.stage.Stage;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Manages project operations: open, close, create, build, run.
 * Handles project state persistence and recent projects list.
 */
public final class ProjectManager {

    private static final ProjectManager INSTANCE = new ProjectManager();
    private final Settings settings = Settings.getInstance();

    private final ObjectProperty<Project> currentProject = new SimpleObjectProperty<>();
    private final ObservableList<RecentProject> recentProjects = FXCollections.observableArrayList();
    private final ObservableList<ProjectTemplate> templates = FXCollections.observableArrayList();

    private Consumer<Project> projectChangeListener;

    private ProjectManager() {
        loadRecentProjects();
        initializeTemplates();
    }

    public static ProjectManager getInstance() {
        return INSTANCE;
    }

    public ObjectProperty<Project> currentProjectProperty() {
        return currentProject;
    }

    public Project getCurrentProject() {
        return currentProject.get();
    }

    public ObservableList<RecentProject> getRecentProjects() {
        return recentProjects;
    }

    public ObservableList<ProjectTemplate> getTemplates() {
        return templates;
    }

    public void setProjectChangeListener(Consumer<Project> listener) {
        this.projectChangeListener = listener;
    }

    /**
     * Opens a project from the given directory.
     */
    public CompletableFuture<ProjectResult> openProject(Path dir) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Project project = Project.open(dir);
                addToRecentProjects(dir);
                Platform.runLater(() -> {
                    currentProject.set(project);
                    if (projectChangeListener != null) {
                        projectChangeListener.accept(project);
                    }
                });
                return ProjectResult.success(project);
            } catch (Project.ProjectException e) {
                return ProjectResult.failure(e.getMessage());
            }
        });
    }

    /**
     * Closes the current project.
     */
    public void closeProject() {
        currentProject.set(null);
        if (projectChangeListener != null) {
            projectChangeListener.accept(null);
        }
    }

    /**
     * Creates a new project from a template.
     */
    public CompletableFuture<ProjectResult> createProject(Path dir, ProjectTemplate template) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Files.createDirectories(dir);

                // Generate project files from template
                template.generate(dir);

                // Open the created project
                Project project = Project.open(dir);
                addToRecentProjects(dir);

                Platform.runLater(() -> {
                    currentProject.set(project);
                    if (projectChangeListener != null) {
                        projectChangeListener.accept(project);
                    }
                });

                return ProjectResult.success(project);
            } catch (IOException | Project.ProjectException e) {
                return ProjectResult.failure("Failed to create project: " + e.getMessage());
            }
        });
    }

    /**
     * Shows a dialog to create a new project and returns the result.
     * Must be called on JavaFX Application Thread.
     */
    public CompletableFuture<ProjectResult> createProjectDialog(Stage owner) {
        CompletableFuture<ProjectResult> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            NewProjectDialog dialog = new NewProjectDialog(owner);
            dialog.showAndWait().ifPresent(projectDir -> {
                if (projectDir != null) {
                    // Get the selected template from dialog
                    // For now, use the first template (basic)
                    createProject(projectDir, getTemplates().get(0)).thenAccept(future::complete);
                } else {
                    future.complete(ProjectResult.failure("Cancelled"));
                }
            });
        });
        return future;
    }

    /**
     * Builds the current project.
     */
    public CompletableFuture<BuildResult> buildProject() {
        Project project = currentProject.get();
        if (project == null) {
            return CompletableFuture.completedFuture(BuildResult.failure("No project open"));
        }

        return CompletableFuture.supplyAsync(() -> {
            // Use NovaCli to build
            try {
                ProcessBuilder pb = new ProcessBuilder(
                    "java", "-Dnova.root=" + System.getProperty("user.dir"), "-cp", buildClasspath(),
                    "dev.nova.devtools.NovaCli", "build", project.dir().toString()
                );
                pb.directory(project.dir().toFile());
                pb.redirectErrorStream(true);

                Process process = pb.start();
                String output = new String(process.getInputStream().readAllBytes());
                int exitCode = process.waitFor();

                if (exitCode == 0) {
                    return BuildResult.success(output);
                } else {
                    return BuildResult.failure(output);
                }
            } catch (Exception e) {
                return BuildResult.failure("Build failed: " + e.getMessage());
            }
        });
    }

    /**
     * Runs the current project.
     */
    public CompletableFuture<RunResult> runProject() {
        Project project = currentProject.get();
        if (project == null) {
            return CompletableFuture.completedFuture(RunResult.failure("No project open"));
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                ProcessBuilder pb = new ProcessBuilder(
                    "java", "-Dnova.root=" + System.getProperty("user.dir"), "-cp", buildClasspath(),
                    "dev.nova.devtools.NovaCli", "runClient", project.dir().toString()
                );
                pb.directory(project.dir().toFile());
                pb.redirectErrorStream(true);

                Process process = pb.start();
                // Don't wait - the process runs the game
                return RunResult.success(process);
            } catch (Exception e) {
                return RunResult.failure("Run failed: " + e.getMessage());
            }
        });
    }

    private String buildClasspath() {
        String root = System.getProperty("user.dir");
        return String.join(File.pathSeparator,
            root + "/build/classes/nova-devtools",
            root + "/build/classes/nova-compiler",
            root + "/build/classes/nova-api",
            root + "/build/classes/testkit",
            root + "/build/classes/nova-runtime",
            root + "/build/classes/nova-protocol",
            root + "/build/classes/nova-launcher",
            root + "/build/classes/nova-adapter",
            root + "/build/libs/asm-9.7.jar",
            root + "/build/libs/asm-commons-9.7.jar",
            root + "/build/libs/asm-analysis-9.7.jar",
            root + "/build/libs/asm-tree-9.7.jar",
            root + "/build/libs/asm-util-9.7.jar",
            root + "/build/libs/gson-2.10.1.jar",
            root + "/build/libs/javafx.base.jar",
            root + "/build/libs/javafx.controls.jar",
            root + "/build/libs/javafx.fxml.jar",
            root + "/build/libs/javafx.graphics.jar",
            root + "/build/libs/javafx.media.jar",
            root + "/build/libs/javafx.web.jar"
        );
    }

    private void addToRecentProjects(Path dir) {
        Platform.runLater(() -> {
            // Remove if already exists
            recentProjects.removeIf(p -> p.path().equals(dir));

            // Add to front
            recentProjects.add(0, new RecentProject(dir, System.currentTimeMillis()));

            // Keep only last 10
            while (recentProjects.size() > 10) {
                recentProjects.remove(recentProjects.size() - 1);
            }

            saveRecentProjects();
        });
    }

    private void loadRecentProjects() {
        String json = settings.getRawPreference("recentProjects", "[]");
        try {
            // Simple JSON parsing for recent projects
            // In a real implementation, use a proper JSON library
            parseRecentProjectsJson(json);
        } catch (Exception e) {
            // Ignore parsing errors
        }
    }

    private void saveRecentProjects() {
        // In a real implementation, serialize to JSON
        // For now, just store as simple string
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < recentProjects.size(); i++) {
            if (i > 0) sb.append(",");
            RecentProject rp = recentProjects.get(i);
            sb.append("{\"path\":\"").append(rp.path().toString().replace("\\", "\\\\"))
              .append("\",\"timestamp\":").append(rp.timestamp()).append("}");
        }
        sb.append("]");
        settings.setRawPreference("recentProjects", sb.toString());
    }

    private void parseRecentProjectsJson(String json) {
        // Simple parsing - in real implementation use Gson or Jackson
        // For now, just clear
        recentProjects.clear();
    }

    private void initializeTemplates() {
        templates.addAll(
            new ProjectTemplate("basic", "Basic Mod", "Simple mod with an item and block", this::generateBasicTemplate),
            new ProjectTemplate("advanced", "Advanced Mod", "Mod with multiple content types", this::generateAdvancedTemplate),
            new ProjectTemplate("empty", "Empty Mod", "Minimal mod structure", this::generateEmptyTemplate),
            new ProjectTemplate("library", "Library Mod", "For creating dependencies/shared code", this::generateLibraryTemplate)
        );
    }

    private void generateBasicTemplate(Path dir) throws IOException {
        Path srcDir = dir.resolve("src");
        Files.createDirectories(srcDir);

        // nova.mod.json
        String manifest = """
            {
              "id": "mymod",
              "version": "1.0.0",
              "novaVersion": "^1.0.0",
              "main": "main.nova",
              "entrypoint": "dev.nova.runtime.NovaModule"
            }
            """;
        Files.writeString(dir.resolve("nova.mod.json"), manifest);

        // main.nova
        String mainNova = """
            mod "mymod" {
                name = "My Mod"
                version = "1.0.0"
            }

            creative_tab my_tab {
                name = "my_tab"
                title = "My Mod"
                icon = "my_item"
            }

            item my_item {
                name = "My Item"
                texture = "mymod:item/my_item"
                stack_size = 64
                creative_tab = "my_tab"
            }

            block my_block {
                name = "My Block"
                texture = "mymod:block/my_block"
                hardness = 2.0
                resistance = 3.0
                creative_tab = "my_tab"
            }

            on game_start() {
                log("My Mod loaded!")
            }
            """;
        Files.writeString(srcDir.resolve("main.nova"), mainNova);
    }

    private void generateAdvancedTemplate(Path dir) throws IOException {
        Path srcDir = dir.resolve("src");
        Files.createDirectories(srcDir);

        String manifest = """
            {
              "id": "advancedmod",
              "version": "1.0.0",
              "novaVersion": "^1.0.0",
              "main": "main.nova",
              "entrypoint": "dev.nova.runtime.NovaModule"
            }
            """;
        Files.writeString(dir.resolve("nova.mod.json"), manifest);

        String mainNova = """
            mod "advancedmod" {
                name = "Advanced Mod"
                version = "1.0.0"
            }

            creative_tab adv_tab {
                name = "adv_tab"
                title = "Advanced Mod"
                icon = "ruby"
            }

            item ruby {
                name = "Ruby"
                texture = "advancedmod:item/ruby"
                stack_size = 64
                rarity = rare
                creative_tab = "adv_tab"
            }

            block ruby_block {
                name = "Block of Ruby"
                texture = "advancedmod:block/ruby_block"
                hardness = 5.0
                resistance = 6.0
                sound_type = "metal"
                creative_tab = "adv_tab"
            }

            recipe ruby_block_from_ingots {
                type = crafting_shaped
                pattern = "[\"###\", \"###\", \"###\"]"
                key = "{\\\"#\\\": \\\"ruby\\\"}"
                result = "ruby_block"
                count = 1
            }

            entity ruby_golem {
                name = "Ruby Golem"
                texture = "advancedmod:entity/ruby_golem"
                width = 1.4
                height = 2.7
                category = creature
            }

            on game_start() {
                log("Advanced Mod loaded!")
            }
            """;
        Files.writeString(srcDir.resolve("main.nova"), mainNova);
    }

    private void generateEmptyTemplate(Path dir) throws IOException {
        Path srcDir = dir.resolve("src");
        Files.createDirectories(srcDir);

        String manifest = """
            {
              "id": "emptymod",
              "version": "1.0.0",
              "novaVersion": "^1.0.0",
              "main": "main.nova",
              "entrypoint": "dev.nova.runtime.NovaModule"
            }
            """;
        Files.writeString(dir.resolve("nova.mod.json"), manifest);

        String mainNova = """
            mod "emptymod" {
                name = "Empty Mod"
                version = "1.0.0"
            }

            on game_start() {
                log("Empty Mod loaded!")
            }
            """;
        Files.writeString(srcDir.resolve("main.nova"), mainNova);
    }

    private void generateLibraryTemplate(Path dir) throws IOException {
        Path srcDir = dir.resolve("src");
        Files.createDirectories(srcDir);

        String manifest = """
            {
              "id": "mylibrary",
              "version": "1.0.0",
              "novaVersion": "^1.0.0",
              "main": "main.nova",
              "entrypoint": "dev.nova.runtime.NovaModule"
            }
            """;
        Files.writeString(dir.resolve("nova.mod.json"), manifest);

        String mainNova = """
            mod "mylibrary" {
                name = "My Library"
                version = "1.0.0"
            }

            // Library mods provide APIs for other mods
            // No game_start event needed for pure libraries

            // Example API class (would be in separate .java files)
            // public class MyLibraryAPI { ... }
            """;
        Files.writeString(srcDir.resolve("main.nova"), mainNova);
    }

    public static class ProjectResult {
        private final boolean success;
        private final Project project;
        private final String error;

        private ProjectResult(boolean success, Project project, String error) {
            this.success = success;
            this.project = project;
            this.error = error;
        }

        public static ProjectResult success(Project project) {
            return new ProjectResult(true, project, null);
        }

        public static ProjectResult failure(String error) {
            return new ProjectResult(false, null, error);
        }

        public boolean isSuccess() { return success; }
        public Project getProject() { return project; }
        public String getError() { return error; }
    }

    public static class BuildResult {
        private final boolean success;
        private final String output;
        private final String error;

        private BuildResult(boolean success, String output, String error) {
            this.success = success;
            this.output = output;
            this.error = error;
        }

        public static BuildResult success(String output) {
            return new BuildResult(true, output, null);
        }

        public static BuildResult failure(String error) {
            return new BuildResult(false, null, error);
        }

        public boolean isSuccess() { return success; }
        public String getOutput() { return output; }
        public String getError() { return error; }
    }

    public static class RunResult {
        private final boolean success;
        private final Process process;
        private final String error;

        private RunResult(boolean success, Process process, String error) {
            this.success = success;
            this.process = process;
            this.error = error;
        }

        public static RunResult success(Process process) {
            return new RunResult(true, process, null);
        }

        public static RunResult failure(String error) {
            return new RunResult(false, null, error);
        }

        public boolean isSuccess() { return success; }
        public Process getProcess() { return process; }
        public String getError() { return error; }
    }

    public static class RecentProject {
        private final Path path;
        private final long timestamp;

        public RecentProject(Path path, long timestamp) {
            this.path = path;
            this.timestamp = timestamp;
        }

        public Path path() { return path; }
        public long timestamp() { return timestamp; }
        public String displayName() { return path.getFileName().toString(); }
    }

    public static class ProjectTemplate {
        private final String id;
        private final String name;
        private final String description;
        private final TemplateGenerator generator;

        public ProjectTemplate(String id, String name, String description, TemplateGenerator generator) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.generator = generator;
        }

        public void generate(Path dir) throws IOException {
            generator.generate(dir);
        }

        public String id() { return id; }
        public String name() { return name; }
        public String description() { return description; }
    }

    @FunctionalInterface
    interface TemplateGenerator {
        void generate(Path dir) throws IOException;
    }
}
