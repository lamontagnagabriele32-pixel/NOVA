package dev.nova.api;

import java.util.*;

/** Simple event with a map of data. */
public final class SimpleEvent extends Event {
    private final Map<String, Object> data = new HashMap<>();

    public SimpleEvent(String name, Object... args) {
        super(name);
        if (args.length == 1 && args[0] instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) args[0];
            data.putAll(map);
        } else if (args.length == 1) {
            data.put("data", args[0]);
        } else {
            for (int i = 0; i < args.length; i++) {
                data.put("arg" + i, args[i]);
            }
        }
    }

    public SimpleEvent(String name, Map<String, Object> data) {
        super(name);
        this.data.putAll(data);
    }

    @Override
    public Object get(String key) {
        return data.get(key);
    }

    public SimpleEvent put(String key, Object value) {
        data.put(key, value);
        return this;
    }
}