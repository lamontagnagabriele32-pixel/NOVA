package dev.nova.api;

import dev.nova.protocol.PatchRequest;
import dev.nova.protocol.PatchResult;
import dev.nova.protocol.PatchStatus;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Holds the currently active program of each mod, dispatches events to it, and applies live patches
 * at a safe point (the host calls {@link #safePoint()} once per tick, from the game thread).
 * The previous working program stays active whenever a patch is rejected or fails.
 */
public final class ProgramHost {
    private static final Pattern CLASS_NAME = Pattern.compile("nova_gen\\.[A-Za-z0-9_$]+");
    private static final int PENDING = 0, APPLYING = 1, CANCELLED = 2;

    private final Map<String, NovaProgram> programs = new ConcurrentHashMap<>();
    private final Queue<Pending> queue = new ConcurrentLinkedQueue<>();
    private final Consumer<String> log;

    public final class Pending {
        final PatchRequest request;
        final CompletableFuture<PatchResult> result = new CompletableFuture<>();
        final AtomicInteger state = new AtomicInteger(PENDING);
        Pending(PatchRequest r) { request = r; }
        public CompletableFuture<PatchResult> future() { return result; }
        /** Succeeds only if the host has not started applying; guarantees a timed-out patch is never applied later. */
        public boolean cancel() {
            if (state.compareAndSet(PENDING, CANCELLED)) { result.complete(new PatchResult(PatchStatus.NOT_APPLIED, "cancelled before the host reached a safe point")); return true; }
            return false;
        }
    }

    public ProgramHost(Consumer<String> log) { this.log = log; }

    public void install(NovaProgram p) { programs.put(p.modId(), p); }
    public void uninstall(String modId) { programs.remove(modId); }
    public NovaProgram program(String modId) { return programs.get(modId); }
    public Collection<NovaProgram> programs() { return programs.values(); }

    /** Fire an event; a failing handler is logged and does not crash the host. */
    public void fire(String event, Object... args) {
        for (NovaProgram p : programs.values()) {
            if (!p.events().contains(event)) continue;
            try { p.dispatch(event, args); }
            catch (Throwable t) { log.accept("[host] handler '" + event + "' of mod '" + p.modId() + "' failed: " + t); }
        }
    }

    public boolean runCommand(String modId, String command, NovaPlayer player) {
        NovaProgram p = programs.get(modId);
        if (p == null) return false;
        try { return p.runCommand(command, player); }
        catch (Throwable t) { log.accept("[host] command '" + command + "' of mod '" + modId + "' failed: " + t); return true; }
    }

    public Pending submitPatch(PatchRequest r) { Pending p = new Pending(r); queue.add(p); return p; }

    /** Must be called from the game thread at a point where swapping handlers is safe (between ticks). */
    public void safePoint() {
        Pending p;
        while ((p = queue.poll()) != null) {
            if (!p.state.compareAndSet(PENDING, APPLYING)) continue; // cancelled
            PatchResult r;
            try { r = apply(p.request); }
            catch (Throwable t) { r = new PatchResult(PatchStatus.REJECTED, "unexpected failure, previous version kept: " + t); }
            log.accept("[reload] " + p.request.modId() + " -> " + r.status() + ": " + r.message());
            p.result.complete(r);
        }
    }

    private PatchResult apply(PatchRequest req) {
        NovaProgram current = programs.get(req.modId());
        if (current == null) return new PatchResult(PatchStatus.REJECTED, "mod '" + req.modId() + "' is not loaded");
        if (req.classes().isEmpty()) return new PatchResult(PatchStatus.REJECTED, "patch contains no classes");
        for (String n : req.classes().keySet())
            if (!CLASS_NAME.matcher(n).matches()) return new PatchResult(PatchStatus.REJECTED, "illegal class name in patch: " + n);
        NovaProgram next;
        try {
            Map<String, byte[]> classes = req.classes();
            ClassLoader cl = new ClassLoader(NovaProgram.class.getClassLoader()) {
                @Override protected Class<?> findClass(String n) throws ClassNotFoundException {
                    byte[] b = classes.get(n);
                    if (b == null) throw new ClassNotFoundException(n);
                    return defineClass(n, b, 0, b.length);
                }
            };
            NovaProgram found = null;
            for (String n : classes.keySet()) {
                Class<?> c = cl.loadClass(n);
                if (NovaProgram.class.isAssignableFrom(c)) {
                    if (found != null) return new PatchResult(PatchStatus.REJECTED, "patch defines more than one NovaProgram");
                    found = (NovaProgram) c.getDeclaredConstructor().newInstance(); // links + verifies bytecode
                }
            }
            if (found == null) return new PatchResult(PatchStatus.REJECTED, "patch contains no NovaProgram implementation");
            next = found;
        } catch (Throwable t) {
            return new PatchResult(PatchStatus.REJECTED, "class could not be loaded/verified: " + t);
        }
        if (!next.modId().equals(req.modId())) return new PatchResult(PatchStatus.REJECTED, "patch is for mod '" + next.modId() + "', not '" + req.modId() + "'");
        if (!next.structuralSignature().equals(req.signature())) return new PatchResult(PatchStatus.REJECTED, "declared signature does not match the program (corrupt patch)");
        if (!next.structuralSignature().equals(current.structuralSignature()))
            return new PatchResult(PatchStatus.RESTART_REQUIRED, "mod metadata, items or blocks changed; these are registered at startup, restart the client to apply them");
        if (!programs.replace(req.modId(), current, next))
            return new PatchResult(PatchStatus.REJECTED, "the active program changed during reload");
        return new PatchResult(PatchStatus.APPLIED, "functions, handlers and commands updated");
    }
}
