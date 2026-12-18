package dev.nova.api;

import java.util.*;
import java.util.regex.Pattern;

/** nova.mod.json. Validated strictly: unknown/invalid fields are errors, not silently ignored. */
public record ModManifest(String id, Version version, VersionRange novaVersion, String main, String entrypoint, List<Dependency> dependencies) {
    public record Dependency(String id, VersionRange range) {}
    public static final class ManifestException extends Exception { public ManifestException(String m) { super(m); } }
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,63}");
    private static final Set<String> KEYS = Set.of("id", "version", "novaVersion", "main", "entrypoint", "dependencies");

    @SuppressWarnings("unchecked")
    public static ModManifest parse(String json) throws ManifestException {
        Object root;
        try { root = Json.parse(json); } catch (Json.JsonException e) { throw new ManifestException("invalid JSON: " + e.getMessage()); }
        if (!(root instanceof Map)) throw new ManifestException("manifest must be a JSON object");
        Map<String, Object> m = (Map<String, Object>) root;
        for (String k : m.keySet()) if (!KEYS.contains(k)) throw new ManifestException("unknown field '" + k + "' (allowed: " + new TreeSet<>(KEYS) + ")");
        String id = str(m, "id", true);
        if (!ID.matcher(id).matches()) throw new ManifestException("invalid id '" + id + "': use 2-64 chars, lowercase letters, digits and '_'");
        try {
            Version v = Version.parse(str(m, "version", true));
            VersionRange nv = VersionRange.parse(str(m, "novaVersion", true));
            String main = str(m, "main", false), ep = str(m, "entrypoint", false);
            if (main == null && ep == null) throw new ManifestException("one of 'main' (a .nova file) or 'entrypoint' (a JVM class) is required");
            List<Dependency> deps = new ArrayList<>();
            Object d = m.get("dependencies");
            if (d != null) {
                if (!(d instanceof List)) throw new ManifestException("'dependencies' must be an array");
                for (Object o : (List<Object>) d) {
                    if (!(o instanceof Map)) throw new ManifestException("each dependency must be an object like {\"id\": \"x\", \"version\": \"^1.0.0\"}");
                    Map<String, Object> dm = (Map<String, Object>) o;
                    String did = str(dm, "id", true);
                    String dv = dm.get("version") == null ? "*" : str(dm, "version", true);
                    deps.add(new Dependency(did, VersionRange.parse(dv)));
                }
            }
            return new ModManifest(id, v, nv, main, ep, List.copyOf(deps));
        } catch (IllegalArgumentException e) { throw new ManifestException(e.getMessage()); }
    }

    private static String str(Map<String, Object> m, String k, boolean required) throws ManifestException {
        Object v = m.get(k);
        if (v == null) { if (required) throw new ManifestException("missing required field '" + k + "'"); return null; }
        if (!(v instanceof String)) throw new ManifestException("field '" + k + "' must be a string");
        return (String) v;
    }
}