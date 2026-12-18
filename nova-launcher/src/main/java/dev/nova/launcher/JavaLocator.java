package dev.nova.launcher;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;
import java.util.stream.Stream;

/** Finds a Java executable of a required major version. Minecraft 1.20.1 requires Java 17+. */
public final class JavaLocator {
    public record Install(Path java, int major, String versionText) {}
    private static final Pattern VER = Pattern.compile("version \"([^\"]+)\"");

    private JavaLocator() {}

    /** "17.0.9" -> 17, "1.8.0_392" -> 8, "21" -> 21, "21.0.10" -> 21, "25.0.2" -> 25. */
    public static int parseMajor(String version) {
        String[] p = version.split("[._+-]");
        int first = Integer.parseInt(p[0]);
        if (first == 1 && p.length > 1) return Integer.parseInt(p[1]);
        return first;
    }

    /** Checks if a Java major version is compatible (17 or higher). */
    public static boolean isCompatible(int major) {
        return major >= 17;
    }

    public static Optional<Install> probe(Path javaExe) {
        try {
            Process pr = new ProcessBuilder(javaExe.toString(), "-version").redirectErrorStream(true).start();
            String out = new String(pr.getInputStream().readAllBytes());
            if (!pr.waitFor(15, TimeUnit.SECONDS)) { pr.destroyForcibly(); return Optional.empty(); }
            Matcher m = VER.matcher(out);
            if (!m.find()) return Optional.empty();
            return Optional.of(new Install(javaExe, parseMajor(m.group(1)), m.group(1)));
        } catch (IOException | InterruptedException | NumberFormatException e) { return Optional.empty(); }
    }

    /** Candidate java executables in priority order. */
    public static List<Path> candidates(String explicit) {
        List<Path> c = new ArrayList<>();
        String exe = System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
        if (explicit != null) c.add(Paths.get(explicit));
        for (String env : new String[]{"NOVA_JAVA_HOME", "JAVA_HOME"}) {
            String v = System.getenv(env);
            if (v != null && !v.isEmpty()) c.add(Paths.get(v, "bin", exe));
        }
        c.add(Paths.get(System.getProperty("java.home"), "bin", exe));
        String path = System.getenv("PATH");
        if (path != null) for (String d : path.split(java.io.File.pathSeparator)) if (!d.isEmpty()) c.add(Paths.get(d, exe));
        for (String root : new String[]{"/usr/lib/jvm", "C:\\Program Files\\Eclipse Adoptium", "C:\\Program Files\\Java", "C:\\Program Files\\Microsoft", "C:\\Program Files\\Amazon Corretto"}) {
            Path r = Paths.get(root);
            if (Files.isDirectory(r)) try (Stream<Path> s = Files.list(r)) { s.sorted().forEach(d -> c.add(d.resolve("bin").resolve(exe))); } catch (IOException ignored) {}
        }
        return c;
    }

    /** Finds an installation with exactly the required major version. */
    public static Optional<Install> find(int requiredMajor, String explicit) {
        Set<Path> seen = new LinkedHashSet<>();

        for (Path p : candidates(explicit)) {
            if (!Files.isRegularFile(p) || !seen.add(p.toAbsolutePath().normalize())) continue;
            Optional<Install> i = probe(p);
            if (i.isPresent() && i.get().major() == requiredMajor) {
                return i; // Exact match only
            }
        }
        return Optional.empty();
    }

    public record Resolution(Optional<Install> install, String error, int requiredMajor, int foundMajor) {}

    /**
     * Resolves the Java to use. If {@code explicit} is given, ONLY that executable is considered: if it does not exist, cannot be
     * run, or is not compatible (>= required major), resolution fails with a clear message.
     * For auto-detection, finds the best compatible version (prefers exact match, then lowest higher version).
     */
    public static Resolution resolve(int requiredMajor, String explicit) {
        if (explicit != null) {
            Path p = Paths.get(explicit);
            if (!Files.isRegularFile(p)) return new Resolution(Optional.empty(), "the Java executable given with --java does not exist: " + p, requiredMajor, -1);
            Optional<Install> i = probe(p);
            if (i.isEmpty()) return new Resolution(Optional.empty(), "cannot run '" + p + " -version' or its output was not understood", requiredMajor, -1);
            if (i.get().major() < requiredMajor)
                return new Resolution(Optional.empty(), "'" + p + "' is Java " + i.get().versionText() + " (major " + i.get().major() + "), Java " + requiredMajor + "+ is required; not substituting another Java", requiredMajor, i.get().major());
            return new Resolution(i, null, requiredMajor, i.get().major());
        }
        // Auto-detection: prefer exact match, then lowest compatible higher version
        Optional<Install> exact = find(requiredMajor, null);
        if (exact.isPresent()) {
            return new Resolution(exact, null, requiredMajor, exact.get().major());
        }
        // Find lowest compatible higher version
        List<Install> all = findAll(null);
        Install higherMatch = null;
        for (Install inst : all) {
            if (inst.major() > requiredMajor && isCompatible(inst.major())) {
                if (higherMatch == null || inst.major() < higherMatch.major()) {
                    higherMatch = inst;
                }
            }
        }
        if (higherMatch != null) {
            return new Resolution(Optional.of(higherMatch), null, requiredMajor, higherMatch.major());
        }
        // Provide detailed diagnostics
        StringBuilder diag = new StringBuilder("no compatible Java " + requiredMajor + "+ found");
        if (!all.isEmpty()) {
            diag.append(". Found: ");
            for (int i = 0; i < all.size(); i++) {
                if (i > 0) diag.append(", ");
                diag.append(all.get(i).versionText()).append(" (major ").append(all.get(i).major()).append(")");
            }
        }
        diag.append(" (searched: NOVA_JAVA_HOME, JAVA_HOME, PATH, common install directories)");
        return new Resolution(Optional.empty(), diag.toString(), requiredMajor, -1);
    }

    /** All distinct installations found (for diagnostics). */
    public static List<Install> findAll(String explicit) {
        List<Install> out = new ArrayList<>();
        Set<Path> seen = new LinkedHashSet<>();
        for (Path p : candidates(explicit)) if (Files.isRegularFile(p) && seen.add(p.toAbsolutePath().normalize())) probe(p).ifPresent(out::add);
        return out;
    }
}
