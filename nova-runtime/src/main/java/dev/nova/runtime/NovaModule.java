package dev.nova.runtime;

import dev.nova.api.ModContext;

/** Lifecycle contract for a mod entrypoint (JVM modules, or the built-in script module). */
public interface NovaModule {
    void onLoad(ModContext ctx) throws Exception;
    default void onUnload(ModContext ctx) throws Exception {}
}
