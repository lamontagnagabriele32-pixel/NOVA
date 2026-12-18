package dev.nova.launcher;

import java.util.*;
import java.util.regex.Pattern;

/** Evaluates Mojang's "rules" arrays (os / arch / version / features). Default is DISALLOW when rules exist. */
public final class Rules {
    public record Env(String os, String arch, String osVersion, Map<String, Boolean> features) {
        public static Env current() {
            String n = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            String os = n.contains("win") ? "windows" : (n.contains("mac") || n.contains("darwin")) ? "osx" : "linux";
            return new Env(os, System.getProperty("os.arch", ""), System.getProperty("os.version", ""), Map.of());
        }
        public Env withOs(String os, String arch) { return new Env(os, arch, osVersion, features); }
    }

    private Rules() {}

    @SuppressWarnings("unchecked")
    public static boolean allowed(Object rules, Env env) {
        if (rules == null) return true;
        List<Object> list = (List<Object>) rules;
        if (list.isEmpty()) return true;
        boolean result = false;
        for (Object o : list) {
            Map<String, Object> r = (Map<String, Object>) o;
            if (matches(r, env)) result = "allow".equals(r.get("action"));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static boolean matches(Map<String, Object> r, Env env) {
        Object os = r.get("os");
        if (os != null) {
            Map<String, Object> m = (Map<String, Object>) os;
            if (m.get("name") != null && !m.get("name").equals(env.os())) return false;
            if (m.get("arch") != null && !Pattern.compile((String) m.get("arch")).matcher(env.arch()).find()) return false;
            if (m.get("version") != null && !Pattern.compile((String) m.get("version")).matcher(env.osVersion()).find()) return false;
        }
        Object feats = r.get("features");
        if (feats != null)
            for (Map.Entry<String, Object> e : ((Map<String, Object>) feats).entrySet())
                if (!Boolean.valueOf(String.valueOf(e.getValue())).equals(env.features().getOrDefault(e.getKey(), false))) return false;
        return true;
    }
}
