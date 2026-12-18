package dev.nova.devtools;

import dev.nova.launcher.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * `nova launch`: locate Java -> compile mods -> resolve/install the game files -> build the command -> supervise the game JVM.
 * Exit codes: 0 ok (or stopped by --stop-on), 1 usage/compile, 7 wrong/no Java, 8 install/download failure, 124 time limit, else the game's exit code.
 */
public final class LaunchCommand {
    static final String TARGET = "1.20.1";
    static final String MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private static final Set<String> NOVA_MODULES = Set.of("nova-api", "nova-protocol", "nova-runtime", "nova-launcher", "nova-adapter", "nova-devtools", "nova-compiler", "testkit");
    private static final Set<String> TRANSITIVE_DEPS = Set.of("asm-", "asm-analysis-", "asm-commons-", "asm-tree-", "asm-util-", "gson-");
    private static final List<String> NOVA_MODULE_ORDER = List.of("nova-api", "nova-protocol", "nova-runtime", "nova-launcher", "nova-adapter", "nova-devtools", "nova-compiler", "testkit");

    public static int run(String[] a) throws Exception { return run(a, Downloader.official(), MANIFEST_URL); }

    /** The downloader and manifest URL are injectable so tests can simulate the network deterministically (never the real Mojang hosts). */
    public static int run(String[] a, Downloader injectedDownloader, String manifestUrl) throws Exception {
        Path root = Paths.get(System.getProperty("user.home"), ".nova", "minecraft");
        String mc = TARGET, javaPath = null, user = "NovaDev", stopOn = null;
        Path versionJson = null, gameDir = null, clientJar = null;
        List<Path> mods = new ArrayList<>(), novaCp = new ArrayList<>();
        List<String> jvm = new ArrayList<>(List.of("-Xmx2G"));
        boolean dry = false, offline = false, noAssets = false, anyJava = false, installOnly = false;
        int maxSeconds = 0, graceMs = 3000;
        for (int i = 1; i < a.length; i++) {
            switch (a[i]) {
                case "--root" -> root = Paths.get(a[++i]);
                case "--mc" -> mc = a[++i];
                case "--version-json" -> versionJson = Paths.get(a[++i]);
                case "--mod" -> mods.add(Paths.get(a[++i]).toAbsolutePath());
                case "--java" -> javaPath = a[++i];
                case "--user" -> user = a[++i];
                case "--game-dir" -> gameDir = Paths.get(a[++i]);
                case "--client-jar" -> clientJar = Paths.get(a[++i]);
                case "--nova-classpath" -> { for (String s : a[++i].split(java.io.File.pathSeparator)) novaCp.add(Paths.get(s)); }
                case "--jvm-arg" -> jvm.add(a[++i]);
                case "--stop-on" -> stopOn = a[++i];
                case "--grace-ms" -> graceMs = Integer.parseInt(a[++i]);
                case "--max-seconds" -> maxSeconds = Integer.parseInt(a[++i]);
                case "--dry-run" -> dry = true;
                case "--offline" -> offline = true;
                case "--no-assets" -> noAssets = true;
                case "--install-only" -> installOnly = true;
                case "--allow-any-java" -> anyJava = true;
                default -> { System.err.println("unknown option: " + a[i]); return 1; }
            }
        }
        requireVersionId(mc);
        root = root.toAbsolutePath();
        if (gameDir == null) gameDir = root.resolve("game");
        gameDir = gameDir.toAbsolutePath();

        System.out.println("[nova-launcher] NOTICE: Nova starts the client with an OFFLINE development user ('" + user + "', accessToken 0). There is NO Microsoft/Mojang authentication: online servers and Realms will not work. Minecraft Java Edition requires a purchased license and acceptance of the Minecraft EULA; Nova does not grant or check it.");
        // 1. Java
        Rules.Env env = Rules.Env.current();
        String verText = null;
        Optional<JavaLocator.Install> jv;
        String javaError = null;
        if (anyJava) {
            jv = JavaLocator.probe(javaPath != null ? Paths.get(javaPath) : Paths.get(System.getProperty("java.home"), "bin", "java"));
            if (jv.isEmpty()) javaError = "cannot run the Java executable (--allow-any-java)";
        } else {
            JavaLocator.Resolution r = JavaLocator.resolve(17, javaPath);
            jv = r.install(); javaError = r.error();
        }
        if (jv.isEmpty()) {
            System.err.println("ERROR: Java 17 is required by Minecraft 1.20.1: " + javaError);
            if (javaPath == null) for (JavaLocator.Install i : JavaLocator.findAll(null)) System.err.println("  found Java " + i.versionText() + " at " + i.java());
            System.err.println("  Install a JDK 17 and pass --java <path-to-java.exe>, or set NOVA_JAVA_HOME. (--allow-any-java is for plumbing tests only.)");
            return 7;
        }
        System.out.println("[nova-launcher] java: " + jv.get().versionText() + " at " + jv.get().java());

        // 2. compile mods
        for (Path m : mods) {
            int rc = NovaCli.build(m.toString());
            if (rc != 0) { System.err.println("ERROR: mod " + m + " failed to compile; the game was not started"); return 1; }
        }

        // 3. version JSON
        Path vj = versionJson != null ? versionJson : root.resolve("versions").resolve(mc).resolve(mc + ".json");
        Downloader dl = injectedDownloader;
        if (!Files.isRegularFile(vj)) {
            if (offline) { System.err.println("ERROR: " + vj + " not found and --offline was given"); return 8; }
            try {
                Path man = dl.fetch(manifestUrl, root.resolve("version_manifest_v2.json"), null, -1);
                final String want = mc;
                VersionCatalog.Entry e = VersionCatalog.find(Files.readString(man), mc).orElseThrow(() -> new IOException("version " + want + " not in the official manifest"));
                dl.fetch(e.url(), vj, e.sha1(), -1);
            } catch (IOException e) { System.err.println("ERROR: cannot obtain the version JSON: " + e.getMessage()); return 8; }
        }
        GameVersion v;
        try { v = GameVersion.parse(Files.readString(vj), env); } catch (GameVersion.VersionFormatException e) { System.err.println("ERROR: " + vj + ": " + e.getMessage()); return 8; }
        if (!v.id().equals(mc)) { System.err.println("ERROR: version JSON describes " + v.id() + ", expected " + mc); return 8; }
        if (!anyJava && jv.get().major() != v.javaMajor()) { System.err.println("ERROR: " + v.id() + " needs Java " + v.javaMajor() + " but " + jv.get().major() + " was selected"); return 7; }
        System.out.println("[nova-launcher] minecraft " + v.id() + ", main " + v.mainClass() + ", " + v.libraries().size() + " libraries for " + env.os());

        // 4. install
        Installer.Installed inst;
        try { inst = offline ? Installer.local(v, root, clientJar) : Installer.install(v, root, dl, !noAssets, System.out::println); }
        catch (IOException e) { System.err.println("ERROR: install failed: " + e.getMessage()); return 8; }
        if (installOnly) { System.out.println("[nova-launcher] install complete"); return 0; }

        // 5. plan
        Path agentJar = null;
        if (novaCp.isEmpty()) {
            List<Path> transitiveDeps = new ArrayList<>();
            // First, try to find JAR files in build/jars (preferred for shorter classpath)
            Path buildJars = NovaUtils.novaRoot().resolve("build/jars");
            if (!Boolean.getBoolean("nova.cli.staged") && Files.isDirectory(buildJars)) {
                for (String module : NOVA_MODULE_ORDER) {
                    Path jar = buildJars.resolve(module + ".jar");
                    if (Files.isRegularFile(jar)) {
                        novaCp.add(jar.toAbsolutePath());
                        if ("nova-adapter".equals(module)) {
                            agentJar = jar.toAbsolutePath();
                        }
                    }
                }
                // Also add transitive deps from build/libs
                Path buildLibs = NovaUtils.novaRoot().resolve("build/libs");
                if (Files.isDirectory(buildLibs)) {
                    try (var stream = Files.list(buildLibs)) {
                        stream.filter(p -> p.toString().endsWith(".jar"))
                              .filter(p -> TRANSITIVE_DEPS.stream().anyMatch(p.getFileName().toString()::startsWith))
                              .forEach(p -> transitiveDeps.add(p.toAbsolutePath()));
                    } catch (IOException ignored) {}
                }
            }
            // Fallback: scan current JVM classpath for directories (for IDE runs)
            if (novaCp.isEmpty()) {
                for (String s : System.getProperty("java.class.path").split(java.io.File.pathSeparator)) {
                    Path p = Paths.get(s);
                    String last = p.getFileName() == null ? "" : p.getFileName().toString();
                    if (NOVA_MODULES.stream().anyMatch(last::startsWith)) {
                        novaCp.add(p.toAbsolutePath());
                    } else if (Files.isDirectory(p)) {
                        // Also check if it's a directory containing Nova modules (e.g., build/classes/nova-adapter)
                        String dirName = p.getFileName().toString();
                        if (NOVA_MODULES.contains(dirName)) {
                            novaCp.add(p.toAbsolutePath());
                        }
                    } else if (TRANSITIVE_DEPS.stream().anyMatch(last::startsWith)) {
                        transitiveDeps.add(p.toAbsolutePath());
                    }
                }
            }
            // Find an agent JAR after assembling the runtime classpath.
            if (agentJar == null) {
                String adapterJar = NovaUtils.findNovaAdapterJar();
                if (adapterJar != null) {
                    Path jarPath = Paths.get(adapterJar).toAbsolutePath();
                    if (Files.isRegularFile(jarPath) && jarPath.toString().endsWith(".jar")) {
                        if (!novaCp.contains(jarPath)) novaCp.add(jarPath);
                        agentJar = jarPath;
                    }
                }
            }
            // Include transitive dependencies (ASM, Gson, etc.) needed by nova-adapter
            novaCp.addAll(transitiveDeps);
        }
        // DEBUG: Print novaCp
        System.out.println("[nova-launcher] DEBUG: novaCp = " + novaCp);
        if (novaCp.isEmpty()) { System.err.println("ERROR: cannot determine the Nova runtime classpath; pass --nova-classpath"); return 1; }

        // Add javaagent argument for nova-adapter if not already present
        boolean hasAgent = jvm.stream().anyMatch(arg -> arg.startsWith("-javaagent:"));
        if (!hasAgent && agentJar != null) {
            jvm.add("-javaagent:" + agentJar);
            System.out.println("[nova-launcher] Adding javaagent: " + agentJar);
        } else if (!hasAgent) {
            // Fallback: try to find nova-adapter.jar in novaCp
            for (Path p : novaCp) {
                if (Files.isRegularFile(p) && p.getFileName().toString().startsWith("nova-adapter")
                        && p.toString().endsWith(".jar")) {
                    jvm.add("-javaagent:" + p);
                    System.out.println("[nova-launcher] Adding javaagent: " + p);
                    break;
                }
            }
        }

        Files.createDirectories(gameDir);
        LaunchPlan.Plan plan = LaunchPlan.build(v, inst, new LaunchPlan.Options(jv.get().java(), user, gameDir, novaCp, mods, jvm, ProcessHandle.current().pid()), env);
        if (dry) { System.out.println("[nova-launcher] DRY RUN, command:"); plan.command().forEach(x -> System.out.println("  " + x)); return 0; }

        // 6. run
        System.out.println("[nova-launcher] starting game; log: " + gameDir.resolve("logs").resolve("nova-launch.log"));
        LaunchSupervisor.Result r = LaunchSupervisor.run(plan.command(), gameDir.resolve("logs").resolve("nova-launch.log"),
                stopOn == null ? null : Pattern.compile(stopOn), maxSeconds, graceMs, false);
        System.out.println("[nova-launcher] EVIDENCE java=" + jv.get().versionText() + " minecraft=" + v.id() + " pid=" + r.pid()
                + " exit=" + r.exitCode() + (r.stoppedByRequest() ? " (stopped by --stop-on)" : "") + (r.timedOut() ? " (TIME LIMIT)" : ""));
        if (r.timedOut()) return 124;
        return r.stoppedByRequest() ? 0 : r.exitCode();
    }

