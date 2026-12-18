package dev.nova.devtools;

import dev.nova.api.ProgramHost;
import dev.nova.compiler.Ast;
import dev.nova.compiler.NovaCompiler;
import dev.nova.runtime.ModLoader;
import dev.nova.runtime.PrecompiledModModule;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class ProjectBuild {
    private static final List<String> GENERATED = List.of("generated", "classes", "artifacts");
    private ProjectBuild() {}

    static boolean source(Project project, NovaCompiler.Result result) {
        System.out.print(result.renderDiagnostics());
        if (!result.ok()) return false;
        Ast.ModDecl mod = result.program().decls().stream().filter(Ast.ModDecl.class::isInstance)
                .map(Ast.ModDecl.class::cast).findFirst().orElseThrow();
        if (mod.id.equals(project.manifest().id())) return true;
        System.err.println("[NOVA] Source mod ID " + mod.id + " differs from manifest ID " + project.manifest().id());
        return false;
    }

    static Path output(Project project) throws IOException {
        Path output = project.dir().resolve("build/nova");
        if (project.mainFile().startsWith(output)) throw new IOException("Move main source out of reserved build/nova.");
        checkedPath(project.dir(), output);
        return output;
    }

    /** Refuse linked components, including directory junctions that change the real path. */
    static void checkedPath(Path root, Path target) throws IOException {
        if (!target.startsWith(root)) throw new IOException("Path is outside the project: " + target);
        Path path = root;
        for (Path part : root.relativize(target)) {
            path = path.resolve(part);
            if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)
                    && (Files.isSymbolicLink(path) || !path.toRealPath().equals(path)))
                throw new IOException("Linked project path is unsupported: " + path);
        }
    }

    static List<Path> packageFiles(Project project) throws IOException {
        Set<Path> files = new TreeSet<>(List.of(project.dir().resolve("nova.mod.json"), project.mainFile()));
        for (String name : List.of("README.md", "LICENSE")) {
            Path file = project.dir().resolve(name);
            checkedPath(project.dir(), file);
            if (Files.isRegularFile(file)) files.add(file);
        }
        for (String directory : List.of("assets", "data", "resources", "tests")) {
            Path folder = project.dir().resolve(directory);
            checkedPath(project.dir(), folder);
            if (Files.notExists(folder)) continue;
            if (!Files.isDirectory(folder)) throw new IOException("Expected a directory: " + folder);
            for (Path file : safeTree(folder)) {
                if (Files.isRegularFile(file) && (!directory.equals("tests") || file.toString().endsWith(".nova"))) files.add(file);
            }
        }
        return List.copyOf(files);
    }

    private interface OutputAction { void run(Path output) throws IOException; }

    private static void locked(Project project, OutputAction action) throws IOException {
        Path output = output(project);
        Files.createDirectories(output);
        Path lock = output.getParent().resolve(".nova.lock");
        checkedPath(project.dir(), lock);
        try (var channel = FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
             var acquired = channel.tryLock()) {
            if (acquired == null) throw new IOException("Another Nova process is writing " + output);
            action.run(output(project));
        } catch (OverlappingFileLockException e) {
            throw new IOException("Another Nova operation is writing " + output, e);
        }
    }

    private static List<Path> safeTree(Path root) throws IOException {
        List<Path> paths = new ArrayList<>();
        if (Files.notExists(root, LinkOption.NOFOLLOW_LINKS)) return paths;
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            private FileVisitResult add(Path path) throws IOException {
                if (Files.isSymbolicLink(path) || !path.toRealPath().equals(path))
                    throw new IOException("Linked path is unsupported: " + path);
                paths.add(path);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                return add(dir);
            }
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                return add(file);
            }
        });
        return paths;
    }

    static void deleteTree(Path root) throws IOException {
        List<Path> paths = safeTree(root);
        for (int i = paths.size() - 1; i >= 0; i--) Files.delete(paths.get(i));
    }

    static void clean(Project project) throws IOException {
        if (Files.notExists(output(project))) {
            System.out.println("[NOVA] No generated output.");
            return;
        }
        locked(project, output -> {
            for (String name : GENERATED) safeTree(output.resolve(name));
            for (String name : GENERATED) deleteTree(output.resolve(name));
            System.out.println("[NOVA] Removed generated output under " + output);
        });
    }

    static boolean compile(Project project, boolean clean) throws IOException {
        if (clean) clean(project);
        String adapterJar = NovaUtils.findNovaAdapterJar();
        if (adapterJar != null) System.setProperty("nova.adapter.jar", adapterJar);
        NovaCompiler.Result result = NovaCompiler.compile(project.mainFile().toString(), Files.readString(project.mainFile()));
        if (!source(project, result)) {
            System.out.println("BUILD FAILED");
            return false;
        }
        locked(project, output -> {
            Path stage = Files.createTempDirectory(output, ".nova-work-");
            try {
                Path generated = Files.createDirectories(stage.resolve("generated"));
                String name = result.generated().className();
                Files.writeString(generated.resolve(name.substring(name.lastIndexOf('.') + 1) + ".java"),
                        result.generated().source());
                Path classes = Files.createDirectories(stage.resolve("classes"));
                for (var entry : result.classes().entrySet()) {
                    Path file = classes.resolve(entry.getKey().replace('.', '/') + ".class");
                    Files.createDirectories(file.getParent());
                    Files.write(file, entry.getValue());
                }
                publishCompile(stage, output);
            } finally {
                deleteTree(stage);
            }
        });
        System.out.println("BUILD OK: " + result.classes().size() + " class(es) -> " + output(project));
        return true;
    }

    private static void publishCompile(Path stage, Path output) throws IOException {
        List<String> names = List.of("generated", "classes");
        for (String name : names) safeTree(output.resolve(name));
        Path backup = Files.createTempDirectory(output, ".nova-backup-");
        List<String> previous = new ArrayList<>();
        List<String> installed = new ArrayList<>();
        boolean keepBackup = false;
        try {
            for (String name : names) {
                Path target = output.resolve(name);
                if (Files.exists(target)) {
                    Files.move(target, backup.resolve(name));
                    previous.add(name);
                }
            }
            for (String name : names) {
                Files.move(stage.resolve(name), output.resolve(name));
                installed.add(name);
            }
        } catch (IOException failure) {
            for (String name : installed) {
                try { deleteTree(output.resolve(name)); }
                catch (IOException recovery) { failure.addSuppressed(recovery); keepBackup = true; }
            }
            for (String name : previous) {
                try { Files.move(backup.resolve(name), output.resolve(name)); }
                catch (IOException recovery) { failure.addSuppressed(recovery); keepBackup = true; }
            }
            throw failure;
        } finally {
            if (!keepBackup) deleteTree(backup);
            else System.err.println("[NOVA] Prior output retained at " + backup);
        }
    }

    static void archive(Project project, boolean release) throws IOException {
        List<Path> files = packageFiles(project);
        locked(project, output -> {
            Path artifacts = output.resolve("artifacts");
            checkedPath(project.dir(), artifacts);
            Files.createDirectories(artifacts);
            String name = project.manifest().id() + "-" + project.manifest().version()
                    + (release ? "-candidate-source.zip" : "-source.zip");
            Path archive = artifacts.resolve(name);
            checkedPath(project.dir(), archive);
            Path temporary = Files.createTempFile(artifacts, "nova-", ".zip");
            try {
                try (var zip = new ZipOutputStream(Files.newOutputStream(temporary))) {
                    for (Path file : files) {
                        checkedPath(project.dir(), file);
                        ZipEntry entry = new ZipEntry(project.dir().relativize(file).toString().replace('\\', '/'));
                        entry.setTimeLocal(LocalDateTime.of(2000, 1, 1, 0, 0));
                        zip.putNextEntry(entry);
                        Files.copy(file, zip);
                        zip.closeEntry();
                    }
                }
                Files.move(temporary, archive, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
            System.out.println("[NOVA] Artifact: " + archive);
        });
    }

    static int test(List<Project> projects) throws IOException {
        int failed = 0, passed = 0, skipped = 0;
        for (Project project : projects) {
            if (compile(project, false)) passed++; else failed++;
            Path tests = project.dir().resolve("tests");
            var sources = packageFiles(project).stream().filter(file -> file.startsWith(tests)).toList();
            if (sources.isEmpty()) {
                System.out.println("SKIP " + project.manifest().id() + " has no tests/*.nova compiler fixtures");
                skipped++;
            }
            for (Path fixture : sources) {
                if (NovaCli.check(fixture) == 0) passed++; else failed++;
            }
        }
        if (failed == 0) {
            if (smoke(projects)) passed++; else failed++;
        } else {
            System.out.println("SKIP Loader smoke test requires successful compilation");
            skipped++;
        }
        System.out.printf("[NOVA] Tests: %d passed, %d failed, %d skipped%n", passed, failed, skipped);
        return failed == 0 ? 0 : 1;
    }

    static boolean smoke(List<Project> projects) {
        ProgramHost host = new ProgramHost(System.out::println);
        ModLoader loader = new ModLoader(host, System.out::println);
        List<ModLoader.Candidate> candidates = projects.stream().map(project -> new ModLoader.Candidate(
                project.manifest(), project.dir(), PrecompiledModModule::new)).toList();
        boolean loaded;
        boolean stopped;
        try {
            var status = loader.loadAll(candidates);
            loaded = status.size() == projects.size() && status.stream().allMatch(s -> s.state() == ModLoader.State.LOADED);
        } finally {
            var status = loader.shutdown();
            stopped = status.stream().allMatch(s -> s.state() == ModLoader.State.UNLOADED) && host.programs().isEmpty();
        }
        System.out.println((loaded && stopped ? "PASS" : "FAIL") + " Loader initialization and teardown");
        return loaded && stopped;
    }
}
