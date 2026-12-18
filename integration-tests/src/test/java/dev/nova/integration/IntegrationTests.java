package dev.nova.integration;

import dev.nova.testkit.T;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static dev.nova.testkit.T.*;

/**
 * Multi-process tests. The "game" is dev.nova.devtools.DevHost (a simulated loop, NOT Minecraft); the loader,
 * program host, live-patch server, protocol, compiler and CLI are the real production classes.
 */
public class IntegrationTests {
    static final String JAVA = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
    // Use the actual runtime classpath provided by Gradle (includes all project classes and dependencies)
    static final String CP = System.getProperty("java.class.path");
    // Get Nova root from the first classpath entry that contains build/classes or build/libs
    static final String NOVA_ROOT;

    static {
        String testCp = System.getProperty("java.class.path");
        // Find the project root by locating build/classes or build/libs in the classpath entries
        String root = ".";
        String[] entries = testCp.split(java.io.File.pathSeparator);
        for (String entry : entries) {
            int idx = entry.indexOf("\\build\\classes\\");
            if (idx < 0) idx = entry.indexOf("/build/classes/");
            if (idx < 0) idx = entry.indexOf("\\build\\libs\\");
            if (idx < 0) idx = entry.indexOf("/build/libs/");
            if (idx >= 0) {
                root = entry.substring(0, idx);
                break;
            }
        }
        // Fallback: if first entry is like "build/classes/tests-integration", go up to project root
        if (root.equals(".") && entries.length > 0) {
            Path p = Paths.get(entries[0]).toAbsolutePath();
            Path buildClasses = p.getParent(); // build/classes
            Path build = buildClasses.getParent(); // build
            root = build.getParent().toString(); // project root
        }
        NOVA_ROOT = root;
    }

    private static String findNovaAdapterJar() {
        // Try to find nova-adapter.jar in build/jars relative to Nova root
        Path buildJars = Paths.get(NOVA_ROOT, "build", "jars");
        if (Files.isDirectory(buildJars)) {
            Path jar = buildJars.resolve("nova-adapter.jar");
            if (Files.isRegularFile(jar)) {
                return jar.toAbsolutePath().toString();
            }
        }
        // Fallback: scan current JVM classpath for nova-adapter
        for (String s : System.getProperty("java.class.path").split(java.io.File.pathSeparator)) {
            Path p = Paths.get(s);
            String last = p.getFileName() == null ? "" : p.getFileName().toString();
            if (last.startsWith("nova-adapter")) {
                return p.toAbsolutePath().toString();
            }
        }
        return null;
    }

