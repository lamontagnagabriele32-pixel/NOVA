#!/usr/bin/env bash
# Full build including nova-adapter with ASM (Windows compatible)
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; export ROOT
cd "$ROOT"

# Use relative paths for classpath (works better with javac on Windows)
# Convert paths for Windows Java classpath (use semicolons)
CP=""
ASM_CP=""

JAVAC() { java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -Xlint:-options -nowarn "$@"; }

# Windows-safe classpath join
join_cp() {
  local IFS=";"
  echo "$*"
}

compile_module() {
  local name=$1; shift
  local out="build/classes/$name"; rm -rf "$out"; mkdir -p "$out"
  local files; files=$(find "$@" -name "*.java" 2>/dev/null || true)
  [ -z "$files" ] && return 0
  # Build classpath with semicolons using relative paths
  local cp_joined=$(join_cp ${CP:-"."})
  JAVAC -d "$out" -cp "$cp_joined" $files || { echo "COMPILE FAILED: $name"; exit 1; }
  CP="$out;${CP:-}"
}

CP=""
compile_module nova-protocol   nova-protocol/src/main/java
compile_module nova-api        nova-api/src/main/java
compile_module testkit         testkit/src/main/java
compile_module nova-compiler   nova-compiler/src/main/java
compile_module nova-runtime    nova-runtime/src/main/java

# Add ASM to classpath for adapter (with semicolons)
ASM_CP=$(join_cp "build/libs/asm-9.7.jar" "build/libs/asm-commons-9.7.jar" "build/libs/asm-analysis-9.7.jar" "build/libs/asm-tree-9.7.jar" "build/libs/asm-util-9.7.jar" $CP)

# Compile adapter in stages to work around java.instrument module issue
# Stage 1: Compile adapter sources that don't depend on BytecodeTransformer
mkdir -p "build/classes/nova-adapter"
JAVAC -d "build/classes/nova-adapter" -cp "$ASM_CP" \
  nova-adapter/src/main/java/dev/nova/adapter/mappings/MojangMappings1_20_1.java \
  nova-adapter/src/main/java/dev/nova/adapter/hooks/NovaHooks.java \
  nova-adapter/src/main/java/dev/nova/adapter/registry/RegistryManager.java \
  || { echo "COMPILE FAILED: nova-adapter (stage 1)"; exit 1; }

# Add the compiled adapter classes to classpath for Stage 2
ASM_CP_STAGE2=$(join_cp "$ASM_CP" "build/classes/nova-adapter")

# Stage 2: Compile BytecodeTransformer without package declaration, then move class file
# This works around the issue where --add-modules java.instrument doesn't work with package dev.nova.adapter.*
cat > /tmp/BytecodeTransformer.java << 'EOF'
import java.lang.instrument.ClassFileTransformer;
import dev.nova.adapter.mappings.MojangMappings1_20_1;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.AdviceAdapter;
import org.objectweb.asm.tree.*;
import java.util.*;

/**
 * Bytecode transformer that injects Nova hooks into Minecraft classes.
 * Uses ASM to modify class bytecode at load time.
 */
public final class BytecodeTransformer implements ClassFileTransformer {
    private static final String NOVA_HOOKS_CLASS = "dev/nova/adapter/hooks/NovaHooks";
    private static final String NOVA_API_PLAYER = "dev/nova/api/NovaPlayer";

    private final Set<String> transformedClasses = Collections.synchronizedSet(new HashSet<>());

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            java.security.ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        if (className == null) return null;

        // Only transform Minecraft classes
        if (!className.startsWith("net/minecraft/")) return null;

        // Skip already transformed classes
        if (transformedClasses.contains(className)) return null;

