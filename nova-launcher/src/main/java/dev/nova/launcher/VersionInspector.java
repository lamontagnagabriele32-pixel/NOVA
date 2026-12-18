package dev.nova.launcher;

import dev.nova.api.Json;
import java.util.*;
import java.util.regex.*;

/**
 * Checks a version JSON (the official one, ideally) against what Nova's launcher assumes. Each check is PASS or FAIL;
 * it never guesses: anything the launcher does not understand is reported, not ignored.
 */
public final class VersionInspector {
    public enum Status { PASS, FAIL }
    public record Check(Status status, String name, String detail) {}

    /** Placeholders LaunchPlan substitutes. Must stay in sync with LaunchPlan.build (asserted by a test). */
    public static final Set<String> SUPPLIED = Set.of("auth_player_name", "version_name", "game_directory", "assets_root", "assets_index_name",
            "auth_uuid", "auth_access_token", "clientid", "auth_xuid", "user_type", "version_type", "natives_directory", "launcher_name",
            "launcher_version", "classpath", "classpath_separator", "library_directory");
    private static final Set<String> KNOWN_RULE_KEYS = Set.of("action", "os", "features");
    private static final Set<String> KNOWN_OS_KEYS = Set.of("name", "arch", "version");
    private static final Pattern VAR = Pattern.compile("\\$\\{([a-zA-Z_]+)}");

    private VersionInspector() {}

    @SuppressWarnings("unchecked")
    public static List<Check> inspect(String json, Rules.Env env) {
        List<Check> out = new ArrayList<>();
        GameVersion v;
        try { v = GameVersion.parse(json, env); out.add(new Check(Status.PASS, "version JSON parses", "id=" + v.id() + " mainClass=" + v.mainClass())); }
        catch (GameVersion.VersionFormatException e) { out.add(new Check(Status.FAIL, "version JSON parses", e.getMessage())); return out; }

        out.add(new Check(v.javaMajor() == 17 ? Status.PASS : Status.FAIL, "javaVersion.majorVersion is 17", "found " + v.javaMajor()));
        out.add(new Check("net.minecraft.client.main.Main".equals(v.mainClass()) ? Status.PASS : Status.FAIL, "mainClass is net.minecraft.client.main.Main", v.mainClass()));

        Map<String, Object> root = (Map<String, Object>) Json.parse(json);
        // rule shapes anywhere in the document
        Set<String> badKeys = new TreeSet<>();
        collectRuleProblems(root, badKeys);
        out.add(new Check(badKeys.isEmpty() ? Status.PASS : Status.FAIL, "all rule keys are understood (action/os.name|arch|version/features)", badKeys.isEmpty() ? "ok" : "unsupported: " + badKeys));

        // placeholders in ACTIVE arguments (features off, current OS)
        Set<String> used = new TreeSet<>();
        for (List<Object> raw : List.of(v.jvmArgs(), v.gameArgs())) collectActivePlaceholders(raw, env, used);
        Set<String> missing = new TreeSet<>(used); missing.removeAll(SUPPLIED);
        out.add(new Check(missing.isEmpty() ? Status.PASS : Status.FAIL, "every active ${placeholder} is supplied by the launcher", missing.isEmpty() ? used.toString() : "NOT supplied: " + missing));

        // inactive (feature-guarded) placeholders, informational
        Set<String> all = new TreeSet<>();
        allPlaceholders(v.jvmArgs(), all); allPlaceholders(v.gameArgs(), all);
        all.removeAll(used); all.removeAll(SUPPLIED);
        out.add(new Check(Status.PASS, "feature-guarded placeholders (inactive: demo/custom resolution/quick play)", all.isEmpty() ? "none" : all.toString()));

        List<String> jvm = GameVersion.resolveArgs(v.jvmArgs(), env, Map.of("classpath", "CP", "natives_directory", "N", "launcher_name", "L", "launcher_version", "V"));
        out.add(new Check(jvm.contains("-cp") && jvm.contains("CP") ? Status.PASS : Status.FAIL, "JVM args contain '-cp ${classpath}'", jvm.toString()));
        out.add(new Check(jvm.stream().anyMatch(a -> a.startsWith("-Djava.library.path=")) ? Status.PASS : Status.FAIL, "JVM args set java.library.path to ${natives_directory}", ""));

        List<String> names = new ArrayList<>();
        for (GameVersion.Library l : v.libraries()) names.add(l.name());
        long lwjgl = names.stream().filter(n -> n.startsWith("org.lwjgl:")).count();
        List<String> natives = names.stream().filter(n -> n.contains(":natives-")).toList();
        out.add(new Check(lwjgl > 0 ? Status.PASS : Status.FAIL, "LWJGL libraries present for " + env.os() + "/" + env.arch(), lwjgl + " org.lwjgl artifacts"));
        out.add(new Check(!natives.isEmpty() ? Status.PASS : Status.FAIL, "LWJGL natives for this OS/arch are on the classpath (extraction by LWJGL is an ASSUMPTION)", natives.toString()));
        out.add(new Check(v.libraries().size() > 0 ? Status.PASS : Status.FAIL, "libraries after rule filtering", String.valueOf(v.libraries().size())));
        return out;
    }

    @SuppressWarnings("unchecked")
    private static void collectRuleProblems(Object o, Set<String> bad) {
        if (o instanceof Map) {
            Map<String, Object> m = (Map<String, Object>) o;
            Object rules = m.get("rules");
            if (rules instanceof List) for (Object r : (List<Object>) rules) if (r instanceof Map) {
                Map<String, Object> rm = (Map<String, Object>) r;
                for (String k : rm.keySet()) if (!KNOWN_RULE_KEYS.contains(k)) bad.add("rule." + k);
                if (rm.get("os") instanceof Map) for (String k : ((Map<String, Object>) rm.get("os")).keySet()) if (!KNOWN_OS_KEYS.contains(k)) bad.add("rule.os." + k);
            }
            for (Object c : m.values()) collectRuleProblems(c, bad);
        } else if (o instanceof List) for (Object c : (List<Object>) o) collectRuleProblems(c, bad);
    }

    @SuppressWarnings("unchecked")
    private static void collectActivePlaceholders(List<Object> raw, Rules.Env env, Set<String> into) {
        for (Object o : raw) {
            if (o instanceof String) { addVars((String) o, into); continue; }
            Map<String, Object> m = (Map<String, Object>) o;
            if (!Rules.allowed(m.get("rules"), env)) continue;
            Object val = m.get("value");
            if (val instanceof String) addVars((String) val, into); else for (Object x : (List<Object>) val) addVars((String) x, into);
        }
    }
    @SuppressWarnings("unchecked")
    private static void allPlaceholders(List<Object> raw, Set<String> into) {
        for (Object o : raw) {
            if (o instanceof String) { addVars((String) o, into); continue; }
            Object val = ((Map<String, Object>) o).get("value");
            if (val instanceof String) addVars((String) val, into); else for (Object x : (List<Object>) val) addVars((String) x, into);
        }
    }
    private static void addVars(String s, Set<String> into) { Matcher m = VAR.matcher(s); while (m.find()) into.add(m.group(1)); }
}
