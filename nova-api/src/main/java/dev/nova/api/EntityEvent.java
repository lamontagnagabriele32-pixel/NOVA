package dev.nova.api;

/** Entity events. */
public class EntityEvent extends Event {
    private final String entityId;
    private final Object entity;

    public EntityEvent(String name, String entityId, Object entity) {
        super(name);
        this.entityId = entityId;
        this.entity = entity;
    }

    public String entityId() { return entityId; }
    public Object entity() { return entity; }

    @Override
    public Object get(String key) {
        return switch (key) {
            case "entityId" -> entityId;
            case "entity" -> entity;
            default -> null;
        };
    }
}