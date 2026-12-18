package dev.nova.adapter.hooks;

import dev.nova.adapter.registry.RegistryManager;
import dev.nova.api.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Central hook receiver for Minecraft events.
 * Called by transformed bytecode in Minecraft classes.
 * Bridges Minecraft internals to Nova runtime.
 */
public final class NovaHooks {
    private static volatile ProgramHost programHost;
    private static volatile Consumer<String> logger;
    private static volatile ResourceManager resourceManager;
    private static final Map<UUID, NovaPlayerImpl> playerCache = new ConcurrentHashMap<>();
    private static final Map<String, NovaScreenWrapper> screenWrappers = new ConcurrentHashMap<>();

    private NovaHooks() {}

    public static void init(ProgramHost host, Consumer<String> log, ResourceManager resourceManager) {
        programHost = host;
        logger = log;
        NovaHooks.resourceManager = resourceManager;
        log("[NovaHooks] Initialized");
    }

    private static void log(String msg) {
        if (logger != null) logger.accept(msg);
        else System.out.println(msg);
    }

    private static EventBus eventBus() {
        return EventBus.getInstance();
    }

    private static void fireEvent(String eventName, Object... args) {
        // Fire through ProgramHost (for statically declared events)
        if (programHost != null) {
            programHost.fire(eventName, args);
        }
        // Fire through EventBus (for dynamic subscriptions)
        eventBus().fire(eventName, args);
    }

    // Call safePoint() to apply live reload patches
    private static void safePoint() {
        if (programHost != null) {
            programHost.safePoint();
        }
    }

    // ============================================================
    // TICK EVENTS
    // ============================================================

    /** Called from Minecraft.tick() on client */
    public static void onClientTick() {
        fireEvent("tick", System.currentTimeMillis());
        safePoint(); // Apply live reload patches
    }

    /** Called from MinecraftServer.tick() on server */
    public static void onServerTick() {
        fireEvent("server_tick", System.currentTimeMillis());
        safePoint(); // Apply live reload patches
    }

    // ============================================================
    // PLAYER EVENTS
    // ============================================================

    /** Called when a player joins (server-side) */
    public static void onPlayerJoin(Object serverPlayer) {
        if (programHost == null || serverPlayer == null) return;
        try {
            NovaPlayerImpl player = getOrCreatePlayer(serverPlayer);
            fireEvent("player_join", player);
            log("[NovaHooks] Player joined: " + player.name());
        } catch (Throwable t) {
            log("[NovaHooks] Error in player_join: " + t);
        }
    }

    /** Called when a player leaves (server-side) */
    public static void onPlayerLeave(Object serverPlayer) {
        if (programHost == null || serverPlayer == null) return;
        try {
            UUID uuid = getPlayerUUID(serverPlayer);
            NovaPlayerImpl player = playerCache.remove(uuid);
            if (player != null) {
                fireEvent("player_leave", player);
                log("[NovaHooks] Player left: " + player.name());
            }
        } catch (Throwable t) {
            log("[NovaHooks] Error in player_leave: " + t);
        }
    }

    /** Called when local player sends a message (client-side) */
    public static void onLocalPlayerMessage(Object localPlayer, Object component) {
        if (programHost == null) return;
        try {
            String message = getComponentString(component);
            NovaPlayerImpl player = getOrCreatePlayer(localPlayer);
            ChatEvent event = new ChatEvent("client_chat", player, message);
            fireEvent("client_chat", event);
            log("[NovaHooks] Local player message: " + message);
        } catch (Throwable t) {
            log("[NovaHooks] Error in local player message: " + t);
        }
    }

    /** Called when server player sends a message */
    public static void onServerPlayerMessage(Object serverPlayer, Object component) {
        if (programHost == null) return;
        try {
            String message = getComponentString(component);
            NovaPlayerImpl player = getOrCreatePlayer(serverPlayer);
            ChatEvent event = new ChatEvent("server_chat", player, message);
            fireEvent("server_chat", event);
            log("[NovaHooks] Server player message from " + player.name() + ": " + message);
        } catch (Throwable t) {
            log("[NovaHooks] Error in server player message: " + t);
        }
    }

    /** Called when server player heals */
    public static void onServerPlayerHeal(Object serverPlayer, float amount) {
        if (programHost == null) return;
        try {
            NovaPlayerImpl player = getOrCreatePlayer(serverPlayer);
            fireEvent("player_heal", player, amount);
            log("[NovaHooks] Player " + player.name() + " healed by " + amount);
        } catch (Throwable t) {
            log("[NovaHooks] Error in player heal: " + t);
        }
    }

