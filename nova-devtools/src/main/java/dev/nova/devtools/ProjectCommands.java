package dev.nova.devtools;

import dev.nova.api.ModManifest;
import dev.nova.compiler.NovaCompiler;
import dev.nova.runtime.DependencyResolver;
import dev.nova.runtime.ModLoader;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

final class ProjectCommands {
    private ProjectCommands() {}

    static Path projectPath(CliCommands.Arguments args) {
        return Paths.get(args.positions().isEmpty() ? "." : args.positions().get(0));
    }

    static List<Project> graph(CliCommands.Arguments args, boolean checkSource) throws IOException {
        List<String> directories = new ArrayList<>(args.positions().isEmpty() ? List.of(".") : args.positions());
        directories.addAll(args.values("--mod"));
        Map<Path, Project> projects = new LinkedHashMap<>();
        int failures = 0;
        for (String directory : directories) {
            try {
                Project project = Project.open(Paths.get(directory));
                if (projects.putIfAbsent(project.dir(), project) != null) continue;
                ProjectBuild.output(project);
                ProjectBuild.packageFiles(project);
                if (checkSource && !ProjectBuild.source(project, NovaCompiler.check(
                        project.mainFile().toString(), Files.readString(project.mainFile())))) failures++;
            } catch (Project.ProjectException | IOException e) {
                System.out.println("INVALID: " + e.getMessage());
                failures++;
            }
        }
        DependencyResolver.Resolution result = DependencyResolver.resolve(
                projects.values().stream().map(Project::manifest).toList(), ModLoader.NOVA_VERSION);
        for (var problem : result.problems()) System.out.println(problem.code() + ": " + problem.message());
        StringJoiner order = new StringJoiner(" -> ");
        for (ModManifest manifest : result.order()) order.add(manifest.id() + "@" + manifest.version());
        failures += result.problems().size();
        if (failures != 0) {
            System.out.println("FAILED (" + failures + " problem(s)); loadable order: " + order);
            return List.of();
        }
        System.out.println("OK: load order: " + order);
        return List.copyOf(projects.values());
    }

    static int build(CliCommands.Arguments args) throws IOException {
        System.out.println("[NOVA] Validating project and resolving dependencies...");
        List<Project> projects = graph(args, false);
        if (projects.isEmpty()) return 1;
        Project primary = projects.get(0);
        System.out.println("[NOVA] Compiling " + projects.size() + " project(s)...");
        for (Project project : projects) {
            if (args.has("--verbose")) System.out.println("[NOVA] Project: " + project.dir() + ", entry: " + project.mainFile());
            if (!ProjectBuild.compile(project, project == primary && args.has("--clean"))) return 1;
        }
        if (args.has("--release") && !ProjectBuild.smoke(projects)) return 1;
        ProjectBuild.archive(primary, args.has("--release"));
        return 0;
    }

    static int test(CliCommands.Arguments args) throws Exception {
        if (args.has("--loader")) {
            if (!args.positions().isEmpty() || args.has("--mod"))
                throw new IllegalArgumentException("--loader cannot be combined with project arguments.");
            Path root = NovaUtils.novaRoot();
            if (!Files.isRegularFile(root.resolve("settings.gradle.kts")) || !Files.isRegularFile(root.resolve("gradlew")))
                throw new IOException("Repository tests require a Nova source checkout. Set NOVA_HOME to that checkout.");
            List<String> command = new ArrayList<>(System.getProperty("os.name").startsWith("Windows")
                    ? List.of("cmd.exe", "/d", "/c", "gradlew.bat") : List.of("bash", "gradlew"));
            command.addAll(List.of("-PwithDevTools", "check", ":nova-runtime:runDevToolsTests", "--console=plain"));
            return new ProcessBuilder(command).directory(root.toFile()).inheritIO().start().waitFor();
        }
        List<Project> projects = graph(args, false);
        if (projects.isEmpty()) {
            System.out.println("[NOVA] Tests: 0 passed, 1 failed, 1 skipped (validation failed; loader smoke skipped)");
            return 1;
        }
        return ProjectBuild.test(projects);
    }

