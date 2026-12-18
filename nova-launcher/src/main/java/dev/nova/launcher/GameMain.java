package dev.nova.launcher;

import dev.nova.adapter.NovaAdapter;
import dev.nova.api.ModManifest;
import dev.nova.api.ProgramHost;
import dev.nova.api.Nova;
import dev.nova.protocol.SessionInfo;
import dev.nova.runtime.ModLoader;
import dev.nova.runtime.PrecompiledModModule;
import dev.nova.runtime.LivePatchServer;
import dev.nova.runtime.ResourceManagerImpl;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Entry point of the GAME JVM. Runs inside the same JVM as Minecraft:
 *  1. initializes the Nova runtime, 2. loads precompiled Nova mods, 3. fires game_start,
 *  4. hands over to the real Minecraft main (system property nova.realMain), 5. fires game_stop from a shutdown hook.
 * It uses no compiler, so it works on a plain Java 17 runtime. All progress lines start with "[nova-bootstrap]".
 */
public final class GameMain {
    static void say(String s) { System.out.println("[nova-bootstrap] " + s); System.out.flush(); }

    public static void main(String[] args) throws Exception {
        String realMain = System.getProperty("nova.realMain");
        if (realMain == null) { System.err.println("[nova-bootstrap] FATAL: -Dnova.realMain is not set"); System.exit(2); }
        say("java " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + "), os " + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        say("minecraft version (declared) " + System.getProperty("nova.mcVersion", "?") + ", real main " + realMain);

        startParentWatchdog();

        ProgramHost host = new ProgramHost(GameMain::say);
        Nova.setLogSink((mod, msg) -> System.out.println("[MOD " + mod + "] " + msg));
        ModLoader loader = new ModLoader(host, GameMain::say);
        say("runtime initialized (Nova " + ModLoader.NOVA_VERSION + ")");

        // Initialize NovaAdapter to hook into Minecraft
        ResourceManagerImpl resourceManager = ResourceManagerImpl.getInstance();
        NovaAdapter.init(host, GameMain::say, resourceManager);
        say("Nova adapter initialized");

        List<ModLoader.Candidate> cands = new ArrayList<>();
        String mods = System.getProperty("nova.mods", "");
        for (String d : mods.split(java.io.File.pathSeparator)) {
            if (d.isEmpty()) continue;
            Path dir = Paths.get(d);
            try {
                ModManifest m = ModManifest.parse(Files.readString(dir.resolve("nova.mod.json")));
                cands.add(new ModLoader.Candidate(m, dir, PrecompiledModModule::new));
            } catch (IOException | ModManifest.ManifestException e) { say("FAILED to read manifest in " + dir + ": " + e.getMessage()); System.exit(4); }
        }
        List<ModLoader.Status> report = loader.loadAll(cands);
        int loaded = 0;
        for (ModLoader.Status s : report) { say("mod " + s.modId() + ": " + s.state() + (s.state() == ModLoader.State.LOADED ? "" : " (" + s.message() + ")")); if (s.state() == ModLoader.State.LOADED) loaded++; }
        say(loaded + " Nova mod(s) loaded");
        if (loaded < cands.size()) { say("aborting: not all mods could be loaded"); System.exit(5); }

        // Start LivePatchServer for hot reload
        LivePatchServer livePatchServer;
        try {
            livePatchServer = new LivePatchServer(host, 30_000, GameMain::say);
            SessionInfo session = livePatchServer.session();
            say("live reload server started on port " + session.port() + " (session: " + session.sessionId() + ")");
        } catch (IOException e) {
            say("failed to start live reload server: " + e);
            livePatchServer = null;
        }

        final LivePatchServer finalLivePatchServer = livePatchServer;

        AtomicBoolean stopped = new AtomicBoolean();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (stopped.compareAndSet(false, true)) {
                host.fire("game_stop");
                loader.shutdown();
                if (finalLivePatchServer != null) finalLivePatchServer.close();
                say("shutdown complete");
            }
        }, "nova-shutdown"));

        host.fire("game_start");
        say("handing over to " + realMain);
        try {
            Class.forName(realMain).getMethod("main", String[].class).invoke(null, (Object) args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            say("game main threw: " + e.getCause()); e.getCause().printStackTrace(); System.exit(1);
        } catch (ReflectiveOperationException e) {
            say("cannot start " + realMain + ": " + e + " (is the game jar on the classpath?)"); System.exit(6);
        }
        say("game main returned");
    }

    /** If the launcher process dies (even by SIGKILL), the game JVM exits instead of becoming an orphan. */
    private static void startParentWatchdog() {
        String pid = System.getProperty("nova.parentPid", "");
        if (pid.isEmpty() || pid.equals("0")) return;
        Optional<ProcessHandle> parent = ProcessHandle.of(Long.parseLong(pid));
        if (parent.isEmpty()) { say("parent process " + pid + " is already gone; exiting"); Runtime.getRuntime().halt(3); }
        Thread t = new Thread(() -> {
            while (true) {
                if (!parent.get().isAlive()) { System.out.println("[nova-bootstrap] launcher process died; terminating game JVM"); Runtime.getRuntime().halt(3); }
                try { Thread.sleep(500); } catch (InterruptedException e) { return; }
            }
        }, "nova-parent-watchdog");
        t.setDaemon(true); t.start();
    }
}