    // ============================================================
    // BLOCK EVENTS
    // ============================================================

    /** Called when a block is broken (client-side) */
    public static void onClientBlockBreak(Object gameMode, Object blockPos) {
        if (programHost == null) return;
        try {
            NovaPlayerImpl player = getOrCreatePlayer(getPlayerFromGameMode(gameMode));
            BlockPos pos = getBlockPos(blockPos);
            fireEvent("block_break", player, pos);
        } catch (Throwable t) {
            log("[NovaHooks] Error in client block_break: " + t);
        }
    }

    /** Called when a block is broken (server-side) */
    public static void onServerBlockBreak(Object serverGameMode, Object blockPos) {
        if (programHost == null) return;
        try {
            NovaPlayerImpl player = getOrCreatePlayer(getPlayerFromGameMode(serverGameMode));
            BlockPos pos = getBlockPos(blockPos);
            fireEvent("block_break", player, pos);
        } catch (Throwable t) {
            log("[NovaHooks] Error in server block_break: " + t);
        }
    }

    /** Called when a block is placed via Item.useOn */
    public static void onBlockPlace(Object item, Object context) {
        if (programHost == null) return;
        try {
            Object player = getPlacerFromContext(context);
            if (player == null) return;
            NovaPlayerImpl novaPlayer = getOrCreatePlayer(player);
            BlockPos pos = getBlockPosFromContext(context);
            String blockId = getBlockIdFromItem(item);
            fireEvent("block_place", new BlockEvent("block_place", pos, blockId), novaPlayer);
        } catch (Throwable t) {
            log("[NovaHooks] Error in block_place: " + t);
        }
    }

    /** Called when a block is placed via Block.setPlacedBy */
    public static void onBlockPlacedBy(Object block, Object level, Object blockPos, Object blockState, Object livingEntity, Object itemStack) {
        if (programHost == null) return;
        try {
            if (!(livingEntity instanceof Object) || livingEntity == null) return;
            NovaPlayerImpl player = null;
            // Try to get player from livingEntity if it's a player
            try {
                player = getOrCreatePlayer(livingEntity);
            } catch (Throwable ignored) {}
            BlockPos pos = getBlockPos(blockPos);
            String blockId = getBlockId(block);
            fireEvent("block_place", new BlockEvent("block_place", pos, blockId), player);
        } catch (Throwable t) {
            log("[NovaHooks] Error in block_placed_by: " + t);
        }
    }

    // ============================================================
    // ENTITY EVENTS
    // ============================================================

    /** Called when an entity dies */
    public static void onEntityDeath(Object livingEntity, Object damageSource) {
        if (programHost == null) return;
        try {
            String entityId = getEntityId(livingEntity);
            fireEvent("entity_death", new EntityEvent("entity_death", entityId, livingEntity));
        } catch (Throwable t) {
            log("[NovaHooks] Error in entity_death: " + t);
        }
    }

    // ============================================================
    // SCREEN/GUI EVENTS
    // ============================================================

    /** Called when Minecraft changes screen */
    public static void onScreenChange(Object screen) {
        if (programHost == null) return;
        try {
            if (screen == null) {
                log("[NovaHooks] Screen closed");
                fireEvent("screen_close", new ScreenEvent("screen_close", null, null));
            } else {
                String screenClass = screen.getClass().getName();
                log("[NovaHooks] Screen opened: " + screenClass);
                fireEvent("screen_open", new ScreenEvent("screen_open", screenClass, screen));
            }
        } catch (Throwable t) {
            log("[NovaHooks] Error in screen change: " + t);
        }
    }

    /** Called when a screen initializes */
    public static void onScreenInit(Object screen) {
        if (screen == null) return;
        try {
            String screenClass = screen.getClass().getName();
            // Check if this is a Nova-created screen
            NovaScreenWrapper wrapper = screenWrappers.get(screenClass);
            if (wrapper != null) {
                wrapper.onInit(screen);
            }
        } catch (Throwable t) {
            log("[NovaHooks] Error in screen init: " + t);
        }
    }

    /** Called when a screen renders */
    public static void onScreenRender(Object screen, Object guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (screen == null) return;
        try {
            String screenClass = screen.getClass().getName();
            NovaScreenWrapper wrapper = screenWrappers.get(screenClass);
            if (wrapper != null) {
                wrapper.onRender(screen, guiGraphics, mouseX, mouseY, partialTick);
            }
        } catch (Throwable t) {
            log("[NovaHooks] Error in screen render: " + t);
        }
    }

