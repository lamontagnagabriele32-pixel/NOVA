package dev.nova.testkit;

import dev.nova.api.NovaProgram;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Map;

public final class Loaders {
    private Loaders() {}
    public static NovaProgram instantiate(Map<String, byte[]> classes) throws Exception {
        // Build a classloader that includes nova-adapter for generated code dependencies
        ClassLoader parent = NovaProgram.class.getClassLoader();
        URLClassLoader ucl = null;
        try {
            String adapterJar = System.getProperty("nova.adapter.jar");
            if (adapterJar != null && !adapterJar.isEmpty()) {
                URL url = new java.io.File(adapterJar).toURI().toURL();
                ucl = new URLClassLoader(new URL[]{url}, parent);
                parent = ucl;
            }
        } catch (Exception ignored) {}

        ClassLoader cl = new ClassLoader(parent) {
            @Override protected Class<?> findClass(String n) throws ClassNotFoundException {
                byte[] b = classes.get(n);
                if (b == null) throw new ClassNotFoundException(n);
                return defineClass(n, b, 0, b.length);
            }
        };
        for (String n : classes.keySet()) {
            Class<?> c = cl.loadClass(n);
            if (NovaProgram.class.isAssignableFrom(c)) return (NovaProgram) c.getDeclaredConstructor().newInstance();
        }
        throw new IllegalStateException("no NovaProgram class");
    }
}