        try {
            ClassReader reader = new ClassReader(classfileBuffer);
            ClassNode node = new ClassNode();
            reader.accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

            boolean modified = false;

            // Transform based on class name (internal names with /)
            switch (className) {
                case "net/minecraft/client/Minecraft":
                    modified |= transformMinecraftClient(node);
                    break;
                case "net/minecraft/client/player/LocalPlayer":
                    modified |= transformLocalPlayer(node);
                    break;
                case "net/minecraft/server/level/ServerPlayer":
                    modified |= transformServerPlayer(node);
                    break;
                case "net/minecraft/server/players/PlayerList":
                    modified |= transformPlayerList(node);
                    break;
                case "net/minecraft/server/MinecraftServer":
                    modified |= transformMinecraftServer(node);
                    break;
                case "net/minecraft/client/gui/screens/Screen":
                    modified |= transformScreen(node);
                    break;
            }

            if (modified) {
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                transformedClasses.add(className);
                return writer.toByteArray();
            }
        } catch (Throwable t) {
            System.err.println("[NovaAdapter] Failed to transform " + className + ": " + t);
            t.printStackTrace();
        }
        return null;
    }

    private boolean transformMinecraftClient(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            if (MojangMappings1_20_1.Minecraft.TICK.equals(method.name)
                    && MojangMappings1_20_1.Minecraft.TICK_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onClientTick", "()V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected tick hook into Minecraft.tick()");
            }
            if (MojangMappings1_20_1.Minecraft.SET_SCREEN.equals(method.name)
                    && MojangMappings1_20_1.Minecraft.SET_SCREEN_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onScreenChange",
                        "(Lnet/minecraft/client/gui/screens/Screen;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected screen change hook into Minecraft.setScreen()");
            }
        }
        return modified;
    }

    private boolean transformLocalPlayer(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            if (MojangMappings1_20_1.LocalPlayer.SEND_MESSAGE.equals(method.name)
                    && MojangMappings1_20_1.LocalPlayer.SEND_MESSAGE_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onLocalPlayerMessage",
                        "(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/network/chat/Component;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected message hook into LocalPlayer.sendSystemMessage()");
            }
        }
        return modified;
    }

    private boolean transformServerPlayer(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            if (MojangMappings1_20_1.ServerPlayer.SEND_SYSTEM_MESSAGE.equals(method.name)
                    && MojangMappings1_20_1.ServerPlayer.SEND_SYSTEM_MESSAGE_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onServerPlayerMessage",
                        "(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/Component;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected message hook into ServerPlayer.sendSystemMessage()");
            }
            if (MojangMappings1_20_1.ServerPlayer.HEAL.equals(method.name)
                    && MojangMappings1_20_1.ServerPlayer.HEAL_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new VarInsnNode(Opcodes.FLOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onServerPlayerHeal",
                        "(Lnet/minecraft/server/level/ServerPlayer;F)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected heal hook into ServerPlayer.heal()");
            }
        }
        return modified;
    }

    private boolean transformPlayerList(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            if ("addPlayer".equals(method.name) || "placeNewPlayer".equals(method.name)) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onPlayerJoin",
                        "(Lnet/minecraft/server/level/ServerPlayer;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected player join hook into PlayerList." + method.name + "()");
            }
            if ("remove".equals(method.name) && method.desc.contains("ServerPlayer")) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onPlayerLeave",
                        "(Lnet/minecraft/server/level/ServerPlayer;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected player leave hook into PlayerList.remove()");
            }
        }
        return modified;
    }

    private boolean transformMinecraftServer(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            if ("tick".equals(method.name) && "()V".equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onServerTick", "()V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected server tick hook into MinecraftServer.tick()");
            }
        }
        return modified;
    }

    private boolean transformScreen(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            if (MojangMappings1_20_1.Screen.RENDER.equals(method.name)
                    && MojangMappings1_20_1.Screen.RENDER_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new VarInsnNode(Opcodes.ILOAD, 2));
                insns.add(new VarInsnNode(Opcodes.ILOAD, 3));
                insns.add(new VarInsnNode(Opcodes.FLOAD, 4));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onScreenRender",
                        "(Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/client/gui/GuiGraphics;IIF)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected render hook into Screen.render()");
            }
            if (MojangMappings1_20_1.Screen.INIT.equals(method.name)
                    && MojangMappings1_20_1.Screen.INIT_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onScreenInit",
                        "(Lnet/minecraft/client/gui/screens/Screen;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected init hook into Screen.init()");
            }
            if (MojangMappings1_20_1.Screen.ON_CLOSE.equals(method.name)
                    && MojangMappings1_20_1.Screen.ON_CLOSE_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onScreenClose",
                        "(Lnet/minecraft/client/gui/screens/Screen;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected close hook into Screen.onClose()");
            }
        }
        return modified;
    }

    public Set<String> getTransformedClasses() {
        return Collections.unmodifiableSet(transformedClasses);
    }
}
EOF

