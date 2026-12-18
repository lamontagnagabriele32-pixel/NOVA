package dev.nova.devtools;

import java.nio.file.*;

/**
 * Shared utilities for finding Nova build artifacts.
 * Avoids duplication across NovaCli, LaunchCommand, and IntegrationTests.
 */
public final class NovaUtils {
    private NovaUtils() {}

    static Path novaRoot() {
        return Paths.get(System.getProperty("nova.root", System.getProperty("user.dir"))).toAbsolutePath().normalize();
    }

    /**
     * Finds the nova-adapter.jar in common build output locations.
     * @return absolute path to the JAR, or null if not found
     */
    public static String findNovaAdapterJar() {
        // Strategy 1: Gradle build/jars relative to working directory
        Path buildJars = novaRoot().resolve("build/jars");
        if (!Boolean.getBoolean("nova.cli.staged") && Files.isDirectory(buildJars)) {
            Path jar = buildJars.resolve("nova-adapter.jar");
            if (Files.isRegularFile(jar)) {
                return jar.toAbsolutePath().toString();
            }
        }

        // Strategy 2: Scan current JVM classpath for nova-adapter
        for (String s : System.getProperty("java.class.path").split(java.io.File.pathSeparator)) {
            Path p = Paths.get(s);
            String last = p.getFileName() == null ? "" : p.getFileName().toString();
            if (last.startsWith("nova-adapter") && Files.isRegularFile(p) && last.endsWith(".jar")) {
                return p.toAbsolutePath().toString();
            }
        }

        return null;
    }
}
