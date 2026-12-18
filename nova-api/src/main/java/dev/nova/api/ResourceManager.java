package dev.nova.api;

import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Resource Manager for loading mod assets (textures, models, JSON, sounds, etc.).
 * Supports loading from mod JAR files and development directories.
 */
public interface ResourceManager {
    /** Register a mod's resource pack. */
    void registerMod(String modId, Path modRoot);

    /** Register a mod's resource pack from a JAR file. */
    void registerModJar(String modId, Path jarPath);

    /** Unregister a mod's resource pack. */
    void unregisterMod(String modId);

    /** Get a resource as bytes. Searches in pack order (later packs override earlier). */
    Optional<byte[]> getResource(String modId, String path);

    /** Get a resource as InputStream. */
    default Optional<InputStream> getResourceAsStream(String modId, String path) {
        return getResource(modId, path).map(java.io.ByteArrayInputStream::new);
    }

    /** Get a resource as String (for JSON, text files). */
    default Optional<String> getResourceAsString(String modId, String path) {
        return getResource(modId, path).map(bytes -> new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
    }

    /** Get a resource URL (for textures, models that need URL). */
    Optional<URL> getResourceUrl(String modId, String path);

    /** List all resources under a path prefix for a mod. */
    List<String> listResources(String modId, String prefix);

    /** Clear the resource cache. */
    void clearCache();

    /** Get all registered mod IDs. */
    Set<String> getModIds();
}