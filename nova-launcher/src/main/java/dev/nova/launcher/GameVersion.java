package dev.nova.launcher;

import dev.nova.api.Json;
import java.util.*;
import java.util.regex.*;

/** Parsed Mojang version JSON (the modern "arguments" format used by 1.13+, including 1.20.1). */
public record GameVersion(String id, String type, String mainClass, int javaMajor, Artifact client,
                          String assetIndexId, Artifact assetIndex, List<Library> libraries,
                          List<Object> jvmArgs, List<Object> gameArgs) {

    public record Artifact(String path, String sha1, long size, String url) {}
    public record Library(String name, Artifact artifact) {}
    public static final class VersionFormatException extends Exception { public VersionFormatException(String m) { super(m); } }

    @SuppressWarnings("unchecked")
    public static GameVersion parse(String json, Rules.Env env) throws VersionFormatException {
        Object root;
        try { root = Json.parse(json); } catch (Json.JsonException e) { throw new VersionFormatException("invalid JSON: " + e.getMessage()); }
        if (!(root instanceof Map)) throw new VersionFormatException("version JSON must be an object");
        Map<String, Object> m = (Map<String, Object>) root;
        if (m.containsKey("minecraftArguments") && !m.containsKey("arguments"))
            throw new VersionFormatException("legacy 'minecraftArguments' format (Minecraft < 1.13) is not supported");
        String id = str(m, "id"), mainClass = str(m, "mainClass");
        Map<String, Object> args = obj(m, "arguments");
        Map<String, Object> jv = (Map<String, Object>) m.get("javaVersion");
        int java = jv == null ? 8 : ((Number) jv.get("majorVersion")).intValue();
        Map<String, Object> downloads = obj(m, "downloads");
        Artifact client = artifact((Map<String, Object>) downloads.get("client"), null);
        if (client == null) throw new VersionFormatException("missing downloads.client");
        Map<String, Object> ai = obj(m, "assetIndex");
        Artifact aiArt = artifact(ai, "indexes/" + str(ai, "id") + ".json");
        List<Library> libs = new ArrayList<>();
        Object libList = m.get("libraries");
        if (!(libList instanceof List)) throw new VersionFormatException("missing 'libraries'");
        for (Object o : (List<Object>) libList) {
            Map<String, Object> lm = (Map<String, Object>) o;
            if (!Rules.allowed(lm.get("rules"), env)) continue;
            Map<String, Object> dl = (Map<String, Object>) lm.get("downloads");
            if (dl == null || dl.get("artifact") == null) continue; // old-style natives classifiers are not used by 1.20.1
            libs.add(new Library(str(lm, "name"), artifact((Map<String, Object>) dl.get("artifact"), null)));
        }
        return new GameVersion(id, String.valueOf(m.getOrDefault("type", "release")), mainClass, java, client,
                str(ai, "id"), aiArt, List.copyOf(libs),
                (List<Object>) args.getOrDefault("jvm", List.of()), (List<Object>) args.getOrDefault("game", List.of()));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> obj(Map<String, Object> m, String k) throws VersionFormatException {
        Object v = m.get(k);
        if (!(v instanceof Map)) throw new VersionFormatException("missing object '" + k + "'");
        return (Map<String, Object>) v;
    }
    private static String str(Map<String, Object> m, String k) throws VersionFormatException {
        Object v = m.get(k);
        if (!(v instanceof String)) throw new VersionFormatException("missing string '" + k + "'");
        return (String) v;
    }
    private static Artifact artifact(Map<String, Object> a, String defaultPath) throws VersionFormatException {
        if (a == null) return null;
        String path = a.get("path") instanceof String ? (String) a.get("path") : defaultPath;
        String url = str(a, "url"), sha1 = str(a, "sha1");
        if (!sha1.matches("[0-9a-f]{40}")) throw new VersionFormatException("bad sha1 for " + url);
        long size = a.get("size") instanceof Number ? ((Number) a.get("size")).longValue() : -1;
        return new Artifact(path, sha1, size, url);
    }

    private static final Pattern VAR = Pattern.compile("\\$\\{([a-zA-Z_]+)}");

    /** Resolves a raw argument list (strings and rule-guarded entries) and substitutes ${placeholders}. Unknown placeholder = error. */
    @SuppressWarnings("unchecked")
    public static List<String> resolveArgs(List<Object> raw, Rules.Env env, Map<String, String> vars) {
        List<String> out = new ArrayList<>();
        for (Object o : raw) {
            if (o instanceof String) { out.add(subst((String) o, vars)); continue; }
            Map<String, Object> m = (Map<String, Object>) o;
            if (!Rules.allowed(m.get("rules"), env)) continue;
            Object v = m.get("value");
            if (v instanceof String) out.add(subst((String) v, vars));
            else for (Object x : (List<Object>) v) out.add(subst((String) x, vars));
        }
        return out;
    }

    static String subst(String s, Map<String, String> vars) {
        Matcher m = VAR.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String val = vars.get(m.group(1));
            if (val == null) throw new IllegalArgumentException("unknown launch placeholder ${" + m.group(1) + "} in '" + s + "'");
            m.appendReplacement(sb, Matcher.quoteReplacement(val));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
