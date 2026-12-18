package dev.nova.compiler;

import dev.nova.api.NovaProgram;
import javax.tools.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.*;

/** Thin wrapper over javax.tools used as the backend's JVM code generator. */
final class InMemoryCompiler {
    record Result(boolean ok, Map<String, byte[]> classes, String messages) {}

    static Result compile(String className, String source) {
        JavaCompiler jc = ToolProvider.getSystemJavaCompiler();
        if (jc == null) throw new IllegalStateException("No Java compiler available: run Nova on a JDK, or a JRE that includes the jdk.compiler module.");
        DiagnosticCollector<JavaFileObject> dc = new DiagnosticCollector<>();
        Map<String, ByteArrayOutputStream> out = new LinkedHashMap<>();
        try (StandardJavaFileManager std = jc.getStandardFileManager(dc, null, StandardCharsets.UTF_8)) {
            JavaFileManager fm = new ForwardingJavaFileManager<>(std) {
                @Override public JavaFileObject getJavaFileForOutput(Location l, String name, JavaFileObject.Kind k, FileObject sib) {
                    return new SimpleJavaFileObject(URI.create("mem:///" + name.replace('.', '/') + k.extension), k) {
                        @Override public OutputStream openOutputStream() {
                            ByteArrayOutputStream bo = new ByteArrayOutputStream();
                            out.put(name, bo);
                            return bo;
                        }
                    };
                }
            };
            JavaFileObject src = new SimpleJavaFileObject(URI.create("string:///" + className.replace('.', '/') + ".java"), JavaFileObject.Kind.SOURCE) {
                @Override public CharSequence getCharContent(boolean ignore) { return source; }
            };
            // -source/-target instead of --release: some JREs ship without ct.sym. Generated code only uses java.lang/java.util basics.
            List<String> opts = List.of("-source", "17", "-target", "17", "-Xlint:-options", "-proc:none", "-nowarn", "-classpath", apiClasspath());
            boolean ok = jc.getTask(null, fm, dc, opts, null, List.of(src)).call();
            StringBuilder msg = new StringBuilder();
            for (javax.tools.Diagnostic<? extends JavaFileObject> d : dc.getDiagnostics())
                if (d.getKind() == javax.tools.Diagnostic.Kind.ERROR) msg.append("line ").append(d.getLineNumber()).append(": ").append(d.getMessage(null)).append('\n');
            Map<String, byte[]> classes = new LinkedHashMap<>();
            if (ok) for (Map.Entry<String, ByteArrayOutputStream> e : out.entrySet()) classes.put(e.getKey(), e.getValue().toByteArray());
            return new Result(ok, classes, msg.toString());
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static String apiClasspath() {
        try {
            String apiCp = Paths.get(NovaProgram.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
            // Also include nova-adapter for RegistryManager, NovaHooks and other adapter classes
            // Use reflection to avoid compile-time dependency (nova-compiler builds before nova-adapter)
            String adapterCp = null;

            // First check if nova.adapter.jar system property is set
            String adapterJarProp = System.getProperty("nova.adapter.jar");
            if (adapterJarProp != null && !adapterJarProp.isEmpty()) {
                // Normalize the path to resolve any .. or . components
                adapterCp = new java.io.File(adapterJarProp).getAbsolutePath();
                if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Found RegistryManager via system property: " + adapterCp);
            } else {
                try {
                    Class<?> registryManagerClass = Class.forName("dev.nova.adapter.registry.RegistryManager");
                    String location = Paths.get(registryManagerClass.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
                    // Prefer JAR over directory for inner class resolution
                    adapterCp = preferJar(location);
                    if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Found RegistryManager at: " + adapterCp);
                } catch (ClassNotFoundException e) {
                    if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] RegistryManager not found: " + e);
                }
                // Also try NovaHooks to ensure inner classes are included
                if (adapterCp == null) {
                    try {
                        Class<?> novaHooksClass = Class.forName("dev.nova.adapter.hooks.NovaHooks");
                        String location = Paths.get(novaHooksClass.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
                        adapterCp = preferJar(location);
                        if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Found NovaHooks at: " + adapterCp);
                    } catch (ClassNotFoundException e) {
                        if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] NovaHooks not found: " + e);
                    }
                }
            }

            if (adapterCp != null) {
                String result = apiCp + java.io.File.pathSeparator + adapterCp;
                if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Using classpath: " + result);
                return result;
            }
            if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Using only apiCp: " + apiCp);
            return apiCp;
        } catch (Exception e) {
            throw new IllegalStateException("cannot locate nova-api on the classpath", e);
        }
    }

    /** If the location is a directory, try to find the corresponding JAR in common build output locations. */
    private static String preferJar(String location) {
        // If it's already a JAR, return as-is
        if (location.endsWith(".jar")) return location;
        // If it's a directory (e.g., .../build/classes/nova-adapter), try to find the JAR
        java.io.File dir = new java.io.File(location);
        if (dir.isDirectory()) {
            String moduleName = dir.getName(); // e.g., "nova-adapter"

            // Strategy 1: Gradle-style build/jars/ relative to build/classes/
            java.io.File buildDir = dir.getParentFile().getParentFile(); // .../build
            if (buildDir != null && buildDir.getName().equals("build")) {
                java.io.File jarFile = new java.io.File(buildDir, "jars/" + moduleName + ".jar");
                if (jarFile.exists()) {
                    if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Using JAR instead of directory: " + jarFile.getAbsolutePath());
                    return jarFile.getAbsolutePath();
                }
            }

            // Strategy 2: Maven-style target/ directory
            java.io.File targetDir = dir.getParentFile().getParentFile(); // .../target
            if (targetDir != null && targetDir.getName().equals("target")) {
                java.io.File jarFile = new java.io.File(targetDir, moduleName + ".jar");
                if (jarFile.exists()) {
                    if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Using JAR instead of directory: " + jarFile.getAbsolutePath());
                    return jarFile.getAbsolutePath();
                }
            }

            // Strategy 3: Search up the directory tree for a jars/ or target/ directory
            java.io.File current = dir.getParentFile();
            for (int i = 0; i < 5 && current != null; i++, current = current.getParentFile()) {
                // Look for build/jars/
                java.io.File jarsDir = new java.io.File(current, "jars");
                if (jarsDir.isDirectory()) {
                    java.io.File jarFile = new java.io.File(jarsDir, moduleName + ".jar");
                    if (jarFile.exists()) {
                        if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Using JAR instead of directory: " + jarFile.getAbsolutePath());
                        return jarFile.getAbsolutePath();
                    }
                }
                // Look for target/
                java.io.File target = new java.io.File(current, "target");
                if (target.isDirectory()) {
                    java.io.File jarFile = new java.io.File(target, moduleName + ".jar");
                    if (jarFile.exists()) {
                        if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Using JAR instead of directory: " + jarFile.getAbsolutePath());
                        return jarFile.getAbsolutePath();
                    }
                }
            }

            // Strategy 4: Check system property for explicit JAR location
            String jarProp = System.getProperty("nova.adapter.jar");
            if (jarProp != null && !jarProp.isEmpty()) {
                java.io.File jarFile = new java.io.File(jarProp);
                if (jarFile.exists()) {
                    if (Boolean.getBoolean("nova.compiler.trace")) System.err.println("[InMemoryCompiler] Using JAR from system property: " + jarFile.getAbsolutePath());
                    return jarFile.getAbsolutePath();
                }
            }
        }
        return location;
    }
}
