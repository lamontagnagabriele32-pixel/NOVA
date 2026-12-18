package dev.nova.runtime;

import dev.nova.api.ModManifest;
import dev.nova.api.Version;
import dev.nova.api.VersionRange;
import java.util.*;

/** Orders mods so dependencies load first; rejects mods with missing/incompatible/cyclic dependencies. */
public final class DependencyResolver {
    public record Problem(String code, String modId, String message) {}
    public record Resolution(List<ModManifest> order, List<Problem> problems) { public boolean ok() { return problems.isEmpty(); } }

    private DependencyResolver() {}

    public static Resolution resolve(Collection<ModManifest> mods, Version novaRuntime) {
        List<Problem> problems = new ArrayList<>();
        Map<String, List<ModManifest>> byId = new TreeMap<>();
        for (ModManifest m : mods) byId.computeIfAbsent(m.id(), k -> new ArrayList<>()).add(m);

        Set<String> rejected = new TreeSet<>();
        Map<String, ModManifest> ok = new TreeMap<>();
        for (Map.Entry<String, List<ModManifest>> e : byId.entrySet()) {
            if (e.getValue().size() > 1) {
                problems.add(new Problem("RES001", e.getKey(), "duplicate mod id '" + e.getKey() + "' (" + e.getValue().size() + " copies); all copies rejected"));
                rejected.add(e.getKey());
            } else ok.put(e.getKey(), e.getValue().get(0));
        }
        for (ModManifest m : new ArrayList<>(ok.values())) {
            if (!m.novaVersion().contains(novaRuntime)) {
                problems.add(new Problem("RES002", m.id(), "mod '" + m.id() + "' requires Nova " + m.novaVersion() + " but the runtime is " + novaRuntime));
                rejected.add(m.id()); ok.remove(m.id()); continue;
            }
            for (ModManifest.Dependency d : m.dependencies()) {
                ModManifest dm = ok.get(d.id());
                if (dm == null && !byId.containsKey(d.id())) {
                    problems.add(new Problem("RES003", m.id(), "mod '" + m.id() + "' requires missing mod '" + d.id() + "' " + d.range()));
                    rejected.add(m.id()); ok.remove(m.id()); break;
                } else if (dm != null && !d.range().contains(dm.version())) {
                    problems.add(new Problem("RES004", m.id(), "mod '" + m.id() + "' requires '" + d.id() + "' " + d.range() + " but version " + dm.version() + " is present"));
                    rejected.add(m.id()); ok.remove(m.id()); break;
                }
            }
        }
        // Visit each rejected dependency's incoming edges once.
        Map<String, List<String>> dependentsById = new HashMap<>();
        for (ModManifest m : ok.values()) {
            for (ModManifest.Dependency d : m.dependencies())
                dependentsById.computeIfAbsent(d.id(), ignored -> new ArrayList<>()).add(m.id());
        }
        Deque<String> pending = new ArrayDeque<>(rejected);
        while (!pending.isEmpty()) {
            String dependency = pending.removeFirst();
            for (String dependent : dependentsById.getOrDefault(dependency, List.of())) {
                if (ok.remove(dependent) == null) continue;
                problems.add(new Problem("RES006", dependent, "mod '" + dependent
                        + "' skipped: dependency '" + dependency + "' cannot be loaded"));
                pending.addLast(dependent);
            }
        }
        // Kahn's algorithm, deterministic (alphabetical among ready mods)
        Map<String, Integer> indeg = new TreeMap<>();
        Map<String, List<String>> dependents = new HashMap<>();
        for (ModManifest m : ok.values()) {
            indeg.put(m.id(), m.dependencies().size());
            for (ModManifest.Dependency d : m.dependencies()) dependents.computeIfAbsent(d.id(), k -> new ArrayList<>()).add(m.id());
        }
        TreeSet<String> ready = new TreeSet<>();
        for (Map.Entry<String, Integer> e : indeg.entrySet()) if (e.getValue() == 0) ready.add(e.getKey());
        List<ModManifest> order = new ArrayList<>();
        while (!ready.isEmpty()) {
            String id = ready.pollFirst();
            order.add(ok.get(id));
            for (String dep : dependents.getOrDefault(id, List.of()))
                if (indeg.merge(dep, -1, Integer::sum) == 0) ready.add(dep);
        }
        if (order.size() < ok.size()) {
            Set<String> placed = new HashSet<>();
            for (ModManifest m : order) placed.add(m.id());
            Set<String> stuck = new TreeSet<>(ok.keySet()); stuck.removeAll(placed);
            List<String> cycle = findCycle(stuck, ok);
            problems.add(new Problem("RES005", cycle.get(0), "circular dependency: " + String.join(" -> ", cycle)));
            for (String s : stuck) if (!cycle.contains(s)) problems.add(new Problem("RES006", s, "mod '" + s + "' skipped: it depends on a mod in a dependency cycle"));
        }
        return new Resolution(List.copyOf(order), List.copyOf(problems));
    }

    private static List<String> findCycle(Set<String> stuck, Map<String, ModManifest> mods) {
        for (String start : stuck) {
            List<String> path = new ArrayList<>();
            Set<String> onPath = new HashSet<>();
            String cur = start;
            while (cur != null && onPath.add(cur)) {
                path.add(cur);
                String next = null;
                for (ModManifest.Dependency d : mods.get(cur).dependencies()) if (stuck.contains(d.id())) { next = d.id(); break; }
                cur = next;
            }
            if (cur != null) { List<String> c = new ArrayList<>(path.subList(path.indexOf(cur), path.size())); c.add(cur); return c; }
        }
        return new ArrayList<>(stuck);
    }
}
