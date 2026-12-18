package dev.nova.devtools;

import dev.nova.api.*;
import dev.nova.runtime.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * A headless development host: a simulated game loop (NOT Minecraft) that loads Nova mods through the real
 * ModLoader / ProgramHost / LivePatchServer. It exists so the compile -> load -> live-reload pipeline can be
 * verified without a game. A Minecraft adapter would call the same hooks (safePoint, fire) from the real tick.
 *
 * Usage: DevHost [--tick-ms N] [--ticks N] [--auto-join] <projectDir>...
 * stdin commands: join NAME | leave NAME | cmd MODID COMMAND | quit
 */
public final class DevHost {
    static final class FakePlayer implements NovaPlayer {
        private final String name; private double health = 10;
        FakePlayer(String n) { name = n; }
        public String name() { return name; }
        public double health() { return health; }
        public void sendMessage(String m) { System.out.println("[CHAT -> " + name + "] " + m); }
        public void heal(double a) { health = Math.min(20, health + a); System.out.println("[HOST] " + name + " health now " + health); }
    }

    public static void main(String[] args) throws Exception { System.exit(run(args)); }

    static int run(String[] args) throws Exception {
        int tickMs = 100, maxTicks = Integer.MAX_VALUE; boolean autoJoin = false;
        List<Path> dirs = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--tick-ms" -> tickMs = Integer.parseInt(args[++i]);
                case "--ticks" -> maxTicks = Integer.parseInt(args[++i]);
                case "--auto-join" -> autoJoin = true;
                default -> dirs.add(Paths.get(args[i]));
            }
        }
        if (dirs.isEmpty()) { System.err.println("usage: DevHost [--tick-ms N] [--ticks N] [--auto-join] <projectDir>..."); return 64; }

        ProgramHost host = new ProgramHost(DevHost::out);
        List<ModLoader.Candidate> cands = new ArrayList<>();
        Project first = null;
        for (Path d : dirs) {
            try {
                Project p = Project.open(d);
                if (first == null) first = p;
                cands.add(new ModLoader.Candidate(p.manifest(), d, NovaScriptModule::new));
            } catch (Project.ProjectException e) { out("[host] " + e.getMessage()); return 2; }
        }
        ModLoader loader = new ModLoader(host, DevHost::out);
        List<ModLoader.Status> report = loader.loadAll(cands);
        boolean anyFailed = report.stream().anyMatch(s -> s.state() != ModLoader.State.LOADED);
        for (NovaProgram p : host.programs()) for (String d : p.declarations()) out("[host] registry " + d);

        LivePatchServer server = new LivePatchServer(host, 5000, DevHost::out);
        server.session().write(first.sessionFile());
        out("[host] ready pid=" + ProcessHandle.current().pid() + " port=" + server.session().port() + " session=" + server.session().sessionId());

        BlockingQueue<String> cmds = new LinkedBlockingQueue<>();
        Thread in = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(System.in))) { String l; while ((l = r.readLine()) != null) cmds.add(l.trim()); }
            catch (IOException ignored) {}
        }, "stdin"); in.setDaemon(true); in.start();

        Project sessionOwner = first;
        Thread cleanup = new Thread(() -> {
            server.close();
            host.fire("game_stop");
            try { Files.deleteIfExists(sessionOwner.sessionFile()); } catch (IOException ignored) {}
            loader.shutdown();
        }, "nova-devhost-cleanup");
        Runtime.getRuntime().addShutdownHook(cleanup);
        try {
            host.fire("game_start");
            Map<String, FakePlayer> players = new HashMap<>();
            for (int tick = 1; tick <= maxTicks; tick++) {
                host.safePoint(); // live patches are applied here, between ticks
                host.fire("tick", tick);
                if (autoJoin && tick == 3) { FakePlayer p = new FakePlayer("Steve"); players.put("Steve", p); host.fire("player_join", p); }
                String c;
                while ((c = cmds.poll()) != null) {
                    String[] w = c.split("\\s+");
                    switch (w[0]) {
                        case "join" -> { FakePlayer p = new FakePlayer(w.length > 1 ? w[1] : "Steve"); players.put(p.name(), p); host.fire("player_join", p); }
                        case "leave" -> { FakePlayer p = players.remove(w.length > 1 ? w[1] : "Steve"); if (p != null) host.fire("player_leave", p); }
                        case "cmd" -> {
                            FakePlayer p = players.values().stream().findFirst().orElse(null);
                            if (w.length < 3 || p == null) out("[host] usage: cmd MODID COMMAND (needs a joined player)");
                            else if (!host.runCommand(w[1], w[2], p)) out("[host] unknown command " + w[2]);
                        }
                        case "quit" -> { out("[host] quitting"); return anyFailed ? 3 : 0; }
                        default -> out("[host] unknown input: " + c);
                    }
                }
                Thread.sleep(tickMs);
            }
            out("[host] finished " + maxTicks + " ticks");
            return anyFailed ? 3 : 0;
        } finally {
            try { if (Runtime.getRuntime().removeShutdownHook(cleanup)) cleanup.run(); }
            catch (IllegalStateException ignored) { /* JVM shutdown owns cleanup. */ }
        }
    }

    static synchronized void out(String s) { System.out.println(s); System.out.flush(); }
}
