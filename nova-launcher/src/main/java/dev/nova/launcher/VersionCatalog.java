package dev.nova.launcher;

import dev.nova.api.Json;
import java.util.*;

/** Parses version_manifest_v2.json. */
public final class VersionCatalog {
    public record Entry(String id, String url, String sha1) {}
    private VersionCatalog() {}

    @SuppressWarnings("unchecked")
    public static Optional<Entry> find(String manifestJson, String id) {
        Map<String, Object> root = (Map<String, Object>) Json.parse(manifestJson);
        for (Object o : (List<Object>) root.get("versions")) {
            Map<String, Object> v = (Map<String, Object>) o;
            if (id.equals(v.get("id"))) return Optional.of(new Entry(id, (String) v.get("url"), (String) v.get("sha1")));
        }
        return Optional.empty();
    }
}