    static final class Proc implements AutoCloseable {
        final Process p; final List<String> lines = new CopyOnWriteArrayList<>(); final BufferedWriter stdin;
        Proc(String main, String... args) throws IOException {
            List<String> cmd = new ArrayList<>(List.of(JAVA, "-cp", CP));
            // Pass nova.adapter.jar system property for InMemoryCompiler to find RegistryManager
            String adapterJar = findNovaAdapterJar();
            if (adapterJar != null) {
                cmd.add("-Dnova.adapter.jar=" + adapterJar);
            }
            cmd.add(main); cmd.addAll(Arrays.asList(args));
            p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            stdin = new BufferedWriter(new OutputStreamWriter(p.getOutputStream()));
            Thread t = new Thread(() -> { try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) { String l; while ((l = r.readLine()) != null) lines.add(l); } catch (IOException ignored) {} });
            t.setDaemon(true); t.start();
        }
        void send(String s) throws IOException { stdin.write(s + "\n"); stdin.flush(); }
        String await(String needle, long ms) throws Exception {
            long end = System.currentTimeMillis() + ms;
            while (System.currentTimeMillis() < end) {
                for (String l : lines) if (l.contains(needle)) return l;
                Thread.sleep(25);
            }
            throw new AssertionError("timeout waiting for '" + needle + "'. Output so far:\n" + String.join("\n", lines));
        }
        long pid() { return p.pid(); }
        @Override public void close() { p.destroyForcibly(); }
    }
    static String cli(Path dir, String... args) throws Exception {
        List<String> cmd = new ArrayList<>(List.of(JAVA, "-cp", CP));
        String adapterJar = findNovaAdapterJar();
        if (adapterJar != null) {
            cmd.add("-Dnova.adapter.jar=" + adapterJar);
        }
        cmd.add("dev.nova.devtools.NovaCli");
        cmd.addAll(Arrays.asList(args));
        Process pr = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        return pr.waitFor() + "\n" + out;
    }
    static int rc(String r) { return Integer.parseInt(r.substring(0, r.indexOf('\n'))); }
    static Path copy(Path src) throws IOException {
        Path dst = Files.createTempDirectory("nova-it");
        try (var w = Files.walk(src)) { for (Path p : (Iterable<Path>) w::iterator) { Path t = dst.resolve(src.relativize(p).toString()); if (Files.isDirectory(p)) Files.createDirectories(t); else Files.copy(p, t); } }
        return dst;
    }
    static void edit(Path f, String from, String to) throws IOException {
        String s = Files.readString(f); yes(s.contains(from), "edit anchor missing: " + from);
        Files.writeString(f, s.replace(from, to));
    }
    static List<Integer> ticks(List<String> lines, String marker) {
        List<Integer> r = new ArrayList<>();
        for (String l : lines) if (l.contains(marker)) r.add(Integer.parseInt(l.substring(l.lastIndexOf('@') + 1).trim()));
        return r;
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        Path ex = root.resolve("examples");

        System.out.println("== Live reload across processes (save -> change, same process, no restart) ==");
        Path proj = copy(ex.resolve("07-live-update"));
        Path main = proj.resolve("src/main.nova");
        try (Proc host = new Proc("dev.nova.devtools.DevHost", "--tick-ms", "50", proj.toString())) {
            String ready = host.await("[host] ready pid=", 15000);
            long hostPid = Long.parseLong(ready.replaceAll(".*pid=(\\d+).*", "$1"));
            host.await("heartbeat version 1", 10000);

            test("the host really runs as a separate OS process", () -> { yes(hostPid != ProcessHandle.current().pid(), "different pid"); eq(hostPid, host.pid()); });

            try (Proc watch = new Proc("dev.nova.devtools.NovaCli", "watch", proj.toString(), "1")) {
                watch.await("WATCHING", 10000);
                Thread.sleep(200);
                edit(main, "return \"version 1\"", "return \"version 2\"");           // <- the developer saves the file
                test("save is detected, compiled, sent and acknowledged APPLIED by the client", () -> {
                    watch.await("RELOAD APPLIED", 15000);
                    host.await("[reload] live_demo -> APPLIED", 5000);
                });
                test("behaviour changed in the running process: 'version 2' appears", () -> host.await("heartbeat version 2", 10000));
                test("no restart: same PID alive, tick counter never reset, no heartbeat lost to a reload gap", () -> {
                    yes(host.p.isAlive(), "host alive"); eq(1, (int) host.lines.stream().filter(l -> l.contains("[host] ready")).count());
                    List<Integer> all = new ArrayList<>(ticks(host.lines, "heartbeat"));
                    for (int i = 1; i < all.size(); i++) eq(all.get(i - 1) + 5, all.get(i));   // 5,10,15,... strictly continuous
                    yes(!ticks(host.lines, "version 1").isEmpty() && !ticks(host.lines, "version 2").isEmpty(), "both versions seen in ONE run");
                });
                test("player_join handler also sees the new function without restart", () -> {
                    host.send("join Alice");
                    host.await("[CHAT -> Alice] version 2", 5000);
                });
            }

            System.out.println("== Failure handling ==");
            test("compile error: nothing is sent, exit code 1, running version stays 'version 2'", () -> {
                Files.writeString(proj.resolve("good.bak"), Files.readString(main));
                edit(main, "return \"version 2\"", "return 42");
                String r = cli(proj, "reload", proj.toString());
                eq(1, rc(r)); contains(r, "NOVA2042"); contains(r, "RELOAD NOT SENT"); contains(r, "previous version stays active");
                int mark = host.lines.size(); Thread.sleep(400);
                for (String l : host.lines.subList(mark, host.lines.size())) if (l.contains("heartbeat")) contains(l, "version 2");
                yes(host.lines.stream().noneMatch(l -> l.contains("[reload]") && l.contains("REJECTED")), "host never saw the broken patch");
            });
            test("recovery: fixing the file and reloading works again", () -> {
                Files.writeString(main, Files.readString(proj.resolve("good.bak")));
                edit(main, "return \"version 2\"", "return \"version 3\"");
                String r = cli(proj, "reload", proj.toString());
                eq(0, rc(r)); contains(r, "RELOAD APPLIED"); host.await("heartbeat version 3", 8000);
            });
            test("item added: RESTART_REQUIRED (exit 2), behaviour unchanged", () -> {
                edit(main, "fn message()", "item gem { name = \"Gem\" }\nfn message()");
                edit(main, "return \"version 3\"", "return \"version 4\"");
                String r = cli(proj, "reload", proj.toString());
                eq(2, rc(r)); contains(r, "RESTART_REQUIRED");
                int mark = host.lines.size(); Thread.sleep(500);
                for (String l : host.lines.subList(mark, host.lines.size())) yes(!l.contains("version 4"), "version 4 must not be active: " + l);
            });
            test("stale session file after the host is killed: NOT applied (exit 3), never reported as success", () -> {
                host.p.destroyForcibly(); host.p.waitFor();
                String r = cli(proj, "reload", proj.toString());
                eq(3, rc(r)); yes(!r.contains("RELOAD APPLIED"), r); contains(r, "nothing was applied");
            });
        }

        System.out.println("== Loader with real projects ==");
        test("dependency order: consumer loads after core_lib even if listed first", () -> {
            Path lib = copy(ex.resolve("08-dependencies/core-lib")), con = copy(ex.resolve("08-dependencies/consumer"));
            try (Proc h = new Proc("dev.nova.devtools.DevHost", "--tick-ms", "20", "--ticks", "3", con.toString(), lib.toString())) {
                h.await("consumer loaded after core_lib", 15000);
                int a = h.lines.indexOf(h.lines.stream().filter(l -> l.contains("loaded core_lib")).findFirst().orElseThrow());
                int b = h.lines.indexOf(h.lines.stream().filter(l -> l.contains("loaded consumer")).findFirst().orElseThrow());
                yes(a < b, "core_lib loaded before consumer");
            }
        });
        test("missing dependency: consumer alone is rejected with RES003 and does not run", () -> {
            Path con = copy(ex.resolve("08-dependencies/consumer"));
            try (Proc h = new Proc("dev.nova.devtools.DevHost", "--tick-ms", "20", "--ticks", "3", con.toString())) {
                h.await("RES003", 15000); Thread.sleep(300);
                yes(h.lines.stream().noneMatch(l -> l.contains("consumer loaded after")), "consumer must not run");
            }
        });
        test("command example runs through the host (heal_mod)", () -> {
            Path d = copy(ex.resolve("05-custom-command"));
            try (Proc h = new Proc("dev.nova.devtools.DevHost", "--tick-ms", "30", d.toString())) {
                h.await("[host] ready", 15000);
                h.send("join Bob"); h.await("[host]", 3000);
                h.send("cmd heal_mod heal");
                h.await("[CHAT -> Bob] Salute ripristinata", 5000); h.await("Bob health now 20.0", 5000);
            }
        });
        test("item/block declarations show up in the host registry output", () -> {
            Path d = copy(ex.resolve("03-custom-item"));
            try (Proc h = new Proc("dev.nova.devtools.DevHost", "--tick-ms", "30", "--ticks", "2", d.toString())) {
                h.await("registry item:ruby name=\"Ruby\" rarity=rare stack_size=64 texture=\"textures/item/ruby.png\"", 15000);
            }
        });

        System.out.println("== CLI ==");
        test("check: exit 1 + diagnostics for a broken file, exit 0 for a good one", () -> {
            Path bad = Files.createTempFile("bad", ".nova"); Files.writeString(bad, "mod \"bad_mod\" { name = \"B\" version = \"1.0.0\" }\non tick(n) { lg(\"x\") }");
            String r = cli(null, "check", bad.toString());
            eq(1, rc(r)); contains(r, "NOVA2013"); contains(r, "did you mean 'log'");
            eq(0, rc(cli(null, "check", ex.resolve("01-hello-world/src/main.nova").toString())));
        });
        test("build writes generated Java and class files", () -> {
            Path d = copy(ex.resolve("02-join-message"));
            String r = cli(null, "build", d.toString());
            eq(0, rc(r)); yes(Files.exists(d.resolve("build/nova/generated/M_join_message.java")), "java");
            yes(Files.exists(d.resolve("build/nova/classes/nova_gen/M_join_message.class")), "class");
        });
        test("manifest id differing from the mod id in the .nova file is an explicit error", () -> {
            Path d = copy(ex.resolve("01-hello-world"));
            edit(d.resolve("nova.mod.json"), "\"hello_world\"", "\"other_id\"");
            String r = cli(null, "reload", d.toString());
            eq(1, rc(r)); contains(r, "does not match nova.mod.json");
        });
        test("validate: ok order for 08-dependencies; failure for consumer alone", () -> {
            String ok = cli(null, "validate", ex.resolve("08-dependencies/consumer").toString(), ex.resolve("08-dependencies/core-lib").toString());
            eq(0, rc(ok)); contains(ok, "core_lib@1.2.0 -> consumer@0.3.0");
            eq(1, rc(cli(null, "validate", ex.resolve("08-dependencies/consumer").toString())));
        });
        System.exit(T.summary("integration"));
    }
}
