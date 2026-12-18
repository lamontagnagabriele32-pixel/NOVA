package dev.nova.adapter.transform;

import dev.nova.adapter.mappings.MojangMappings1_20_1;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.AdviceAdapter;
import org.objectweb.asm.tree.*;
import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.*;
import java.util.function.Consumer;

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
                case "net/minecraft/core/Bootstrap":
                    modified |= transformBootstrap(node);
                    break;
                case "net/minecraft/client/GameMode":
                    modified |= transformGameMode(node);
                    break;
                case "net/minecraft/server/level/ServerGameMode":
                    modified |= transformServerGameMode(node);
                    break;
                case "net/minecraft/world/item/Item":
                    modified |= transformItem(node);
                    break;
                case "net/minecraft/world/level/block/Block":
                    modified |= transformBlock(node);
                    break;
                case "net/minecraft/world/entity/LivingEntity":
                    modified |= transformLivingEntity(node);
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
                // Inject call to NovaHooks.onClientTick() at the beginning of tick()
                InsnList insns = new InsnList();
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onClientTick", "()V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected tick hook into Minecraft.tick()");
            }
            // Also hook setScreen for GUI integration
            if (MojangMappings1_20_1.Minecraft.SET_SCREEN.equals(method.name)
                    && MojangMappings1_20_1.Minecraft.SET_SCREEN_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                // Load screen argument (index 1 since this is instance method)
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
            // Hook sendSystemMessage for chat messages
            if (MojangMappings1_20_1.LocalPlayer.SEND_MESSAGE.equals(method.name)
                    && MojangMappings1_20_1.LocalPlayer.SEND_MESSAGE_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                // Load 'this' (LocalPlayer) and message argument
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
            // Hook sendSystemMessage for server player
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
            // Hook heal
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
            // Hook player join - when a player is added to the list
            // We'll look for methods that add players
            if ("addPlayer".equals(method.name) || "placeNewPlayer".equals(method.name)) {
                InsnList insns = new InsnList();
                // Load the player (first argument after 'this')
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onPlayerJoin",
                        "(Lnet/minecraft/server/level/ServerPlayer;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected player join hook into PlayerList." + method.name + "()");
            }
            // Hook player leave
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
            // Hook server tick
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
            // Hook render for custom GUI rendering
            if (MojangMappings1_20_1.Screen.RENDER.equals(method.name)
                    && MojangMappings1_20_1.Screen.RENDER_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                // Load guiGraphics, mouseX, mouseY, partialTick
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0)); // this (Screen)
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1)); // GuiGraphics
                insns.add(new VarInsnNode(Opcodes.ILOAD, 2)); // mouseX
                insns.add(new VarInsnNode(Opcodes.ILOAD, 3)); // mouseY
                insns.add(new VarInsnNode(Opcodes.FLOAD, 4)); // partialTick
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onScreenRender",
                        "(Lnet/minecraft/client/gui/screens/Screen;Lnet/minecraft/client/gui/GuiGraphics;IIF)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected render hook into Screen.render()");
            }
            // Hook init for GUI setup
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
            // Hook onClose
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

    private boolean transformGameMode(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            // Hook destroyBlock for client-side block breaking
            if (MojangMappings1_20_1.GameMode.DESTROY_BLOCK.equals(method.name)
                    && MojangMappings1_20_1.GameMode.DESTROY_BLOCK_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                // Load 'this' (GameMode) and blockPos argument
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onClientBlockBreak",
                        "(Lnet/minecraft/client/GameMode;Lnet/minecraft/core/BlockPos;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected block break hook into GameMode.destroyBlock()");
            }
        }
        return modified;
    }

    private boolean transformServerGameMode(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            // Hook destroyBlock for server-side block breaking
            if (MojangMappings1_20_1.ServerGameMode.DESTROY_BLOCK.equals(method.name)
                    && MojangMappings1_20_1.ServerGameMode.DESTROY_BLOCK_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onServerBlockBreak",
                        "(Lnet/minecraft/server/level/ServerGameMode;Lnet/minecraft/core/BlockPos;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected block break hook into ServerGameMode.destroyBlock()");
            }
        }
        return modified;
    }

    private boolean transformItem(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            // Hook useOn for block placing
            if (MojangMappings1_20_1.Item.USE_ON.equals(method.name)
                    && MojangMappings1_20_1.Item.USE_ON_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                // Load 'this' (Item) and BlockPlaceContext argument
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onBlockPlace",
                        "(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/context/BlockPlaceContext;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected block place hook into Item.useOn()");
            }
        }
        return modified;
    }

    private boolean transformBlock(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            // Hook setPlacedBy for block placed by entity
            if (MojangMappings1_20_1.Block.ON_PLACE.equals(method.name)
                    && MojangMappings1_20_1.Block.ON_PLACE_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                // Load 'this' (Block), level, pos, state, livingEntity, itemStack
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 2));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 3));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 4));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 5));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onBlockPlacedBy",
                        "(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected block placed hook into Block.setPlacedBy()");
            }
        }
        return modified;
    }

    private boolean transformLivingEntity(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            // Hook die for entity death
            if (MojangMappings1_20_1.LivingEntity.DIE.equals(method.name)
                    && MojangMappings1_20_1.LivingEntity.DIE_DESC.equals(method.desc)) {
                InsnList insns = new InsnList();
                // Load 'this' (LivingEntity) and DamageSource argument
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 1));
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onEntityDeath",
                        "(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesources/DamageSource;)V", false));
                method.instructions.insert(insns);
                modified = true;
                System.out.println("[NovaAdapter] Injected entity death hook into LivingEntity.die()");
            }
        }
        return modified;
    }

    private boolean transformBootstrap(ClassNode node) {
        boolean modified = false;
        for (MethodNode method : node.methods) {
            if (MojangMappings1_20_1.Bootstrap.BOOTSTRAP.equals(method.name)
                    && MojangMappings1_20_1.Bootstrap.BOOTSTRAP_DESC.equals(method.desc)) {
                // Inject call to NovaHooks.onRegistriesReady() at the end of bootstrap
                InsnList insns = new InsnList();
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, NOVA_HOOKS_CLASS, "onRegistriesReady", "()V", false));
                // Insert before the return
                AbstractInsnNode returnInsn = method.instructions.getLast();
                while (returnInsn != null && returnInsn.getOpcode() != Opcodes.RETURN) {
                    returnInsn = returnInsn.getPrevious();
                }
                if (returnInsn != null) {
                    method.instructions.insertBefore(returnInsn, insns);
                } else {
                    method.instructions.add(insns);
                }
                modified = true;
                System.out.println("[NovaAdapter] Injected registry ready hook into Bootstrap.bootStrap()");
            }
        }
        return modified;
    }
}
