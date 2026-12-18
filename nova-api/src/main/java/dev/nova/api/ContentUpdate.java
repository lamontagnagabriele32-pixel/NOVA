package dev.nova.api;

import java.util.*;

/**
 * A Content Update is a patch to existing content or addition of new content
 * that can be applied at runtime. Unlike Content Packs, updates are incremental
 * and can modify existing content entries.
 */
public final class ContentUpdate {
    private final String id;
    private final String targetPackId;
    private final Version version;
    private final String description;
    private final List<UpdateOperation> operations;

    public ContentUpdate(String id, String targetPackId, Version version, String description,
                         List<UpdateOperation> operations) {
        this.id = id;
        this.targetPackId = targetPackId;
        this.version = version;
        this.description = description;
        this.operations = operations == null ? List.of() : List.copyOf(operations);
    }

    public String id() { return id; }
    public String targetPackId() { return targetPackId; }
    public Version version() { return version; }
    public String description() { return description; }
    public List<UpdateOperation> operations() { return operations; }

    /**
     * An update operation: add, modify, or remove a content entry.
     */
    public static final class UpdateOperation {
        public enum Type { ADD, MODIFY, REMOVE }

        private final Type type;
        private final String contentType; // "item", "block", "entity", etc.
        private final String entryId;
        private final Map<String, Object> properties; // For ADD/MODIFY

        private UpdateOperation(Type type, String contentType, String entryId, Map<String, Object> properties) {
            this.type = type;
            this.contentType = contentType;
            this.entryId = entryId;
            this.properties = properties == null ? Map.of() : Map.copyOf(properties);
        }

        public static UpdateOperation add(String contentType, String entryId, Map<String, Object> properties) {
            return new UpdateOperation(Type.ADD, contentType, entryId, properties);
        }

        public static UpdateOperation modify(String contentType, String entryId, Map<String, Object> properties) {
            return new UpdateOperation(Type.MODIFY, contentType, entryId, properties);
        }

        public static UpdateOperation remove(String contentType, String entryId) {
            return new UpdateOperation(Type.REMOVE, contentType, entryId, Map.of());
        }

        public Type type() { return type; }
        public String contentType() { return contentType; }
        public String entryId() { return entryId; }
        public Map<String, Object> properties() { return properties; }
    }

    /**
     * Builder for creating ContentUpdates programmatically.
     */
    public static final class Builder {
        private String id;
        private String targetPackId;
        private Version version;
        private String description = "";
        private final List<UpdateOperation> operations = new ArrayList<>();

        public Builder id(String id) { this.id = id; return this; }
        public Builder targetPackId(String targetPackId) { this.targetPackId = targetPackId; return this; }
        public Builder version(Version version) { this.version = version; return this; }
        public Builder description(String description) { this.description = description; return this; }
        public Builder add(String contentType, String entryId, Map<String, Object> properties) {
            operations.add(UpdateOperation.add(contentType, entryId, properties));
            return this;
        }
        public Builder modify(String contentType, String entryId, Map<String, Object> properties) {
            operations.add(UpdateOperation.modify(contentType, entryId, properties));
            return this;
        }
        public Builder remove(String contentType, String entryId) {
            operations.add(UpdateOperation.remove(contentType, entryId));
            return this;
        }
        public ContentUpdate build() {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("id is required");
            if (targetPackId == null || targetPackId.isBlank()) throw new IllegalArgumentException("targetPackId is required");
            if (version == null) throw new IllegalArgumentException("version is required");
            return new ContentUpdate(id, targetPackId, version, description, operations);
        }
    }

    public static Builder builder() { return new Builder(); }
}