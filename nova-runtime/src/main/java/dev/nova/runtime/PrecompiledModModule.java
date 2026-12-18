package dev.nova.runtime;

import dev.nova.api.ModContext;
import dev.nova.api.NovaProgram;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/**
 * Loads a mod that was already compiled by the Nova compiler (class files under {@code <root>/build/nova/classes}).
 * This is what runs inside the game JVM: it needs no compiler and no JDK.
 */
public final class PrecompiledModModule implements NovaModule {
    @Override public void onLoad(ModContext ctx) throws Exception {
        Path dir = ctx.root().resolve("build").resolve("nova").resolve("classes");
        if (!Files.isDirectory(dir)) throw new IllegalStateException("no compiled classes at " + dir + " (run 'nova build' first)");
        Map<String, byte[]> classes = new LinkedHashMap<>();
        try (Stream<Path> w = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) w.filter(f -> f.toString().endsWith(".class")).sorted()::iterator) {
                String rel = dir.relativize(p).toString().replace('\\', '/');
                classes.put(rel.substring(0, rel.length() - ".class".length()).replace('/', '.'), Files.readAllBytes(p));
            }
        }
        if (classes.isEmpty()) throw new IllegalStateException("no class files in " + dir);
        ClassLoader cl = new ClassLoader(NovaProgram.class.getClassLoader()) {
            @Override protected Class<?> findClass(String n) throws ClassNotFoundException {
                byte[] b = classes.get(n);
                if (b == null) throw new ClassNotFoundException(n);
                return defineClass(n, b, 0, b.length);
            }
        };
        NovaProgram found = null;
        for (String n : classes.keySet()) {
            if (!n.startsWith("nova_gen.")) throw new IOException("unexpected class outside nova_gen: " + n);
            Class<?> c = cl.loadClass(n);
            if (NovaProgram.class.isAssignableFrom(c)) {
                if (found != null) throw new IOException("multiple NovaProgram implementations in " + dir);
                found = (NovaProgram) c.getDeclaredConstructor().newInstance();
            }
        }
        if (found == null) throw new IllegalStateException("no NovaProgram in " + dir);
        if (!found.modId().equals(ctx.manifest().id()))
            throw new IllegalStateException("mod id '" + found.modId() + "' does not match nova.mod.json id '" + ctx.manifest().id() + "'");
        ctx.host().install(found);
    }

    @Override public void onUnload(ModContext ctx) {
        ctx.host().uninstall(ctx.manifest().id());
    }
}
