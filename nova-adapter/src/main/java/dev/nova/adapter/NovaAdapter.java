package dev.nova.adapter;

import dev.nova.adapter.agent.NovaAgent;
import dev.nova.adapter.hooks.NovaHooks;
import dev.nova.adapter.registry.RegistryManager;
import dev.nova.adapter.transform.BytecodeTransformer;
import dev.nova.api.ProgramHost;
import dev.nova.api.ResourceManager;

import java.lang.instrument.Instrumentation;
import java.util.function.Consumer;

/**
 * Main entry point for the Nova Minecraft adapter.
 * Initializes bytecode transformation and hooks into the Nova runtime.
 * This class is called from GameMain to set up the adapter.
 */
public final class NovaAdapter {
    private static volatile boolean initialized = false;
    private static volatile BytecodeTransformer transformer;
    private static volatile ProgramHost programHost;

    private NovaAdapter() {}

    /**
     * Initialize the Nova adapter with the Nova runtime.
     * This should be called once from GameMain after ProgramHost is created.
     *
     * @param host The Nova ProgramHost instance
     * @param log  Logger consumer
     * @param resourceManager The resource manager instance
     */
    public static synchronized void init(ProgramHost host, Consumer<String> log, ResourceManager resourceManager) {
        if (initialized) {
            log.accept("[NovaAdapter] Already initialized");
            return;
        }

        log.accept("[NovaAdapter] Initializing Nova Minecraft adapter for 1.20.1");

        // Get the transformer from the agent (if loaded via -javaagent)
        // or create a new one if running without agent
        transformer = NovaAgent.getTransformer();
        if (transformer == null) {
            log.accept("[NovaAdapter] No javaagent found, creating transformer programmatically");
            transformer = new BytecodeTransformer();
            // Note: Without javaagent, we can only transform classes loaded AFTER this point
            // For full transformation, the agent must be loaded via -javaagent
        }

        programHost = host;

        // Initialize RegistryManager
        RegistryManager.init(log);

        // Initialize hooks with the runtime
        NovaHooks.init(host, log, resourceManager);

        initialized = true;
        log.accept("[NovaAdapter] Adapter initialized successfully");
    }

    /**
     * Check if the adapter is initialized.
     */
    public static boolean isInitialized() {
        return initialized;
    }

    /**
     * Get the bytecode transformer instance.
     */
    public static BytecodeTransformer getTransformer() {
        return transformer;
    }

    /**
     * Get the program host.
     */
    public static ProgramHost getProgramHost() {
        return programHost;
    }

    /**
     * Register a custom screen wrapper for the Nova GUI system.
     * This allows Nova mods to create custom GUI screens that render HTML/CSS/JS.
     */
    public static void registerScreenWrapper(String screenClass, NovaHooks.NovaScreenWrapper wrapper) {
        NovaHooks.registerScreenWrapper(screenClass, wrapper);
    }

    /**
     * Unregister a screen wrapper.
     */
    public static void unregisterScreenWrapper(String screenClass) {
        NovaHooks.unregisterScreenWrapper(screenClass);
    }

    /**
     * Force retransform already-loaded classes.
     * Only works if running with -javaagent and Can-Retransform-Classes=true.
     */
    public static void retransformLoadedClasses() {
        if (transformer != null) {
            try {
                // This would require access to Instrumentation
                // For now, just log
                System.out.println("[NovaAdapter] Retransform requested (requires javaagent)");
            } catch (Throwable t) {
                System.err.println("[NovaAdapter] Retransform failed: " + t);
            }
        }
    }

    /**
     * Get the list of classes that have been transformed.
     */
    public static java.util.Set<String> getTransformedClasses() {
        if (transformer != null) {
            return transformer.getTransformedClasses();
        }
        return java.util.Collections.emptySet();
    }
}
