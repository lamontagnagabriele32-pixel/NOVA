package dev.nova.launcher;

import com.sun.net.httpserver.HttpServer;
import dev.nova.testkit.T;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static dev.nova.testkit.T.*;

/** Pure-logic tests. NOTHING here starts Minecraft; the fixture JSON is synthetic (see its _comment). */
public class LauncherTests {
    static final Rules.Env LINUX = new Rules.Env("linux", "amd64", "6.1", Map.of());
    static final Rules.Env WIN = new Rules.Env("windows", "amd64", "10.0", Map.of());
    static final Rules.Env MAC = new Rules.Env("osx", "aarch64", "14.0", Map.of());

    /** Platform-correct text of a path: "/g/x" is "\\g\\x" on Windows. The launcher must emit exactly Path.toString(). */
    static String P(String p) { return Paths.get(p).toString(); }

    /** java executable of the running JVM; on Windows the file is java.exe (a path without .exe is NOT a regular file there). */
    static Path runningJava() {
        boolean win = System.getProperty("os.name", "").toLowerCase().contains("win");
        return Paths.get(System.getProperty("java.home"), "bin", win ? "java.exe" : "java");
    }

    static String sha1(byte[] b) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(b)); }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.err.println("Usage: LauncherTests <repo-root-path>");
            System.exit(1);
        }
        Path root = Paths.get(args[0]);
        String fixture = Files.readString(root.resolve("nova-launcher/src/test/resources/version-fixture.json"));

        System.out.println("== Java detection ==");
        test("--java is never silently replaced: nonexistent path, wrong major and unrunnable file all FAIL with a clear message", () -> {
            var none = JavaLocator.resolve(17, "/definitely/not/here/java");
            yes(none.install().isEmpty(), "absent"); contains(none.error(), "does not exist");
            String running = runningJava().toString();
            int cur = Runtime.version().feature();
            var wrong = JavaLocator.resolve(cur + 1, running);   // a real, working Java of the WRONG major
            yes(wrong.install().isEmpty(), "wrong major rejected"); contains(wrong.error(), "not substituting another Java");
            var right = JavaLocator.resolve(cur, running);
            yes(right.install().isPresent() && right.install().get().major() == cur, "right major accepted");
            Path notJava = Files.createTempFile("notjava", ".bin"); Files.writeString(notJava, "x");
            yes(JavaLocator.resolve(17, notJava.toString()).install().isEmpty(), "non-executable file rejected");
        });
        test("parseMajor handles 17.0.9, 1.8.0_392, 21, 21.0.10, 17", () -> {
            eq(17, JavaLocator.parseMajor("17.0.9")); eq(8, JavaLocator.parseMajor("1.8.0_392"));
            eq(21, JavaLocator.parseMajor("21")); eq(21, JavaLocator.parseMajor("21.0.10")); eq(17, JavaLocator.parseMajor("17"));
        });
        test("probe() of the running JVM reports its real major version", () -> {
            var i = JavaLocator.probe(runningJava()).orElseThrow();
            eq(Runtime.version().feature(), i.major());
        });
        test("find() returns empty (not a wrong JVM) when the requested major does not exist", () ->
            yes(JavaLocator.find(7, null).isEmpty(), "Java 7 should not exist"));

        System.out.println("== Mojang rules ==");
        test("no rules = allowed; rules default to disallow; last matching rule wins", () -> {
            yes(Rules.allowed(null, LINUX), "null");
            var onlyWin = dev.nova.api.Json.parse("[{\"action\":\"allow\",\"os\":{\"name\":\"windows\"}}]");
            yes(Rules.allowed(onlyWin, WIN) && !Rules.allowed(onlyWin, LINUX), "os name");
            var notWin = dev.nova.api.Json.parse("[{\"action\":\"allow\"},{\"action\":\"disallow\",\"os\":{\"name\":\"windows\"}}]");
            yes(Rules.allowed(notWin, LINUX) && !Rules.allowed(notWin, WIN), "allow then disallow");
        });
        test("feature rules: demo flag off by default, on when enabled", () -> {
            var demo = dev.nova.api.Json.parse("[{\"action\":\"allow\",\"features\":{\"is_demo_user\":true}}]");
            yes(!Rules.allowed(demo, LINUX), "off");
            yes(Rules.allowed(demo, new Rules.Env("linux", "amd64", "", Map.of("is_demo_user", true))), "on");
        });

        System.out.println("== Version JSON ==");
        test("parse: id, main class, Java 17, client + asset index artifacts", () -> {
            GameVersion v = GameVersion.parse(fixture, LINUX);
            eq("1.20.1", v.id()); eq("net.minecraft.client.main.Main", v.mainClass()); eq(17, v.javaMajor());
            eq("5", v.assetIndexId()); eq(20L, v.client().size());
        });
        test("libraries are filtered per OS (natives only for the matching platform)", () -> {
            List<String> lin = GameVersion.parse(fixture, LINUX).libraries().stream().map(GameVersion.Library::name).toList();
            List<String> win = GameVersion.parse(fixture, WIN).libraries().stream().map(GameVersion.Library::name).toList();
            List<String> mac = GameVersion.parse(fixture, MAC).libraries().stream().map(GameVersion.Library::name).toList();
            yes(lin.contains("org.lwjgl:lwjgl:3.3.1:natives-linux") && !lin.contains("org.lwjgl:lwjgl:3.3.1:natives-windows"), "linux " + lin);
            yes(win.contains("org.lwjgl:lwjgl:3.3.1:natives-windows") && !win.contains("x:only-not-windows:1"), "windows " + win);
            yes(mac.contains("org.lwjgl:lwjgl:3.3.1:natives-macos"), "mac " + mac);
        });
        test("malformed inputs fail explicitly", () -> {
            throwsEx(GameVersion.VersionFormatException.class, () -> GameVersion.parse("{bad", LINUX));
            throwsEx(GameVersion.VersionFormatException.class, () -> GameVersion.parse("{\"id\":\"1.7\",\"minecraftArguments\":\"x\"}", LINUX));
            throwsEx(GameVersion.VersionFormatException.class, () -> GameVersion.parse(fixture.replace("3333333333333333333333333333333333333333", "zz"), LINUX));
        });
        test("catalog lookup finds a version by id", () -> {
            String m = "{\"versions\":[{\"id\":\"1.20.2\",\"url\":\"u2\",\"sha1\":\"a\"},{\"id\":\"1.20.1\",\"url\":\"u1\",\"sha1\":\"b\"}]}";
            eq("u1", VersionCatalog.find(m, "1.20.1").orElseThrow().url());
            yes(VersionCatalog.find(m, "9.9").isEmpty(), "absent");
        });

        System.out.println("== Version inspector ==");
        test("fixture passes every inspector check on linux, windows and mac", () -> {
            for (Rules.Env e : List.of(LINUX, WIN, MAC))
                for (VersionInspector.Check c : VersionInspector.inspect(fixture, e)) eq(VersionInspector.Status.PASS, c.status());
        });
        test("inspector FAILS on an unknown active placeholder, an unknown rule key and a wrong Java major", () -> {
            String badVar = fixture.replace("\"${version_type}\"", "\"${brand_new_placeholder}\"");
            yes(VersionInspector.inspect(badVar, LINUX).stream().anyMatch(c -> c.status() == VersionInspector.Status.FAIL && c.detail().contains("brand_new_placeholder")), "placeholder");
            String badRule = fixture.replace("\"features\": { \"is_demo_user\": true }", "\"somethingNew\": 1");
            yes(VersionInspector.inspect(badRule, LINUX).stream().anyMatch(c -> c.status() == VersionInspector.Status.FAIL && c.detail().contains("somethingNew")), "rule key");
            String badJava = fixture.replace("\"majorVersion\": 17", "\"majorVersion\": 21");
            yes(VersionInspector.inspect(badJava, LINUX).stream().anyMatch(c -> c.status() == VersionInspector.Status.FAIL && c.name().contains("javaVersion")), "java");
        });
        test("every placeholder the inspector considers 'supplied' is really supplied by LaunchPlan", () -> {
            StringBuilder phs = new StringBuilder();
            for (String ph : VersionInspector.SUPPLIED) phs.append(phs.length() == 0 ? "" : ",").append("\"${").append(ph).append("}\"");
            String marker = "\"game\": [";
            String json = fixture.replace(marker, marker + phs + ",");
            GameVersion gv = GameVersion.parse(json, LINUX);
            Installer.Installed in = new Installer.Installed(Paths.get("/g/c.jar"), List.of(Paths.get("/g/l.jar")), Paths.get("/g/a"), Paths.get("/g/n"));
            LaunchPlan.build(gv, in, new LaunchPlan.Options(Paths.get("j"), "Dev", Paths.get("g"), List.of(), List.of(), List.of(), 1), LINUX); // throws on any unsupplied placeholder
        });

        System.out.println("== Launch plan ==");
        GameVersion v = GameVersion.parse(fixture, LINUX);
        Installer.Installed inst = new Installer.Installed(Paths.get("/g/client.jar"), List.of(Paths.get("/g/lib1.jar"), Paths.get("/g/lib2.jar")), Paths.get("/g/assets"), Paths.get("/g/natives"));
        LaunchPlan.Plan plan = LaunchPlan.build(v, inst, new LaunchPlan.Options(Paths.get("/jdk17/bin/java"), "Dev", Paths.get("/g/game"),
                List.of(Paths.get("/n/nova-runtime")), List.of(Paths.get("/mods/a")), List.of("-Xmx2G"), 4242), LINUX);
        List<String> c = plan.command();
        test("command layout: java, JVM args, -cp, GameMain (not Minecraft's main) then game args", () -> {
            eq(P("/jdk17/bin/java"), c.get(0));
            int cp = c.indexOf("-cp"), main = c.indexOf("dev.nova.launcher.GameMain");
            yes(cp > 0 && main > cp, "order");
            eq(String.join(java.io.File.pathSeparator, P("/g/lib1.jar"), P("/g/lib2.jar"), P("/g/client.jar"), P("/n/nova-runtime")), c.get(cp + 1));
            yes(c.contains("-Dnova.realMain=net.minecraft.client.main.Main"), "real main passed as property");
            yes(c.contains("-Dnova.parentPid=4242") && c.contains("-Dnova.mods=" + P("/mods/a")), "props");
            yes(c.contains("-Djava.library.path=" + P("/g/natives")), "natives dir");
            yes(!c.contains("-XstartOnFirstThread") && !c.contains("--demo"), "rule-guarded args absent on linux, demo off");
            List<String> game = c.subList(main + 1, c.size());
            eq("--username", game.get(0)); eq("Dev", game.get(1));
            yes(game.contains("--version") && game.contains("1.20.1") && game.contains("--assetIndex") && game.contains("5"), "game args");
        });
        test("paths with spaces (C:\\Program Files\\Java\\jdk-17) stay ONE argument each; no quoting is baked into the list", () -> {
            LaunchPlan.Plan sp = LaunchPlan.build(v, inst, new LaunchPlan.Options(Paths.get("/Program Files/Java/jdk-17/bin/java"), "Dev", Paths.get("/My Games/mc"),
                    List.of(Paths.get("/Nova Home/nova-runtime")), List.of(Paths.get("/My Mods/a")), List.of(), 1), LINUX);
            List<String> cc = sp.command();
            eq(P("/Program Files/Java/jdk-17/bin/java"), cc.get(0)); yes(cc.get(0).contains(" "), "space preserved");
            eq(P("/My Games/mc"), cc.get(cc.indexOf("--gameDir") + 1));
            yes(cc.contains("-Dnova.mods=" + P("/My Mods/a")), "mods property with spaces intact");
            yes(cc.stream().noneMatch(x -> x.startsWith("\"") || x.endsWith("\"")), "no literal quote characters added");
        });
        test("Windows-style literals are emitted verbatim (runs on Windows only; skipped elsewhere)", () -> {
            if (java.io.File.separatorChar != '\\') { System.out.println("        (skipped: not Windows)"); return; }
            String jv = "C:\\Program Files\\Java\\jdk-17\\bin\\java.exe", gd = "C:\\Users\\Dev\\.nova\\minecraft\\game";
            LaunchPlan.Plan wp = LaunchPlan.build(v, new Installer.Installed(Paths.get("C:\\mc\\client.jar"), List.of(Paths.get("C:\\mc\\libraries\\a.jar")), Paths.get("C:\\mc\\assets"), Paths.get("C:\\mc\\natives")),
                    new LaunchPlan.Options(Paths.get(jv), "Dev", Paths.get(gd), List.of(Paths.get("C:\\nova\\build\\classes\\nova-runtime")), List.of(), List.of(), 1), LINUX);
            eq(jv, wp.command().get(0)); eq(gd, wp.command().get(wp.command().indexOf("--gameDir") + 1));
            eq("C:\\mc\\libraries\\a.jar;C:\\mc\\client.jar;C:\\nova\\build\\classes\\nova-runtime", wp.command().get(wp.command().indexOf("-cp") + 1));
        });
        test("macOS adds -XstartOnFirstThread; offline UUID is deterministic", () -> {
            yes(LaunchPlan.build(v, inst, new LaunchPlan.Options(Paths.get("j"), "Dev", Paths.get("g"), List.of(), List.of(), List.of(), 1), MAC).command().contains("-XstartOnFirstThread"), "mac flag");
            eq(LaunchPlan.offlineUuid("Dev"), LaunchPlan.offlineUuid("Dev"));
            yes(!LaunchPlan.offlineUuid("Dev").equals(LaunchPlan.offlineUuid("Other")), "differs");
        });
        test("unknown placeholder is an explicit error, not an empty string", () ->
            contains(throwsEx(IllegalArgumentException.class, () -> GameVersion.resolveArgs(List.of("${nope}"), LINUX, Map.of())).getMessage(), "nope"));

        System.out.println("== Downloader (local HTTP server; official hosts are NOT contacted) ==");
        HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger hits = new AtomicInteger();
        byte[] good = "hello-library".getBytes(StandardCharsets.UTF_8);
        srv.createContext("/good", ex -> { hits.incrementAndGet(); ex.sendResponseHeaders(200, good.length); ex.getResponseBody().write(good); ex.close(); });
        srv.createContext("/gone", ex -> { ex.sendResponseHeaders(404, -1); ex.close(); });
        srv.createContext("/redir", ex -> { ex.getResponseHeaders().add("Location", "https://evil.example/x"); ex.sendResponseHeaders(302, -1); ex.close(); });
        srv.start();
        String base = "http://127.0.0.1:" + srv.getAddress().getPort();
        Downloader dl = new Downloader(Set.of("*loopback*"), true);
        Path tmp = Files.createTempDirectory("dl");
        try {
            test("verified download succeeds; second call is a cache hit (no request)", () -> {
                Path f = dl.fetch(base + "/good", tmp.resolve("a/good.jar"), sha1(good), good.length);
                eq("hello-library", Files.readString(f));
                int before = hits.get();
                dl.fetch(base + "/good", tmp.resolve("a/good.jar"), sha1(good), good.length);
                eq(before, hits.get());
            });
            test("wrong SHA-1 is rejected and nothing is left behind", () -> {
                Path dest = tmp.resolve("b/bad.jar");
                contains(throwsEx(Downloader.DownloadException.class, () -> dl.fetch(base + "/good", dest, "0".repeat(40), good.length)).getMessage(), "SHA-1 mismatch");
                yes(!Files.exists(dest), "no file");
                try (var s = Files.list(dest.getParent())) { eq(0L, s.count()); }
            });
            test("wrong size is rejected", () -> contains(throwsEx(Downloader.DownloadException.class, () -> dl.fetch(base + "/good", tmp.resolve("c.jar"), sha1(good), 3)).getMessage(), "size mismatch"));
            test("HTTP errors and redirects are not followed", () -> {
                contains(throwsEx(Downloader.DownloadException.class, () -> dl.fetch(base + "/gone", tmp.resolve("d.jar"), "0".repeat(40), -1)).getMessage(), "404");
                contains(throwsEx(Downloader.DownloadException.class, () -> dl.fetch(base + "/redir", tmp.resolve("e.jar"), "0".repeat(40), -1)).getMessage(), "302");
            });
            test("host allow-list and HTTPS are enforced", () -> {
                Downloader off = Downloader.official();
                contains(throwsEx(Downloader.DownloadException.class, () -> off.fetch("https://evil.example/a.jar", tmp.resolve("f.jar"), "0".repeat(40), -1)).getMessage(), "not allow-listed");
                contains(throwsEx(Downloader.DownloadException.class, () -> off.fetch("http://libraries.minecraft.net/a.jar", tmp.resolve("g.jar"), "0".repeat(40), -1)).getMessage(), "non-HTTPS");
                contains(throwsEx(Downloader.DownloadException.class, () -> off.fetch(base + "/good", tmp.resolve("h.jar"), "0".repeat(40), -1)).getMessage(), "non-HTTPS"); // loopback http only in test mode
            });
            test("installer rejects path traversal from a malicious version JSON", () ->
                throwsEx(java.io.IOException.class, () -> Installer.safeRel("../../etc/passwd")));
            test("offline install reports missing libraries instead of starting", () -> {
                Path r = Files.createTempDirectory("off");
                Files.createDirectories(r.resolve("versions/1.20.1")); Files.write(r.resolve("versions/1.20.1/1.20.1.jar"), new byte[]{1});
                contains(throwsEx(java.io.IOException.class, () -> Installer.local(v, r, null)).getMessage(), "missing in offline mode");
            });
        } finally { srv.stop(0); }
        System.exit(T.summary("launcher"));
    }
}