    /** Called when a screen closes */
    public static void onScreenClose(Object screen) {
        if (screen == null) return;
        try {
            String screenClass = screen.getClass().getName();
            NovaScreenWrapper wrapper = screenWrappers.remove(screenClass);
            if (wrapper != null) {
                wrapper.onClose(screen);
            }
        } catch (Throwable t) {
            log("[NovaHooks] Error in screen close: " + t);
        }
    }

    // ============================================================
    // REGISTRY EVENTS
    // ============================================================

    /** Called after Minecraft's Bootstrap.bootStrap() completes.
     * This is the safe point to register custom blocks, items, and creative tabs. */
    public static void onRegistriesReady() {
        if (programHost == null) return;
        try {
            log("[NovaHooks] Registries ready - registering Nova content");
            fireEvent("registries_ready");
            // Also register all content in Minecraft registries via RegistryManager
            RegistryManager.onRegistriesReady();
        } catch (Throwable t) {
            log("[NovaHooks] Error in registries_ready: " + t);
            t.printStackTrace();
        }
    }

    // ============================================================
    // RESOURCE EVENTS
    // ============================================================

    /** Called when Minecraft's resource packs reload (e.g., F3+T) */
    public static void onResourceReload() {
        if (programHost == null) return;
        try {
            log("[NovaHooks] Resource reload triggered");
            fireEvent("resource_reload");
            // Clear resource cache to force reload
            if (resourceManager != null) resourceManager.clearCache();
        } catch (Throwable t) {
            log("[NovaHooks] Error in resource_reload: " + t);
        }
    }

    /** Called when a resource pack is added/removed */
    public static void onResourcePackChange() {
        if (programHost == null) return;
        try {
            log("[NovaHooks] Resource pack change detected");
            fireEvent("resource_pack_change");
            if (resourceManager != null) resourceManager.clearCache();
        } catch (Throwable t) {
            log("[NovaHooks] Error in resource_pack_change: " + t);
        }
    }

    // ============================================================
    // EVENT CLASSES
    // ============================================================

    public static class BlockPos {
        public final int x, y, z;
        public BlockPos(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
        public int x() { return x; }
        public int y() { return y; }
        public int z() { return z; }
        @Override public String toString() { return "BlockPos(" + x + "," + y + "," + z + ")"; }
    }

    public static class BlockEvent {
        public final String type;
        public final BlockPos pos;
        public final String blockId;
        public BlockEvent(String type, BlockPos pos, String blockId) {
            this.type = type; this.pos = pos; this.blockId = blockId;
        }
        public String type() { return type; }
        public BlockPos pos() { return pos; }
        public String blockId() { return blockId; }
    }

    public static class EntityEvent {
        public final String type;
        public final String entityId;
        public final Object minecraftEntity;
        public EntityEvent(String type, String entityId, Object minecraftEntity) {
            this.type = type; this.entityId = entityId; this.minecraftEntity = minecraftEntity;
        }
        public String type() { return type; }
        public String entityId() { return entityId; }
        public Object minecraftEntity() { return minecraftEntity; }
    }

    public static class ChatEvent {
        public final String type;
        public final NovaPlayer player;
        public final String message;
        public ChatEvent(String type, NovaPlayer player, String message) {
            this.type = type; this.player = player; this.message = message;
        }
        public String type() { return type; }
        public NovaPlayer player() { return player; }
        public String message() { return message; }
    }

    public static class ScreenEvent {
        public final String type;
        public final String screenClass;
        public final Object screen;
        public ScreenEvent(String type, String screenClass, Object screen) {
            this.type = type; this.screenClass = screenClass; this.screen = screen;
        }
        public String type() { return type; }
        public String screenClass() { return screenClass; }
        public Object screen() { return screen; }
    }

    /** Register a custom screen wrapper for Nova GUI system */
    public static void registerScreenWrapper(String screenClass, NovaScreenWrapper wrapper) {
        screenWrappers.put(screenClass, wrapper);
    }

    /** Unregister a screen wrapper */
    public static void unregisterScreenWrapper(String screenClass) {
        screenWrappers.remove(screenClass);
    }

    // ============================================================
    // INTERNAL HELPERS
    // ============================================================

