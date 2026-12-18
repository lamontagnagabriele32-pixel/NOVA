package dev.nova.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/** Runs the game JVM, mirrors its output to the console and a log file, and guarantees it is stopped with us. */
public final class LaunchSupervisor {
    public record Result(int exitCode, boolean stoppedByRequest, boolean timedOut, long pid, List<String> lines) {}

    private LaunchSupervisor() {}

    /**
     * @param stopOn if a line matches, the game is asked to stop (SIGTERM -> shutdown hooks) after graceMs; null = never
     * @param maxSeconds hard time limit (0 = none)
     */
    public static Result run(List<String> command, Path logFile, Pattern stopOn, int maxSeconds, int graceMs) throws IOException, InterruptedException {
        return run(command, logFile, stopOn, maxSeconds, graceMs, true);
    }

    public static Result run(List<String> command, Path logFile, Pattern stopOn, int maxSeconds, int graceMs,
                             boolean captureLines) throws IOException, InterruptedException {
        Files.createDirectories(logFile.toAbsolutePath().getParent());
        ProcessBuilder pb = new ProcessBuilder(command).redirectErrorStream(true);
        Process p = pb.start();
        Thread killer = new Thread(() -> destroyTree(p, 2000), "nova-kill-on-exit");
        Runtime.getRuntime().addShutdownHook(killer);
        List<String> lines = Collections.synchronizedList(new ArrayList<>());
        AtomicBoolean stopRequested = new AtomicBoolean();
        Thread reader = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                BufferedWriter w = null;
                try { w = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8); }
                catch (IOException e) { System.err.println("[nova-launcher] Cannot open game log: " + e.getMessage()); }
                try {
                    String l;
                    while ((l = r.readLine()) != null) {
                        if (captureLines) lines.add(l);
                        if (w != null) {
                            try { w.write(l); w.newLine(); w.flush(); }
                            catch (IOException e) {
                                System.err.println("[nova-launcher] Cannot write game log: " + e.getMessage());
                                try { w.close(); } catch (IOException ignored) {}
                                w = null;
                            }
                        }
                        System.out.println(l); System.out.flush();
                        if (stopOn != null && stopOn.matcher(l).find() && stopRequested.compareAndSet(false, true)) {
                            Thread stop = new Thread(() -> {
                                try { Thread.sleep(graceMs); } catch (InterruptedException ignored) { return; }
                                if (!p.isAlive()) return;
                                System.out.println("[nova-launcher] stop requested by --stop-on; terminating game");
                                destroyTree(p, 10000);
                            }, "nova-stop");
                            stop.setDaemon(true);
                            stop.start();
                        }
                    }
                } finally { if (w != null) w.close(); }
            } catch (IOException e) { System.err.println("[nova-launcher] Cannot read game output: " + e.getMessage()); }
        }, "nova-log-reader");
        reader.start();
        try {
            boolean timedOut = false;
            if (maxSeconds > 0) {
                if (!p.waitFor(maxSeconds, TimeUnit.SECONDS)) { timedOut = true; System.out.println("[nova-launcher] time limit reached; terminating game"); destroyTree(p, 10000); }
            } else p.waitFor();
            reader.join(5000);
            return new Result(p.exitValue(), stopRequested.get(), timedOut, p.pid(), List.copyOf(lines));
        } finally {
            if (p.isAlive()) destroyTree(p, 2000);
            try { Runtime.getRuntime().removeShutdownHook(killer); } catch (IllegalStateException ignored) {}
        }
    }

    /** Graceful stop of the process and all descendants, then forced kill. Note: on Windows destroy() is already forceful. */
    static void destroyTree(Process p, long graceMs) {
        List<ProcessHandle> all = new ArrayList<>();
        p.descendants().forEach(all::add);
        all.add(p.toHandle());
        for (ProcessHandle h : all) h.destroy();
        long end = System.currentTimeMillis() + graceMs;
        while (System.currentTimeMillis() < end && all.stream().anyMatch(ProcessHandle::isAlive)) {
            try { Thread.sleep(50); } catch (InterruptedException e) { break; }
        }
        for (ProcessHandle h : all) if (h.isAlive()) h.destroyForcibly();
    }
}