    /** nova inspect [--mc ID --root DIR | --version-json FILE]: PASS/FAIL comparison of the version JSON with the launcher's assumptions. */
    public static int inspect(String[] a) throws Exception {
        Path root = Paths.get(System.getProperty("user.home"), ".nova", "minecraft"), vj = null;
        String mc = TARGET;
        for (int i = 1; i < a.length; i++) {
            switch (a[i]) {
                case "--root" -> root = Paths.get(a[++i]);
                case "--mc" -> mc = a[++i];
                case "--version-json" -> vj = Paths.get(a[++i]);
                default -> { System.err.println("unknown option: " + a[i]); return 1; }
            }
        }
        requireVersionId(mc);
        if (vj == null) {
            vj = root.resolve("versions").resolve(mc).resolve(mc + ".json");
            if (!Files.isRegularFile(vj)) {
                try {
                    Downloader dl = Downloader.official();
                    Path man = dl.fetch(MANIFEST_URL, root.resolve("version_manifest_v2.json"), null, -1);
                    final String want = mc;
                    VersionCatalog.Entry e = VersionCatalog.find(Files.readString(man), mc).orElseThrow(() -> new IOException("version " + want + " not in the official manifest"));
                    dl.fetch(e.url(), vj, e.sha1(), -1);
                } catch (IOException e) { System.out.println("BLOCKED  obtain official version JSON: " + e.getMessage()); return 8; }
            }
        }
        System.out.println("inspecting " + vj + " (os=" + Rules.Env.current().os() + ", arch=" + Rules.Env.current().arch() + ")");
        int fails = 0;
        for (VersionInspector.Check c : VersionInspector.inspect(Files.readString(vj), Rules.Env.current())) {
            System.out.println(c.status() + "  " + c.name() + (c.detail().isEmpty() ? "" : "  [" + c.detail() + "]"));
            if (c.status() == VersionInspector.Status.FAIL) fails++;
        }
        System.out.println(fails == 0 ? "INSPECT: all checks passed" : "INSPECT: " + fails + " check(s) FAILED");
        return fails == 0 ? 0 : 1;
    }