    private static NovaPlayerImpl getOrCreatePlayer(Object minecraftPlayer) {
        UUID uuid = getPlayerUUID(minecraftPlayer);
        return playerCache.computeIfAbsent(uuid, k -> new NovaPlayerImpl(minecraftPlayer));
    }

    private static UUID getPlayerUUID(Object player) {
        try {
            return (UUID) player.getClass().getMethod("getUUID").invoke(player);
        } catch (Throwable t) {
            return UUID.randomUUID();
        }
    }

    private static String getComponentString(Object component) {
        try {
            return (String) component.getClass().getMethod("getString").invoke(component);
        } catch (Throwable t) {
            return component.toString();
        }
    }

    // ============================================================
    // BLOCK/ENTITY HELPERS
    // ============================================================

    private static Object getPlayerFromGameMode(Object gameMode) {
        try {
            // GameMode has a 'player' field
            return gameMode.getClass().getField("player").get(gameMode);
        } catch (Throwable t) {
            return null;
        }
    }

    private static BlockPos getBlockPos(Object blockPos) {
        try {
            int x = (int) blockPos.getClass().getMethod("getX").invoke(blockPos);
            int y = (int) blockPos.getClass().getMethod("getY").invoke(blockPos);
            int z = (int) blockPos.getClass().getMethod("getZ").invoke(blockPos);
            return new BlockPos(x, y, z);
        } catch (Throwable t) {
            return new BlockPos(0, 0, 0);
        }
    }

    private static Object getPlacerFromContext(Object context) {
        try {
            // BlockPlaceContext has getPlayer()
            return context.getClass().getMethod("getPlayer").invoke(context);
        } catch (Throwable t) {
            return null;
        }
    }

    private static BlockPos getBlockPosFromContext(Object context) {
        try {
            // BlockPlaceContext has getClickedPos()
            Object pos = context.getClass().getMethod("getClickedPos").invoke(context);
            return getBlockPos(pos);
        } catch (Throwable t) {
            return new BlockPos(0, 0, 0);
        }
    }

    private static String getBlockIdFromItem(Object item) {
        try {
            // Item has getDescriptionId()
            return (String) item.getClass().getMethod("getDescriptionId").invoke(item);
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static String getBlockId(Object block) {
        try {
            return (String) block.getClass().getMethod("getDescriptionId").invoke(block);
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static String getEntityId(Object entity) {
        try {
            // Entity has getType() which returns EntityType, which has getDescriptionId()
            Object type = entity.getClass().getMethod("getType").invoke(entity);
            return (String) type.getClass().getMethod("getDescriptionId").invoke(type);
        } catch (Throwable t) {
            return "unknown";
        }
    }

    // ============================================================
    // NovaPlayer IMPLEMENTATION
    // ============================================================

    private static class NovaPlayerImpl implements NovaPlayer {
        private final Object minecraftPlayer;
        private final String name;
        private final UUID uuid;

        NovaPlayerImpl(Object player) {
            this.minecraftPlayer = player;
            this.uuid = getPlayerUUID(player);
            this.name = getPlayerName(player);
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public double health() {
            try {
                return (double) minecraftPlayer.getClass().getMethod("getHealth").invoke(minecraftPlayer);
            } catch (Throwable t) {
                return 20.0;
            }
        }

        @Override
        public void sendMessage(String message) {
            try {
                Class<?> componentClass = Class.forName("net.minecraft.network.chat.Component");
                Object component = componentClass.getMethod("literal", String.class).invoke(null, message);
                minecraftPlayer.getClass().getMethod("sendSystemMessage", componentClass).invoke(minecraftPlayer, component);
            } catch (Throwable t) {
                log("[NovaHooks] Failed to send message: " + t);
            }
        }

        @Override
        public void heal(double amount) {
            try {
                minecraftPlayer.getClass().getMethod("heal", float.class).invoke(minecraftPlayer, (float) amount);
            } catch (Throwable t) {
                log("[NovaHooks] Failed to heal: " + t);
            }
        }

        private String getPlayerName(Object player) {
            try {
                Object component = player.getClass().getMethod("getName").invoke(player);
                return getComponentString(component);
            } catch (Throwable t) {
                return "Unknown";
            }
        }
    }

    // ============================================================
    // SCREEN WRAPPER INTERFACE
    // ============================================================

    public interface NovaScreenWrapper {
        void onInit(Object screen);
        void onRender(Object screen, Object guiGraphics, int mouseX, int mouseY, float partialTick);
        void onClose(Object screen);
    }
}
