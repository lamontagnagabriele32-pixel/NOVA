package dev.nova.adapter.agent;

import dev.nova.adapter.hooks.NovaHooks;
import dev.nova.adapter.transform.BytecodeTransformer;
import dev.nova.api.ProgramHost;
import dev.nova.api.ResourceManager;

import java.io.File;
import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.function.Consumer;

/**
 * Java Agent that installs the Nova bytecode transformer.
 * This agent is loaded via -javaagent:nova-adapter.jar
 * and transforms Minecraft classes at load time.
 */
public final class NovaAgent {
    private static volatile Instrumentation instrumentation;
    private static volatile BytecodeTransformer transformer;
    private static volatile ProgramHost programHost;
    private static volatile Consumer<String> logger;

    private NovaAgent() {}

    /**
     * Agent entry point when loaded via -javaagent
     */
    public static void premain(String agentArgs, Instrumentation inst) {
        System.out.println("[NovaAgent] Starting Nova bytecode transformer agent");
        instrumentation = inst;
        transformer = new BytecodeTransformer();
        inst.addTransformer(transformer, true);
        System.out.println("[NovaAgent] Bytecode transformer installed");

        // Parse agent arguments if any
        if (agentArgs != null && !agentArgs.isEmpty()) {
            System.out.println("[NovaAgent] Agent args: " + agentArgs);
        }
    }

    /**
     * Agent entry point when loaded dynamically via attach API
     */
    public static void agentmain(String agentArgs, Instrumentation inst) {
        System.out.println("[NovaAgent] Attaching Nova bytecode transformer agent");
        premain(agentArgs, inst);
    }

    /**
     * Initialize the hooks with the Nova runtime.
     * Called from GameMain after ProgramHost is created.
     */
    public static void initHooks(ProgramHost host, Consumer<String> log, ResourceManager resourceManager) {
        programHost = host;
        logger = log;
        NovaHooks.init(host, log, resourceManager);
        log.accept("[NovaAgent] Hooks initialized with Nova runtime");
    }

    public static BytecodeTransformer getTransformer() {
        return transformer;
    }

    public static ProgramHost getProgramHost() {
        return programHost;
    }

    /**
     * Creates a manifest for the agent JAR with the correct Premain-Class.
     * This is used when building the agent JAR.
     */
    public static Manifest createAgentManifest() {
        Manifest manifest = new Manifest();
        Attributes attrs = manifest.getMainAttributes();
        attrs.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        attrs.put(new Attributes.Name("Premain-Class"), "dev.nova.adapter.agent.NovaAgent");
        attrs.put(new Attributes.Name("Agent-Class"), "dev.nova.adapter.agent.NovaAgent");
        attrs.put(new Attributes.Name("Can-Redefine-Classes"), "true");
        attrs.put(new Attributes.Name("Can-Retransform-Classes"), "true");
        attrs.put(new Attributes.Name("Boot-Class-Path"), "");
        return manifest;
    }

    /**
     * Writes the agent JAR to the specified path.
     * This is a helper for build scripts.
     */
    public static void writeAgentJar(Path outputPath) throws IOException {
        // This would be implemented by the build system
        // For now, just create a placeholder
        Files.createDirectories(outputPath.getParent());
        Files.writeString(outputPath, "# Nova Agent JAR placeholder - built by Gradle");
    }
}
