package dev.nova.api;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Event Bus for dynamic event subscription.
 * Allows mods to register listeners at runtime, not just at compile time.
 */
public final class EventBus {
    private static volatile EventBus instance;
    private final Map<String, List<EventListener>> listeners = new ConcurrentHashMap<>();
    private final Map<String, List<EventListener>> onceListeners = new ConcurrentHashMap<>();

    private EventBus() {}

    /** Get the global event bus instance. */
    public static EventBus getInstance() {
        EventBus bus = instance;
        if (bus == null) {
            synchronized (EventBus.class) {
                bus = instance;
                if (bus == null) {
                    instance = bus = new EventBus();
                }
            }
        }
        return bus;
    }

    /** Set a custom event bus instance (for testing). */
    public static void setInstance(EventBus bus) {
        instance = bus;
    }

    /**
     * Subscribe to an event.
     * @param eventName The event name (e.g., "tick", "player_join", "block_break")
     * @param listener The listener to call when the event fires
     * @return A subscription token that can be used to unsubscribe
     */
    public synchronized Subscription subscribe(String eventName, Consumer<Event> listener) {
        EventListener wrapper = new EventListener(listener);
        listeners.computeIfAbsent(eventName, k -> new ArrayList<>()).add(wrapper);
        return new Subscription(this, eventName, wrapper, false);
    }

    /**
     * Subscribe to an event for a single firing.
     * @param eventName The event name
     * @param listener The listener to call once
     * @return A subscription token
     */
    public synchronized Subscription subscribeOnce(String eventName, Consumer<Event> listener) {
        EventListener wrapper = new EventListener(listener);
        onceListeners.computeIfAbsent(eventName, k -> new ArrayList<>()).add(wrapper);
        return new Subscription(this, eventName, wrapper, true);
    }

    /**
     * Unsubscribe a specific listener.
     * @param eventName The event name
     * @param listener The listener to remove
     */
    public synchronized void unsubscribe(String eventName, Consumer<Event> listener) {
        List<EventListener> list = listeners.get(eventName);
        if (list != null) {
            list.removeIf(l -> l.listener == listener);
        }
        List<EventListener> onceList = onceListeners.get(eventName);
        if (onceList != null) {
            onceList.removeIf(l -> l.listener == listener);
        }
    }

    /**
     * Fire an event to all subscribers.
     * @param event The event to fire
     */
    public void fire(Event event) {
        String eventName = event.name();

        // Claim once-listeners before callbacks. Reentrant or concurrent fires cannot repeat them.
        List<EventListener> regular;
        List<EventListener> once;
        synchronized (this) {
            regular = List.copyOf(listeners.getOrDefault(eventName, List.of()));
            once = onceListeners.remove(eventName);
        }
        deliver(event, regular);
        if (once != null) deliver(event, once);
    }

    private void deliver(Event event, List<EventListener> snapshot) {
        for (EventListener listener : snapshot) {
            try { listener.listener.accept(event); }
            catch (Throwable t) { Nova.log("EventBus", "Error in listener for " + event.name() + ": " + t); }
        }
    }

    private synchronized void cancel(Subscription token) {
        var map = token.once ? onceListeners : listeners;
        var list = map.get(token.eventName);
        if (list != null && list.remove(token.listener) && list.isEmpty()) map.remove(token.eventName);
    }

    /**
     * Fire a simple event with just a name and optional data.
     * @param eventName The event name
     * @param data Optional data object
     */
    public void fire(String eventName, Object data) {
        fire(new SimpleEvent(eventName, data));
    }

    /**
     * Fire an event with multiple data objects.
     * @param eventName The event name
     * @param args The data arguments
     */
    public void fire(String eventName, Object... args) {
        fire(new SimpleEvent(eventName, args));
    }

    /**
     * Get the number of listeners for an event.
     */
    public synchronized int listenerCount(String eventName) {
        int count = 0;
        List<EventListener> list = listeners.get(eventName);
        if (list != null) count += list.size();
        List<EventListener> onceList = onceListeners.get(eventName);
        if (onceList != null) count += onceList.size();
        return count;
    }

    /** Clear all listeners (for testing). */
    public synchronized void clear() {
        listeners.clear();
        onceListeners.clear();
    }

    /** Token returned by subscribe() to allow easy unsubscription. */
    public static final class Subscription {
        private final String eventName;
        private final EventListener listener;
        private final boolean once;
        private final EventBus owner;

        Subscription(EventBus owner, String eventName, EventListener listener, boolean once) {
            this.owner = owner;
            this.eventName = eventName;
            this.listener = listener;
            this.once = once;
        }

        /** Cancel only this registration. A dispatch already in progress uses its snapshot. */
        public void cancel() { owner.cancel(this); }
    }

    /** Internal listener wrapper. */
    private static final class EventListener {
        final Consumer<Event> listener;
        EventListener(Consumer<Event> listener) { this.listener = listener; }
    }
}