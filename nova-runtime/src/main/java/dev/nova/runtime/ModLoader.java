package dev.nova.runtime;

import dev.nova.api.EventBus;
import dev.nova.api.ModContext;
import dev.nova.api.ModManifest;
import dev.nova.api.ProgramHost;
import dev.nova.api.NovaProgram;
import dev.nova.api.ResourceManager;
import dev.nova.api.Version;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Resolves dependencies, loads mods in order, isolates failures, unloads in reverse order. */
public final class ModLoader {
    public static final Version NOVA_VERSION = new Version(0, 1, 0);

    public record Candidate(ModManifest manifest, Path root, Supplier<NovaModule> factory) {}
    public enum State { LOADED, FAILED, SKIPPED, UNLOADED }
    public record Status(String modId, State state, String message) {}

    private final ProgramHost host;
    private final Consumer<String> log;
    private final List<Loaded> loaded = new ArrayList<>();
    private record Loaded(ModContext ctx, NovaModule module) {}
    private final ResourceManager resourceManager = ResourceManagerImpl.getInstance();

    public ModLoader(ProgramHost host, Consumer<String> log) { this.host = host; this.log = log; }

    public List<Status> loadAll(List<Candidate> candidates) {
        List<Status> report = new ArrayList<>();
        Map<String, Candidate> byId = new HashMap<>();
        List<ModManifest> manifests = new ArrayList<>();
        for (Candidate c : candidates) { byId.put(c.manifest().id(), c); manifests.add(c.manifest()); }
        DependencyResolver.Resolution res = DependencyResolver.resolve(manifests, NOVA_VERSION);
        for (DependencyResolver.Problem p : res.problems()) {
            log.accept("[loader] " + p.code() + ": " + p.message());
            report.add(new Status(p.modId(), State.SKIPPED, p.code() + ": " + p.message()));
        }
        Set<String> failed = new HashSet<>();
        for (ModManifest m : res.order()) {
            Candidate c = byId.get(m.id());
            Optional<ModManifest.Dependency> bad = m.dependencies().stream().filter(d -> failed.contains(d.id())).findFirst();
            if (bad.isPresent()) {
                String msg = "skipped: dependency '" + bad.get().id() + "' failed to load";
                log.accept("[loader] " + m.id() + " " + msg);
                report.add(new Status(m.id(), State.SKIPPED, msg)); failed.add(m.id()); continue;
            }
            NovaProgram previous = host.program(m.id());
            ModContext ctx = new ModContext(m, host, c.root(), EventBus.getInstance(), resourceManager);
            try {
                resourceManager.registerMod(m.id(), c.root());
                NovaModule mod = c.factory().get();
                mod.onLoad(ctx);
                loaded.add(new Loaded(ctx, mod));
                log.accept("[loader] loaded " + m.id() + " " + m.version());
                report.add(new Status(m.id(), State.LOADED, "ok"));
            } catch (Throwable t) {
                failed.add(m.id());
                if (previous == null) host.uninstall(m.id());
                else host.install(previous);
                resourceManager.unregisterMod(m.id());
                log.accept("[loader] FAILED " + m.id() + ": " + t);
                report.add(new Status(m.id(), State.FAILED, String.valueOf(t)));
            }
        }
        return report;
    }

    /** Reverse load order. An exception in one onUnload does not prevent the others from running. */
    public List<Status> shutdown() {
        List<Status> report = new ArrayList<>();
        for (int i = loaded.size() - 1; i >= 0; i--) {
            Loaded l = loaded.get(i);
            String id = l.ctx().manifest().id();
            try { l.module().onUnload(l.ctx()); report.add(new Status(id, State.UNLOADED, "ok")); log.accept("[loader] unloaded " + id); }
            catch (Throwable t) { report.add(new Status(id, State.FAILED, "unload failed: " + t)); log.accept("[loader] unload FAILED " + id + ": " + t); }
            host.uninstall(id);
            resourceManager.unregisterMod(id);
        }
        loaded.clear();
        return report;
    }

    /** Factory for JVM entrypoints declared in the manifest ('entrypoint': fully-qualified class with a public no-arg constructor). */
    public static Supplier<NovaModule> reflectiveFactory(ClassLoader cl, String className) {
        return () -> {
            try { return (NovaModule) cl.loadClass(className).getDeclaredConstructor().newInstance(); }
            catch (ReflectiveOperationException | ClassCastException e) { throw new IllegalStateException("cannot create entrypoint " + className + ": " + e, e); }
        };
    }
}