    private static void requireVersionId(String id) {
        if (!id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}") || id.endsWith("."))
            throw new IllegalArgumentException("Invalid Minecraft version identifier: " + id);
    }

    private static int probe(String url) {
        try {
            java.net.http.HttpClient c = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(8)).build();
            return c.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).timeout(java.time.Duration.ofSeconds(10)).GET().build(), java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (Exception e) { return -1; }
    }

    public static int doctor(boolean net) {
        int rc = doctor();
        if (net) {
            System.out.println("-- network (direct HTTPS GET, no proxy tricks; status codes are informational: 200/403/404 all prove reachability) --");
            for (String u : new String[]{MANIFEST_URL, "https://libraries.minecraft.net/", "https://resources.download.minecraft.net/", "https://piston-data.mojang.com/"}) {
                int s = probe(u);
                System.out.println((s > 0 ? "PASS     " : "BLOCKED  ") + u + (s > 0 ? "  HTTP " + s : "  unreachable"));
                if (s <= 0) rc = 1;
            }
        }
        return rc;
    }

    public static int doctor() {
        System.out.println("os: " + System.getProperty("os.name") + " " + System.getProperty("os.arch") + "; running java " + System.getProperty("java.version"));
        List<JavaLocator.Install> all = JavaLocator.findAll(null);
        for (JavaLocator.Install i : all) System.out.println("java " + i.versionText() + " (major " + i.major() + ") at " + i.java());
        boolean has17 = all.stream().anyMatch(i -> i.major() == 17);
        System.out.println(has17 ? "OK: Java 17 available for Minecraft 1.20.1" : "PROBLEM: no Java 17 found (required by Minecraft 1.20.1)");
        boolean jdk = javax.tools.ToolProvider.getSystemJavaCompiler() != null;
        System.out.println(jdk ? "OK: this JVM can compile Nova mods (jdk.compiler present)" : "PROBLEM: this JVM has no compiler; compile mods with a JDK");
        return has17 && jdk ? 0 : 1;
    }
}
