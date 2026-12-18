package dev.nova.integration;

import com.sun.net.httpserver.HttpServer;
import dev.nova.devtools.LaunchCommand;
import dev.nova.launcher.Downloader;
import dev.nova.launcher.JavaLocator;
import dev.nova.testkit.T;
import java.io.*;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static dev.nova.testkit.T.*;

/**
 * Tests the launch PIPELINE (java selection, mod compile, command, GameMain bootstrap, hand-over, supervision, shutdown)
 * against a STUB class named net.minecraft.client.main.Main. THIS IS NOT MINECRAFT. It proves the plumbing only.
 */
public class LaunchPlumbingTests {
    static final String JAVA = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
    static final String CP = System.getProperty("java.class.path");

    static final String STUB = """
        package net.minecraft.client.main;
        public class Main {
            public static void main(String[] a) throws Exception {
                String mode = System.getProperty("stub.mode", "quick");
                System.out.println("STUB-GAME main args=" + String.join(" ", a));
                if (mode.equals("fail")) throw new IllegalStateException("stub crash");
                if (mode.equals("sleep")) { System.out.println("STUB-GAME sleeping pid=" + ProcessHandle.current().pid()); Thread.sleep(120000); }
            }
        }
        """;

    static final class Run {
        final Process p; final List<String> lines = new CopyOnWriteArrayList<>();
        Run(List<String> args) throws IOException {
            // SAFETY: a launch test must never be able to reach the real network or start the real game.
            if (!args.contains("--offline") && !args.contains("--dry-run"))
                throw new AssertionError("refusing to run a launch test without --offline/--dry-run: it could download and start the REAL Minecraft");
            List<String> cmd = new ArrayList<>(List.of(JAVA, "-cp", CP, "dev.nova.devtools.NovaCli", "launch")); cmd.addAll(args);
            p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            Thread t = new Thread(() -> { try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) { String l; while ((l = r.readLine()) != null) lines.add(l); } catch (IOException ignored) {} });
            t.setDaemon(true); t.start();
        }
        String await(String needle, long ms) throws Exception {
            long end = System.currentTimeMillis() + ms;
            while (System.currentTimeMillis() < end) { for (String l : lines) if (l.contains(needle)) return l; Thread.sleep(25); }
            throw new AssertionError("timeout waiting for '" + needle + "'. Output:\n" + String.join("\n", lines));
        }
        /** Waits up to {@code sec} seconds. On timeout: kills the whole process tree and fails with ALL collected output and the exit code. */
        int finish(long sec) throws Exception {
            if (!p.waitFor(sec, TimeUnit.SECONDS)) {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly(); p.waitFor(10, TimeUnit.SECONDS); Thread.sleep(300);
                throw new AssertionError("TIMEOUT after " + sec + " s; launcher tree killed (exit " + (p.isAlive() ? "?" : p.exitValue()) + "). Collected output (stdout+stderr merged):\n" + String.join("\n", lines));
            }
            Thread.sleep(150); return p.exitValue();
        }
        int idx(String needle) { for (int i = 0; i < lines.size(); i++) if (lines.get(i).contains(needle)) return i; return -1; }
    }

    record Captured(int exit, String out, String err) {}
    /** Runs the launch command IN-PROCESS with an injected downloader, capturing stdout/stderr. */
    static Captured captureRun(List<String> args, Downloader dl, String manifestUrl) throws Exception {
        PrintStream oo = System.out, oe = System.err;
        ByteArrayOutputStream bo = new ByteArrayOutputStream(), be = new ByteArrayOutputStream();
        System.setOut(new PrintStream(bo, true)); System.setErr(new PrintStream(be, true));
        int rc;
        try {
            List<String> a = new ArrayList<>(); a.add("launch"); a.addAll(args);
            rc = LaunchCommand.run(a.toArray(new String[0]), dl, manifestUrl);
        } finally { System.setOut(oo); System.setErr(oe); }
        return new Captured(rc, bo.toString(), be.toString());
    }

    static Path stubClasses, versionJson, rootDir;
    static List<String> base(Path mod, Path gameDir, String... extra) {
        List<String> a = new ArrayList<>(List.of("--root", rootDir.toString(), "--version-json", versionJson.toString(), "--offline", "--client-jar", stubClasses.toString(),
                "--allow-any-java", "--game-dir", gameDir.toString(), "--mod", mod.toString()));
        a.addAll(Arrays.asList(extra)); return a;
    }
    static Path freshMod(Path ex) throws IOException {
        Path dst = Files.createTempDirectory("mc-mod");
        try (var w = Files.walk(ex)) { for (Path p : (Iterable<Path>) w::iterator) { Path t = dst.resolve(ex.relativize(p).toString()); if (Files.isDirectory(p)) Files.createDirectories(t); else Files.copy(p, t); } }
        return dst;
    }

    public static void main(String[] args) throws Exception {
        Path repo = Paths.get(args[0]);
        Path work = Files.createTempDirectory("launch-it");
        rootDir = work.resolve("root");
        Path src = work.resolve("src/net/minecraft/client/main"); Files.createDirectories(src);
        Files.writeString(src.resolve("Main.java"), STUB);
        stubClasses = work.resolve("stubclasses"); Files.createDirectories(stubClasses);
        int rc = javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", stubClasses.toString(), src.resolve("Main.java").toString());
        yes(rc == 0, "stub compiled");
        String fixture = Files.readString(repo.resolve("nova-launcher/src/test/resources/version-fixture.json"));
        versionJson = work.resolve("1.20.1.json");
        Files.writeString(versionJson, fixture.replaceAll("(?s)\"libraries\": \\[.*\\]\\s*\\}\\s*$", "\"libraries\": [] }"));
        Path ex = repo.resolve("examples/09-minecraft-hello");

        System.out.println("== Launch pipeline against a STUB game (NOT Minecraft) ==");
        test("normal run: bootstrap -> runtime -> mod loaded -> game_start -> hand-over -> game -> game_stop, exit 0, log file written", () -> {
            Path mod = freshMod(ex), gd = work.resolve("g1");
            Run r = new Run(base(mod, gd));
            eq(0, r.finish(60));
            List<String> order = List.of("[nova-bootstrap] runtime initialized", "[nova-bootstrap] mod mc_hello: LOADED", "[MOD mc_hello] NOVA-MOD-LOADED", "[nova-bootstrap] handing over to net.minecraft.client.main.Main", "STUB-GAME main", "[MOD mc_hello] NOVA-MOD-STOPPING", "[nova-bootstrap] shutdown complete");
            int prev = -1;
            for (String o : order) { int i = r.idx(o); yes(i > prev, "'" + o + "' missing or out of order (idx " + i + " after " + prev + ")\n" + String.join("\n", r.lines)); prev = i; }
            contains(String.join("\n", r.lines), "--username NovaDev");
            contains(Files.readString(gd.resolve("logs/nova-launch.log")), "NOVA-MOD-LOADED");
            contains(String.join("\n", r.lines), "[nova-launcher] EVIDENCE");
            contains(String.join("\n", r.lines), "OFFLINE development user"); // licence/auth notice is always shown
        });
        test("the game's crash exit code is propagated (exit 1) and reported", () -> {
            Run r = new Run(base(freshMod(ex), work.resolve("g2"), "--jvm-arg", "-Dstub.mode=fail"));
            eq(1, r.finish(60)); yes(r.idx("game main threw") >= 0, "reported");
        });
        test("a mod with compile errors prevents the game from starting at all", () -> {
            Path mod = freshMod(ex);
            Files.writeString(mod.resolve("src/main.nova"), Files.readString(mod.resolve("src/main.nova")).replace("log(", "lg("));
            Run r = new Run(base(mod, work.resolve("g3")));
            eq(1, r.finish(60)); yes(r.idx("NOVA2013") >= 0, "diagnostic shown"); yes(r.idx("STUB-GAME") < 0, "game must not start");
        });
        test("--dry-run prints the command (GameMain as main class) and starts nothing", () -> {
            Run r = new Run(base(freshMod(ex), work.resolve("g4"), "--dry-run"));
            eq(0, r.finish(60)); yes(r.idx("dev.nova.launcher.GameMain") >= 0 && r.idx("STUB-GAME") < 0, String.join("\n", r.lines));
        });
        test("--stop-on: graceful stop (SIGTERM) runs game_stop, launcher exits 0, game process is gone", () -> {
            Run r = new Run(base(freshMod(ex), work.resolve("g5"), "--jvm-arg", "-Dstub.mode=sleep", "--stop-on", "STUB-GAME sleeping", "--grace-ms", "500"));
            String l = r.await("STUB-GAME sleeping pid=", 30000);
            long pid = Long.parseLong(l.substring(l.lastIndexOf('=') + 1).trim());
            eq(0, r.finish(60));
            yes(r.idx("stopped by --stop-on") >= 0, "marked");
            if (!System.getProperty("os.name").toLowerCase().contains("win")) yes(r.idx("NOVA-MOD-STOPPING") >= 0, "shutdown hook ran (game_stop): " + r.lines);
            yes(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false) == false, "game JVM must be dead");
        });
        test("launcher killed with SIGKILL: the game JVM does not survive as an orphan (parent watchdog)", () -> {
            Run r = new Run(base(freshMod(ex), work.resolve("g6"), "--jvm-arg", "-Dstub.mode=sleep"));
            String l = r.await("STUB-GAME sleeping pid=", 30000);
            long pid = Long.parseLong(l.substring(l.lastIndexOf('=') + 1).trim());
            yes(ProcessHandle.of(pid).get().isAlive(), "game alive while launcher alive");
            r.p.destroyForcibly(); r.p.waitFor();
            long end = System.currentTimeMillis() + 10000;
            while (System.currentTimeMillis() < end && ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)) Thread.sleep(100);
            yes(!ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false), "ORPHAN: game pid " + pid + " still alive");
        });
        test("launcher terminated with SIGTERM: the game JVM is stopped too", () -> {
            Run r = new Run(base(freshMod(ex), work.resolve("g7"), "--jvm-arg", "-Dstub.mode=sleep"));
            String l = r.await("STUB-GAME sleeping pid=", 30000);
            long pid = Long.parseLong(l.substring(l.lastIndexOf('=') + 1).trim());
            r.p.destroy(); r.p.waitFor(20, TimeUnit.SECONDS);
            long end = System.currentTimeMillis() + 10000;
            while (System.currentTimeMillis() < end && ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)) Thread.sleep(100);
            yes(!ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false), "ORPHAN: game pid " + pid + " still alive");
        });
        test("without --allow-any-java the launcher demands Java 17 (exit 7) when none exists on this machine", () -> {
            if (JavaLocator.find(17, null).isPresent()) { System.out.println("        (skipped: a Java 17 exists here)"); return; }
            List<String> a = new ArrayList<>(base(freshMod(ex), work.resolve("g8"))); a.remove("--allow-any-java");
            Run r = new Run(a);
            eq(7, r.finish(60)); yes(r.idx("Java 17 is required") >= 0, String.join("\n", r.lines));
        });
        // History: this test used to run the launcher with the REAL network (no --offline). On a machine with internet it downloaded
        // Minecraft and started the real client, so the test never ended. It is now deterministic: the downloader and manifest URL are
        // injected (loopback fixtures), so neither the real Mojang hosts nor a game process can be involved.
        T.testTimeout("online mode with no network fails cleanly (exit 8), no game process, nothing installed", 60, () -> {
            int port; try (ServerSocket ss = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) { port = ss.getLocalPort(); } // closed port = connection refused
            Path root = work.resolve("net-root"), gd = work.resolve("net-game");
            long childrenBefore = ProcessHandle.current().children().count();
            Captured c = captureRun(List.of("--root", root.toString(), "--game-dir", gd.toString(), "--allow-any-java", "--mod", freshMod(ex).toString()),
                    new Downloader(Set.of("*loopback*"), true), "http://127.0.0.1:" + port + "/version_manifest_v2.json");
            eq(8, c.exit); contains(c.err, "cannot obtain the version JSON"); contains(c.err, "cannot reach");
            yes(!c.out.contains("starting game") && !c.out.contains("[nova-bootstrap]"), "no game was started: " + c.out);
            eq(childrenBefore, ProcessHandle.current().children().count());
            yes(!Files.exists(root.resolve("versions")) && !Files.exists(gd.resolve("logs")), "nothing installed, no game log");
        });
        T.testTimeout("manifest OK but version JSON fails its SHA-1: exit 8, integrity check not bypassed, nothing launched", 60, () -> {
            HttpServer srv = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            int port = srv.getAddress().getPort();
            byte[] vjson = Files.readAllBytes(repo.resolve("nova-launcher/src/test/resources/version-fixture.json"));
            byte[] manifest = ("{\"versions\":[{\"id\":\"1.20.1\",\"url\":\"http://127.0.0.1:" + port + "/v.json\",\"sha1\":\"" + "0".repeat(40) + "\"}]}").getBytes();
            srv.createContext("/m.json", ex2 -> { ex2.sendResponseHeaders(200, manifest.length); ex2.getResponseBody().write(manifest); ex2.close(); });
            srv.createContext("/v.json", ex2 -> { ex2.sendResponseHeaders(200, vjson.length); ex2.getResponseBody().write(vjson); ex2.close(); });
            srv.start();
            try {
                Path root = work.resolve("sha-root");
                Captured c = captureRun(List.of("--root", root.toString(), "--game-dir", work.resolve("sha-game").toString(), "--allow-any-java", "--mod", freshMod(ex).toString()),
                        new Downloader(Set.of("*loopback*"), true), "http://127.0.0.1:" + port + "/m.json");
                eq(8, c.exit); contains(c.err, "SHA-1 mismatch");
                yes(!Files.exists(root.resolve("versions/1.20.1/1.20.1.json")), "corrupt JSON must not be kept");
                yes(!c.out.contains("[nova-bootstrap]"), "no game started");
            } finally { srv.stop(0); }
        });
        test("safety guard: a launch test that could reach the real network/game is refused before anything starts", () ->
            contains(throwsEx(AssertionError.class, () -> new Run(List.of("--root", work.resolve("guard").toString(), "--allow-any-java"))).getMessage(), "REAL Minecraft"));
        test("--offline without the version JSON: exit 8 and no game process (subprocess)", () -> {
            Run r = new Run(List.of("--root", work.resolve("empty-offline").toString(), "--offline", "--allow-any-java", "--mod", freshMod(ex).toString()));
            eq(8, r.finish(60)); yes(r.idx("not found and --offline was given") >= 0, String.join("\n", r.lines));
            yes(r.idx("[nova-bootstrap]") < 0 && r.idx("STUB-GAME") < 0, "no game started");
        });
        System.exit(T.summary("launch-plumbing"));
    }
}
