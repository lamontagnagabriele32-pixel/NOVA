package dev.nova.runtime;

import dev.nova.api.Nova;
import dev.nova.api.ResourceManager;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Resources from development directories and JARs, ordered by registration. */
public final class ResourceManagerImpl implements ResourceManager {
    private static final ResourceManagerImpl INSTANCE = new ResourceManagerImpl();
    private final Map<String, Pack> packs = new LinkedHashMap<>();
    private List<Pack> reverseOrder = List.of();

    private ResourceManagerImpl() {}
    public static ResourceManagerImpl getInstance() { return INSTANCE; }

    @Override
    public synchronized void registerMod(String modId, Path modRoot) {
        if (modRoot == null) {
            Nova.log("ResourceManager", "Skipping registration for " + modId + " (no root path)");
            return;
        }
        register(modId, modRoot);
    }

    @Override
    public synchronized void registerModJar(String modId, Path jarPath) {
        register(modId, jarPath);
    }

    private void register(String modId, Path path) {
        if (!modId.matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Invalid mod ID " + modId);
        Pack pack = new Pack(modId, path);
        Pack previous = packs.remove(modId);
        if (previous != null) previous.close();
        packs.put(modId, pack);
        refreshOrder();
        Nova.log("ResourceManager", "Registered resource pack for mod: " + modId + " at " + path);
    }

    @Override
    public synchronized void unregisterMod(String modId) {
        Pack pack = packs.remove(modId);
        if (pack != null) {
            pack.close();
            refreshOrder();
        }
    }

    @Override
    public synchronized Optional<byte[]> getResource(String modId, String path) {
        String name = resourceName(path);
        if (name == null || name.isEmpty()) return Optional.empty();
        return lookup(modId, pack -> pack.bytes(name)).map(byte[]::clone);
    }

    @Override
    public synchronized Optional<URL> getResourceUrl(String modId, String path) {
        String name = resourceName(path);
        if (name == null || name.isEmpty()) return Optional.empty();
        Pack requested = packs.get(modId);
        return requested == null ? lookup(modId, pack -> pack.url(name)) : Optional.ofNullable(requested.url(name));
    }

    private void refreshOrder() {
        var order = new ArrayList<>(packs.values());
        Collections.reverse(order);
        reverseOrder = List.copyOf(order);
    }

    private <T> Optional<T> lookup(String modId, java.util.function.Function<Pack, T> read) {
        Pack requested = packs.get(modId);
        if (requested != null) {
            T result = read.apply(requested);
            if (result != null) return Optional.of(result);
        }
        for (Pack pack : reverseOrder) {
            if (pack == requested) continue;
            T result = read.apply(pack);
            if (result != null) return Optional.of(result);
        }
        return Optional.empty();
    }

    @Override
    public synchronized List<String> listResources(String modId, String prefix) {
        String name = resourceName(prefix);
        Pack pack = packs.get(modId);
        return name == null || pack == null ? List.of() : pack.list(name);
    }

    @Override
    public synchronized void clearCache() {
        packs.values().forEach(pack -> pack.cache.clear());
    }

    @Override
    public synchronized Set<String> getModIds() { return Set.copyOf(packs.keySet()); }

    private static String resourceName(String path) {
        if (path == null) return null;
        String name = path.replace('\\', '/');
        if (name.startsWith("/")) name = name.substring(1);
        if (name.startsWith("/") || name.indexOf(':') >= 0 || name.indexOf('\0') >= 0) return null;
        for (String part : name.split("/")) if (part.equals("..") || part.equals(".")) return null;
        return name;
    }

    private static final class Pack {
        private final Path source;
        private final List<String> roots;
        private final boolean archive;
        private final Map<String, byte[]> cache = new HashMap<>();
        private JarFile jar;

        Pack(String modId, Path source) {
            this.source = source.toAbsolutePath().normalize();
            roots = List.of("assets/" + modId, "data/" + modId,
                    "resources/assets/" + modId, "resources/data/" + modId);
            archive = Files.isRegularFile(source) && source.toString().endsWith(".jar");
            if (archive) {
                try { jar = new JarFile(source.toFile()); }
                catch (IOException e) { log(e); }
            }
        }

        byte[] bytes(String name) {
            byte[] current = cache.get(name);
            if (current != null) return current;
            try {
                byte[] found;
                if (archive) {
                    JarEntry entry = entry(name);
                    if (entry == null) return null;
                    try (var stream = jar.getInputStream(entry)) { found = stream.readAllBytes(); }
                } else {
                    Path path = file(name);
                    if (path == null) return null;
                    found = Files.readAllBytes(path);
                }
                cache.put(name, found);
                return found;
            } catch (IOException e) {
                log(e);
                return null;
            }
        }

        URL url(String name) {
            try {
                if (archive) {
                    JarEntry entry = entry(name);
                    if (entry == null) return null;
                    String escaped = new URI(null, null, "/" + entry.getName(), null).getRawPath();
                    return new URL("jar:" + source.toUri().toASCIIString() + "!" + escaped);
                }
                Path path = file(name);
                return path == null ? null : path.toUri().toURL();
            } catch (IOException | URISyntaxException e) {
                log(e);
                return null;
            }
        }

        private JarEntry entry(String name) {
            if (jar == null) return null;
            for (String prefix : roots.subList(0, 2)) {
                JarEntry entry = jar.getJarEntry(prefix + "/" + name);
                if (entry != null && !entry.isDirectory()) return entry;
            }
            return null;
        }

        private Path file(String name) throws IOException {
            for (String prefix : roots) {
                Path root = source.resolve(prefix);
                Path candidate = root.resolve(name);
                if (Files.isRegularFile(candidate)) {
                    Path real = candidate.toRealPath();
                    if (real.startsWith(root.toRealPath()) && real.startsWith(source.toRealPath())) return real;
                }
            }
            return null;
        }

        List<String> list(String prefix) {
            Set<String> names = new TreeSet<>();
            try {
                if (archive) {
                    if (jar == null) return List.of();
                    for (String root : roots.subList(0, 2)) {
                        String base = root + "/";
                        jar.stream().filter(e -> !e.isDirectory() && e.getName().startsWith(base + prefix))
                                .map(e -> e.getName().substring(base.length()))
                                .filter(name -> resourceName(name) != null).forEach(names::add);
                    }
                } else {
                    for (String base : roots) {
                        Path root = source.resolve(base);
                        Path start = root.resolve(prefix);
                        if (!Files.exists(start)) continue;
                        Path realRoot = root.toRealPath();
                        if (!realRoot.startsWith(source.toRealPath()) || !start.toRealPath().startsWith(realRoot)) continue;
                        try (var paths = Files.walk(start)) {
                            for (Path path : paths.filter(Files::isRegularFile).toList()) {
                                if (path.toRealPath().startsWith(realRoot))
                                    names.add(root.relativize(path).toString().replace('\\', '/'));
                            }
                        }
                    }
                }
            } catch (IOException | java.io.UncheckedIOException e) {
                log(e);
            }
            return List.copyOf(names);
        }

        private void log(Exception error) { Nova.log("ResourceManager", source + ": " + error.getMessage()); }

        void close() {
            if (jar == null) return;
            try { jar.close(); }
            catch (IOException e) { log(e); }
        }
    }
}
