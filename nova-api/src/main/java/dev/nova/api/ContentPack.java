package dev.nova.api;

import java.util.*;

/**
 * A Content Pack is a collection of content definitions (items, blocks, entities, etc.)
 * that can be loaded dynamically at runtime without requiring a full mod restart.
 * Content Packs are versioned and can have dependencies on other content packs.
 */
public final class ContentPack {
    private final String id;
    private final String name;
    private final Version version;
    private final String description;
    private final List<String> dependencies;
    private final Map<String, ContentEntry> entries;

    public ContentPack(String id, String name, Version version, String description,
                       List<String> dependencies, Map<String, ContentEntry> entries) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.description = description;
        this.dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
        this.entries = entries == null ? Map.of() : Map.copyOf(entries);
    }

    public String id() { return id; }
    public String name() { return name; }
    public Version version() { return version; }
    public String description() { return description; }
    public List<String> dependencies() { return dependencies; }
    public Map<String, ContentEntry> entries() { return entries; }

    /**
     * A single content entry within a Content Pack.
     */
    public static final class ContentEntry {
        private final String type; // "item", "block", "entity", "recipe", etc.
        private final String id;
        private final Map<String, Object> properties;

        public ContentEntry(String type, String id, Map<String, Object> properties) {
            this.type = type;
            this.id = id;
            this.properties = properties == null ? Map.of() : Map.copyOf(properties);
        }

        public String type() { return type; }
        public String id() { return id; }
        public Map<String, Object> properties() { return properties; }
    }

    /**
     * Builder for creating ContentPacks programmatically.
     */
    public static final class Builder {
        private String id;
        private String name;
        private Version version;
        private String description = "";
        private final List<String> dependencies = new ArrayList<>();
        private final Map<String, ContentEntry> entries = new LinkedHashMap<>();

        public Builder id(String id) { this.id = id; return this; }
        public Builder name(String name) { this.name = name; return this; }
        public Builder version(Version version) { this.version = version; return this; }
        public Builder description(String description) { this.description = description; return this; }
        public Builder dependency(String dependency) { this.dependencies.add(dependency); return this; }
        public Builder entry(String type, String id, Map<String, Object> properties) {
            this.entries.put(id, new ContentEntry(type, id, properties));
            return this;
        }
        public ContentPack build() {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("id is required");
            if (name == null || name.isBlank()) throw new IllegalArgumentException("name is required");
            if (version == null) throw new IllegalArgumentException("version is required");
            return new ContentPack(id, name, version, description, dependencies, entries);
        }
    }

    public static Builder builder() { return new Builder(); }
}