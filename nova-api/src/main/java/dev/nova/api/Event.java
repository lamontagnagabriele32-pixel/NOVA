package dev.nova.api;

import java.util.*;

/**
 * Base event class. All events fired through the EventBus are instances of this or its subclasses.
 */
public abstract class Event {
    private final String name;
    private final long timestamp;
    private boolean cancelled = false;

    protected Event(String name) {
        this.name = name;
        this.timestamp = System.currentTimeMillis();
    }

    public String name() { return name; }
    public long timestamp() { return timestamp; }

    public boolean isCancelled() { return cancelled; }
    public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }

    /** Get a data value by key. */
    public abstract Object get(String key);

    /** Get a data value by key with type safety. */
    @SuppressWarnings("unchecked")
    public <T> T get(String key, Class<T> type) {
        Object value = get(key);
        return type.isInstance(value) ? type.cast(value) : null;
    }
}