java -m jdk.compiler/com.sun.tools.javac.Main --add-modules java.instrument -source 17 -target 17 -Xlint:-options -nowarn \
  -d "build/classes/nova-adapter" \
  -cp "$ASM_CP_STAGE2" \
  /tmp/BytecodeTransformer.java || { echo "COMPILE FAILED: nova-adapter BytecodeTransformer"; exit 1; }

# Move the class file to the correct package directory
mkdir -p "build/classes/nova-adapter/dev/nova/adapter/transform"
mv "build/classes/nova-adapter/BytecodeTransformer.class" "build/classes/nova-adapter/dev/nova/adapter/transform/BytecodeTransformer.class"

# Stage 2b: Fix the class file package using ASM (since it was compiled without package)
cat > build/FixClassPackage.java << 'EOF'
import org.objectweb.asm.*;
import java.io.*;

public class FixClassPackage {
    public static void main(String[] args) throws Exception {
        String inputClass = args[0];
        String outputClass = args[1];
        String newClassName = args[2]; // e.g. "dev/nova/adapter/transform/BytecodeTransformer"

        ClassReader reader = new ClassReader(new FileInputStream(inputClass));
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);

        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                // Replace the class name with the new one
                super.visit(version, access, newClassName, signature, superName, interfaces);
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                return super.visitField(access, name, descriptor, signature, value);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return super.visitMethod(access, name, descriptor, signature, exceptions);
            }
        };

        reader.accept(cv, 0);
        byte[] bytes = writer.toByteArray();
        new FileOutputStream(outputClass).write(bytes);
        System.out.println("Fixed class package: " + newClassName);
    }
}
EOF

ASM_CP_ONLY=$(join_cp "build/libs/asm-9.7.jar" "build/libs/asm-commons-9.7.jar" "build/libs/asm-analysis-9.7.jar" "build/libs/asm-tree-9.7.jar" "build/libs/asm-util-9.7.jar")

mkdir -p "build/classes/tmp"
java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -Xlint:-options -nowarn \
  -cp "$ASM_CP_ONLY" \
  -d "build/classes/tmp" \
  build/FixClassPackage.java || { echo "COMPILE FAILED: FixClassPackage"; exit 1; }

java -cp "build/classes/tmp;$ASM_CP_ONLY" \
  FixClassPackage \
  "build/classes/nova-adapter/dev/nova/adapter/transform/BytecodeTransformer.class" \
  "build/classes/nova-adapter/dev/nova/adapter/transform/BytecodeTransformer.class" \
  dev/nova/adapter/transform/BytecodeTransformer || { echo "FAILED: FixClassPackage"; exit 1; }

# Stage 3: Compile NovaAgent and NovaAdapter (which depend on BytecodeTransformer)
JAVAC -d "build/classes/nova-adapter" -cp "$ASM_CP_STAGE2" \
  nova-adapter/src/main/java/dev/nova/adapter/agent/NovaAgent.java \
  nova-adapter/src/main/java/dev/nova/adapter/NovaAdapter.java \
  || { echo "COMPILE FAILED: nova-adapter (stage 3)"; exit 1; }

# Compile launcher and devtools
compile_module nova-launcher   nova-launcher/src/main/java
compile_module nova-devtools   nova-devtools/src/main/java

echo "BUILD OK -> build/classes"