package dev.nova.integration;

import dev.nova.api.Json;
import dev.nova.testkit.T;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipFile;
import static dev.nova.testkit.T.*;

public final class NovaCliTests {
    private record Result(int exit, String output) {}
    private static Path repository;
    private static Path work;
    private static Path mod;

    private static Result run(Path dir, String... args) throws IOException, InterruptedException {
        Path output = Files.createTempFile(work, "console-", ".txt");
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Dfile.encoding=UTF-8",
                "-Dnova.root=" + repository, "-cp", System.getProperty("java.class.path"), "dev.nova.devtools.NovaCli"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true)
                .redirectOutput(output.toFile()).start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IOException("CLI timed out: " + Arrays.toString(args));
        }
        return new Result(process.exitValue(), Files.readString(output, StandardCharsets.UTF_8));
    }

    private static String expect(Path dir, int exit, String text, String... args) throws Exception {
        Result result = run(dir, args);
        if (result.exit() != exit) throw new AssertionError("Expected exit " + exit + " from " +
                Arrays.toString(args) + ", got " + result.exit() + "\n" + result.output());
        contains(result.output(), text);
        return result.output();
    }

    public static void main(String[] args) throws Exception {
        repository = Path.of(args[0]);
        work = Files.createTempDirectory("nova-cli-test-");
        mod = work.resolve("ExampleMod");
        try {
            test("help, machine-readable reference and case-insensitive dispatch", () -> {
                expect(work, 0, "Usage: nova", "HELP");
                expect(work, 0, "--release", "help", "BuIlD");
                Result json = run(work, "help", "--json");
                eq(0, json.exit());
                Map<?, ?> docs = (Map<?, ?>) Json.parse(json.output());
                eq(19, ((List<?>) docs.get("commands")).size());
                expect(work, 0, "Minecraft target: 1.20.1", "VERSION");
            });
            test("invalid commands, options, duplicate flags and missing arguments", () -> {
                expect(work, 1, "Unknown command", "imaginary");
                expect(work, 1, "Unknown option", "build", "--unknown");
                expect(work, 1, "Duplicate option", "build", "--clean", "--clean");
                expect(work, 1, "requires DIR", "runClient", "--root");
                expect(work, 1, "project name is required", "create");
                expect(work, 1, "cannot be combined", "test", "--loader", ".");
                expect(work, 1, "requires DIR", "launch", "--root");
            });
            test("create generates both templates and refuses an existing destination", () -> {
                expect(work, 0, "Created", "create", "ExampleMod");
                expect(work, 1, "ExampleMod", "create", "ExampleMod");
                expect(work, 1, "Unknown template", "create", "OtherMod", "--template", "imaginary");
                expect(work, 0, "Created", "create", "GemMod", "--template", "content");
                yes(Files.isRegularFile(mod.resolve("README.md")), "missing README");
                expect(work.resolve("GemMod"), 0, "BUILD OK", "build");
                expect(mod, 0, "Project: examplemod 1.0.0", "version");
            });
            test("doctor and validation check the generated project and dependency graph", () -> {
                expect(mod, 0, "OK: load order: examplemod@1.0.0", "validate");
                expect(mod, 0, "Build system:", "doctor");
                expect(work, 1, "not a Nova project", "validate");
                Path consumer = repository.resolve("examples/advanced-example");
                expect(consumer, 1, "RES003", "validate");
                expect(consumer, 0, "core_lib@1.2.0 -> advanced_example@1.0.0", "validate",
                        "--mod", repository.resolve("examples/08-dependencies/core-lib").toString());
                expect(work, 1, "unknown field", "validate",
                        repository.resolve("examples/metadata-fixtures/unknown-field").toString());
            });
            test("build archives the source and strips stale classes on repeat", () -> {
                expect(mod, 0, "Artifact:", "build", "--verbose");
                Path output = mod.resolve("build/nova");
                Path archive = output.resolve("artifacts/examplemod-1.0.0-source.zip");
                byte[] first = Files.readAllBytes(archive);
                try (ZipFile zip = new ZipFile(archive.toFile())) {
                    yes(zip.getEntry("nova.mod.json") != null, "manifest absent");
                    yes(zip.getEntry("src/main.nova") != null, "source absent");
                    yes(zip.stream().noneMatch(entry -> entry.getName().endsWith(".class")), "compiled class in source archive");
                }
                Path stale = Files.writeString(output.resolve("classes/old.class"), "stale");
                expect(mod, 0, "Artifact:", "build");
                yes(Files.notExists(stale), "stale class survived");
                yes(Arrays.equals(first, Files.readAllBytes(archive)), "source build is not reproducible");
                expect(mod, 0, "candidate-source.zip", "build", "--clean", "--release");
            });
            test("test reports fixtures, compile failures and bootstrap teardown", () -> {
                expect(mod, 0, "2 passed, 0 failed, 1 skipped", "test");
                Path fixture = Files.createDirectories(mod.resolve("tests")).resolve("syntax.nova");
                Files.writeString(fixture, Files.readString(mod.resolve("src/main.nova")));
                expect(mod, 0, "3 passed, 0 failed, 0 skipped", "test");
                Files.writeString(fixture, "invalid");
                expect(mod, 1, "1 failed", "test");
                Files.delete(fixture);
                Path source = mod.resolve("src/main.nova");
                String original = Files.readString(source);
                Files.writeString(source, "invalid");
                try { expect(mod, 1, "BUILD FAILED", "build"); }
                finally { Files.writeString(source, original); }
            });
            test("fetch verifies source pins, supports offline cache and rejects unsafe archives", () -> {
                Path zip = work.resolve("GemMod/build/nova/artifacts/gemmod-1.0.0-source.zip");
                var sha = java.security.MessageDigest.getInstance("SHA-256");
                String hash = HexFormat.of().formatHex(sha.digest(Files.readAllBytes(zip)));
                expect(mod, 1, "SHA-256 mismatch", "fetch", zip.toString(), "--sha256", "0".repeat(64));
                expect(mod, 0, "Verified gemmod", "fetch", zip.toString(), "--sha256", hash);
                expect(mod, 0, "from cache", "fetch", "missing.zip", "--offline", "--sha256", hash);
                expect(mod, 1, "Offline cache miss", "fetch", "https://example.invalid/x", "--offline", "--sha256", "0".repeat(64));
                Path invalid = work.resolve("invalid.zip");
                try (var stream = new java.util.zip.ZipOutputStream(Files.newOutputStream(invalid))) {
                    stream.putNextEntry(new java.util.zip.ZipEntry("../escape"));
                    stream.write(42);
                }
                String badPin = HexFormat.of().formatHex(sha.digest(Files.readAllBytes(invalid)));
                expect(mod, 1, "Unsupported dependency", "fetch", invalid.toString(), "--sha256", badPin);
                yes(Files.notExists(mod.resolve(".nova/dependencies/escape")), "archive escaped");
            });
            test("clean limits removal to owned output", () -> {
                Path external = Files.writeString(mod.resolve("build/leave.txt"), "keep");
                expect(mod, 0, "Removed generated output", "clean");
                expect(mod, 0, "Removed generated output", "clean");
                yes(Files.isRegularFile(external), "unrelated build file removed");
                yes(Files.isRegularFile(mod.resolve("src/main.nova")), "source removed");
                yes(Files.notExists(mod.resolve("build/nova/classes")), "classes survived clean");
                expect(work, 0, "Created", "create", "LinkedMod");
                Path linked = work.resolve("LinkedMod");
                try { Files.createSymbolicLink(linked.resolve("build"), mod.resolve("build")); }
                catch (UnsupportedOperationException | FileSystemException e) {
                    if (!System.getProperty("os.name").startsWith("Windows")) throw e;
                    System.out.println("        (linked build assertion skipped: Windows symlink creation unavailable)");
                    return;
                }
                expect(linked, 1, "Linked project path", "clean");
                yes(Files.isRegularFile(external), "linked build target was modified");
            });
            test("install and runClient exercise the offline launcher with a local fixture", () -> {
                Path cache = work.resolve("Minecraft Cache");
                expect(mod, 8, "not found", "install", "--offline", "--root", cache.toString());
                Path version = Files.createDirectories(cache.resolve("versions/1.20.1"));
                String metadata = Files.readString(repository.resolve("nova-launcher/src/test/resources/version-fixture.json"));
                metadata = metadata.replaceAll("(?s)\"libraries\": \\[.*\\]\\s*\\}\\s*$", "\"libraries\": [] }");
                Files.writeString(version.resolve("1.20.1.json"), metadata);
                Files.createFile(version.resolve("1.20.1.jar"));
                expect(mod, 0, "install complete", "install", "--offline", "--root", cache.toString());
                expect(mod, 0, "DRY RUN", "runClient", "--offline", "--root", cache.toString(), "--dry-run");
                expect(mod, 1, "must be positive", "runClient", "--max-seconds", "0");
            });
            test("runServer and update report unsupported functionality", () -> {
                expect(mod, 4, "Dedicated server support is unavailable", "RUNSERVER");
                expect(mod, 4, "No trusted automatic updater", "update");
            });
        } finally {
            try (var files = Files.walk(work)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
        System.exit(T.summary("official-cli"));
    }
}
