package dev.nova.api;

import java.nio.file.Path;

public record ModContext(ModManifest manifest, ProgramHost host, Path root, EventBus eventBus, ResourceManager resourceManager) {
    public ModContext(ModManifest manifest, ProgramHost host, Path root, EventBus eventBus, ResourceManager resourceManager) {
        this.manifest = manifest;
        this.host = host;
        this.root = root;
        this.eventBus = eventBus;
        this.resourceManager = resourceManager;
    }

    public ModContext(ModManifest manifest, ProgramHost host, Path root, EventBus eventBus) {
        this(manifest, host, root, eventBus, null);
    }

    public ModContext(ModManifest manifest, ProgramHost host, Path root) {
        this(manifest, host, root, EventBus.getInstance(), null);
    }

    /** Read this directory mod's optional config.json. Missing files yield an empty map.
     * The file must contain a JSON object and be no larger than 1 MiB.
     * @throws java.io.IOException for unreadable, linked, oversized or malformed files
     */
    public java.util.Map<String, Object> configuration() throws java.io.IOException {
        if (root == null || !java.nio.file.Files.isDirectory(root)) return java.util.Map.of();
        Path file = root.resolve("config.json");
        if (java.nio.file.Files.notExists(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return java.util.Map.of();
        if (!java.nio.file.Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS))
            throw new java.io.IOException("Expected a regular config file: " + file);
        try (var in = java.nio.file.Files.newInputStream(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            byte[] data = in.readNBytes(1048577);
            if (data.length > 1048576) throw new java.io.IOException("Configuration exceeds 1 MiB: " + file);
            var text = java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(data));
            if (!(Json.parse(text.toString()) instanceof java.util.Map<?, ?> values))
                throw new java.io.IOException("Expected a JSON object: " + file);
            var result = new java.util.LinkedHashMap<String,Object>();
            values.forEach((key, value) -> result.put((String) key, value));
            return java.util.Collections.unmodifiableMap(result);
        } catch (Json.JsonException e) {
            throw new java.io.IOException("Invalid config " + file + ": " + e.getMessage(), e);
        }
    }
}