    static int create(CliCommands.Arguments args) throws IOException {
        String name = args.positions().get(0);
        if (!name.matches("[A-Za-z][A-Za-z0-9_-]{1,63}")
                || name.matches("(?i:con|prn|aux|nul|com[1-9]|lpt[1-9])"))
            throw new IllegalArgumentException("Use a name with 2–64 letters, digits, hyphens or underscores, starting with a letter.");
        String id = name.toLowerCase(Locale.ROOT).replace('-', '_');
        String template = args.value("--template", "hello-world");
        String coreId = "core_" + id.substring(0, Math.min(58, id.length()));
        if (coreId.equals(id)) coreId = "lib_" + id.substring(0, Math.min(58, id.length()));
        String body = switch (template) {
            case "hello-world", "resources", "dependency" -> """
                    on game_start() {
                        log("Hello from %s!")
                    }
                    """.formatted(name);
            case "content" -> """
                    item sample_gem {
                        name = "Sample Gem"
                        texture = "minecraft:item/diamond"
                        stack_size = 16
                        rarity = rare
                    }
                    """;
            default -> throw new IllegalArgumentException("Unknown template " + template + ". Choose hello-world, content, resources or dependency.");
        };
        Path target = Paths.get(name).toAbsolutePath();
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) throw new FileAlreadyExistsException(target.toString());
        Path stage = Files.createTempDirectory(target.getParent().toRealPath(), ".nova-new-");
        try {
            Files.createDirectory(stage.resolve("src"));
            String dependencies = template.equals("dependency")
                    ? ",\n  \"dependencies\": [{\"id\": \"" + coreId + "\", \"version\": \"1.0.0\"}]" : "";
            Files.writeString(stage.resolve("nova.mod.json"), """
                    {
                      "id": "%s",
                      "version": "1.0.0",
                      "novaVersion": "%s",
                      "main": "src/main.nova"%s
                    }
                    """.formatted(id, ModLoader.NOVA_VERSION, dependencies));
            Files.writeString(stage.resolve("src/main.nova"), """
                    mod "%s" {
                        name = "%s"
                        version = "1.0.0"
                    }

                    """.formatted(id, name) + body);
            if (template.equals("resources")) {
                Path lang = Files.createDirectories(stage.resolve("resources/assets").resolve(id).resolve("lang"));
                Files.writeString(lang.resolve("en_us.json"), "{\"nova.example.title\": \"" + name + "\"}\n");
            }
            if (template.equals("dependency")) {
                Path core = stage.resolve("deps/core");
                Files.createDirectories(core.resolve("src"));
                Files.writeString(core.resolve("nova.mod.json"), """
                        {"id":"%s","version":"1.0.0","novaVersion":"%s","main":"src/main.nova"}
                        """.formatted(coreId, ModLoader.NOVA_VERSION));
                Files.writeString(core.resolve("src/main.nova"), """
                        mod "%s" {
                            name = "Example core"
                            version = "1.0.0"
                        }
                        """.formatted(coreId));
            }
            String local = template.equals("dependency") ? " --mod deps/core" : "";
            Files.writeString(stage.resolve(".gitignore"), "/build/\n/.nova/\n");
            Files.writeString(stage.resolve("README.md"), """
                    # %s

                    Use JDK 17 and an installed Nova CLI. In this directory, run:

                    ~~~text
                    nova validate%s
                    nova build%s
                    nova test%s
                    nova runClient%s
                    ~~~

                    The source archive is in build/nova/artifacts. The Minecraft target is the offline
                    development client. A license for Minecraft: Java Edition is required to run it.
                    """.formatted(name, local, local, local, local));
            Files.move(stage, target);
        } finally {
            ProjectBuild.deleteTree(stage);
        }
        System.out.println("[NOVA] Created " + target);
        return 0;
    }
}
