package dev.nova.adapter.mappings;

import java.util.*;

public final class MojangMappings1_20_1 {
    private MojangMappings1_20_1() {}

    public static final String PKG_MINECRAFT = "net.minecraft";
    public static final String PKG_CLIENT = "net.minecraft.client";
    public static final String PKG_SERVER = "net.minecraft.server";
    public static final String PKG_WORLD = "net.minecraft.world";
    public static final String PKG_ENTITY = "net.minecraft.world.entity";
    public static final String PKG_ITEM = "net.minecraft.world.item";
    public static final String PKG_BLOCK = "net.minecraft.world.level.block";
    public static final String PKG_LEVEL = "net.minecraft.world.level";
    public static final String PKG_NETWORK = "net.minecraft.network";
    public static final String PKG_EVENTS = "net.minecraftforge.event";
    public static final String PKG_RENDER = "net.minecraft.client.renderer";

    public static final class Minecraft {
        public static final String CLASS = "net.minecraft.client.Minecraft";
        public static final String GET_INSTANCE = "getInstance";
        public static final String GET_INSTANCE_DESC = "()Lnet/minecraft/client/Minecraft;";
        public static final String PLAYER = "player";
        public static final String PLAYER_DESC = "Lnet/minecraft/client/player/LocalPlayer;";
        public static final String LEVEL = "level";
        public static final String LEVEL_DESC = "Lnet/minecraft/client/multiplayer/ClientLevel;";
        public static final String GAME_RENDERER = "gameRenderer";
        public static final String GAME_RENDERER_DESC = "Lnet/minecraft/client/renderer/GameRenderer;";
        public static final String SCREEN = "screen";
        public static final String SCREEN_DESC = "Lnet/minecraft/client/gui/screens/Screen;";
        public static final String SET_SCREEN = "setScreen";
        public static final String SET_SCREEN_DESC = "(Lnet/minecraft/client/gui/screens/Screen;)V";
        public static final String TICK = "tick";
        public static final String TICK_DESC = "()V";
    }

    public static final class LocalPlayer {
        public static final String CLASS = "net.minecraft.client.player.LocalPlayer";
        public static final String GET_NAME = "getName";
        public static final String GET_NAME_DESC = "()Lnet/minecraft/network/chat/Component;";
        public static final String GET_UUID = "getUUID";
        public static final String GET_UUID_DESC = "()Ljava/util/UUID;";
        public static final String HEAL = "heal";
        public static final String HEAL_DESC = "(F)V";
        public static final String SEND_MESSAGE = "sendSystemMessage";
        public static final String SEND_MESSAGE_DESC = "(Lnet/minecraft/network/chat/Component;)V";
        public static final String LEVEL = "level";
        public static final String LEVEL_DESC = "Lnet/minecraft/client/multiplayer/ClientLevel;";
    }

    public static final class ClientLevel {
        public static final String CLASS = "net.minecraft.client.multiplayer.ClientLevel";
        public static final String PLAYERS = "players";
        public static final String PLAYERS_DESC = "Ljava/util/List;";
        public static final String GET_PLAYERS = "getPlayers";
        public static final String GET_PLAYERS_DESC = "()Ljava/util/List;";
        public static final String TICK = "tick";
        public static final String TICK_DESC = "(Z)V";
    }

    public static final class ItemStack {
        public static final String CLASS = "net.minecraft.world.item.ItemStack";
        public static final String EMPTY = "EMPTY";
        public static final String EMPTY_DESC = "Lnet/minecraft/world/item/ItemStack;";
        public static final String GET_ITEM = "getItem";
        public static final String GET_ITEM_DESC = "()Lnet/minecraft/world/item/Item;";
        public static final String GET_COUNT = "getCount";
        public static final String GET_COUNT_DESC = "()I";
        public static final String SET_COUNT = "setCount";
        public static final String SET_COUNT_DESC = "(I)V";
        public static final String IS_EMPTY = "isEmpty";
        public static final String IS_EMPTY_DESC = "()Z";
    }

    public static final class Item {
        public static final String CLASS = "net.minecraft.world.item.Item";
        public static final String PROPERTIES = "Properties";
        public static final String PROPERTIES_CLASS = "net.minecraft.world.item.Item$Properties";
        public static final String PROPERTIES_STACKS_TO = "stacksTo";
        public static final String PROPERTIES_STACKS_TO_DESC = "(I)Lnet/minecraft/world/item/Item$Properties;";
        public static final String PROPERTIES_RARITY = "rarity";
        public static final String PROPERTIES_RARITY_DESC = "(Lnet/minecraft/world/item/Rarity;)Lnet/minecraft/world/item/Item$Properties;";
        public static final String PROPERTIES_FOOD = "food";
        public static final String PROPERTIES_FOOD_DESC = "(Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/Item$Properties;";
        public static final String GET_DESCRIPTION_ID = "getDescriptionId";
        public static final String GET_DESCRIPTION_ID_DESC = "()Ljava/lang/String;";
        public static final String USE_ON = "useOn";
        public static final String USE_ON_DESC = "(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;";
    }

    public static final class Block {
        public static final String CLASS = "net.minecraft.world.level.block.Block";
        public static final String PROPERTIES = "Properties";
        public static final String PROPERTIES_CLASS = "net.minecraft.world.level.block.state.BlockBehaviour$Properties";
        public static final String PROPERTIES_OF = "of";
        public static final String PROPERTIES_OF_DESC = "(Lnet/minecraft/world/level/material/MapColor;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String PROPERTIES_STRENGTH = "strength";
        public static final String PROPERTIES_STRENGTH_DESC = "(FF)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String PROPERTIES_LIGHT_LEVEL = "lightLevel";
        public static final String PROPERTIES_LIGHT_LEVEL_DESC = "(Ljava/util/function/ToIntFunction;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String PROPERTIES_SOUND = "sound";
        public static final String PROPERTIES_SOUND_DESC = "(Lnet/minecraft/world/level/block/SoundType;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String GET_DESCRIPTION_ID = "getDescriptionId";
        public static final String GET_DESCRIPTION_ID_DESC = "()Ljava/lang/String;";
        public static final String ON_PLACE = "setPlacedBy";
        public static final String ON_PLACE_DESC = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V";
    }

    public static final class BlockState {
        public static final String CLASS = "net.minecraft.world.level.block.state.BlockState";
        public static final String GET_BLOCK = "getBlock";
        public static final String GET_BLOCK_DESC = "()Lnet/minecraft/world/level/block/Block;";
    }

    public static final class Level {
        public static final String CLASS = "net.minecraft.world.level.Level";
        public static final String PLAYERS = "players";
        public static final String PLAYERS_DESC = "Ljava/util/List;";
        public static final String GET_PLAYERS = "getPlayers";
        public static final String GET_PLAYERS_DESC = "()Ljava/util/List;";
        public static final String ADD_ENTITY = "addFreshEntity";
        public static final String ADD_ENTITY_DESC = "(Lnet/minecraft/world/entity/Entity;)Z";
        public static final String IS_CLIENT_SIDE = "isClientSide";
        public static final String IS_CLIENT_SIDE_DESC = "()Z";
    }

    public static final class ServerLevel {
        public static final String CLASS = "net.minecraft.server.level.ServerLevel";
        public static final String GET_SERVER = "getServer";
        public static final String GET_SERVER_DESC = "()Lnet/minecraft/server/MinecraftServer;";
    }

    public static final class MinecraftServer {
        public static final String CLASS = "net.minecraft.server.MinecraftServer";
        public static final String GET_PLAYER_LIST = "getPlayerList";
        public static final String GET_PLAYER_LIST_DESC = "()Lnet/minecraft/server/players/PlayerList;";
        public static final String SUBMIT = "submit";
        public static final String SUBMIT_DESC = "(Ljava/lang/Runnable;)V";
        public static final String OVERWORLD = "overworld";
        public static final String OVERWORLD_DESC = "()Lnet/minecraft/server/level/ServerLevel;";
    }

    public static final class PlayerList {
        public static final String CLASS = "net.minecraft.server.players.PlayerList";
        public static final String GET_PLAYERS = "getPlayers";
        public static final String GET_PLAYERS_DESC = "()Ljava/util/List;";
        public static final String BROADCAST_MESSAGE = "broadcastSystemMessage";
        public static final String BROADCAST_MESSAGE_DESC = "(Lnet/minecraft/network/chat/Component;Z)V";
    }

    public static final class ServerPlayer {
        public static final String CLASS = "net.minecraft.server.level.ServerPlayer";
        public static final String GET_NAME = "getName";
        public static final String GET_NAME_DESC = "()Lnet/minecraft/network/chat/Component;";
        public static final String GET_UUID = "getUUID";
        public static final String GET_UUID_DESC = "()Ljava/util/UUID;";
        public static final String HEAL = "heal";
        public static final String HEAL_DESC = "(F)V";
        public static final String SEND_SYSTEM_MESSAGE = "sendSystemMessage";
        public static final String SEND_SYSTEM_MESSAGE_DESC = "(Lnet/minecraft/network/chat/Component;)V";
        public static final String CONNECTION = "connection";
        public static final String CONNECTION_DESC = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;";
    }

    public static final class Component {
        public static final String CLASS = "net.minecraft.network.chat.Component";
        public static final String LITERAL = "literal";
        public static final String LITERAL_DESC = "(Ljava/lang/String;)Lnet/minecraft/network/chat/Component;";
        public static final String EMPTY = "empty";
        public static final String EMPTY_DESC = "()Lnet/minecraft/network/chat/Component;";
        public static final String GET_STRING = "getString";
        public static final String GET_STRING_DESC = "()Ljava/lang/String;";
    }

    public static final class Registry {
        public static final String CLASS = "net.minecraft.core.registry.Registries";
        public static final String ITEM = "ITEM";
        public static final String ITEM_DESC = "Lnet/minecraft/core/Registry;";
        public static final String BLOCK = "BLOCK";
        public static final String BLOCK_DESC = "Lnet/minecraft/core/Registry;";
        public static final String ENTITY_TYPE = "ENTITY_TYPE";
        public static final String ENTITY_TYPE_DESC = "Lnet/minecraft/core/Registry;";
        public static final String CREATIVE_MODE_TAB = "CREATIVE_MODE_TAB";
        public static final String CREATIVE_MODE_TAB_DESC = "Lnet/minecraft/core/Registry;";
    }

    public static final class BuiltInRegistries {
        public static final String CLASS = "net.minecraft.core.registries.BuiltInRegistries";
        public static final String ITEM = "ITEM";
        public static final String ITEM_DESC = "Lnet/minecraft/core/Registry;";
        public static final String BLOCK = "BLOCK";
        public static final String BLOCK_DESC = "Lnet/minecraft/core/Registry;";
        public static final String ENTITY_TYPE = "ENTITY_TYPE";
        public static final String ENTITY_TYPE_DESC = "Lnet/minecraft/core/Registry;";
        public static final String CREATIVE_MODE_TAB = "CREATIVE_MODE_TAB";
        public static final String CREATIVE_MODE_TAB_DESC = "Lnet/minecraft/core/Registry;";
    }

    public static final class Registries {
        public static final String CLASS = "net.minecraft.core.registry.Registries";
        public static final String ITEM = "ITEM";
        public static final String ITEM_DESC = "Lnet/minecraft/core/Registry;";
        public static final String BLOCK = "BLOCK";
        public static final String BLOCK_DESC = "Lnet/minecraft/core/Registry;";
        public static final String ENTITY_TYPE = "ENTITY_TYPE";
        public static final String ENTITY_TYPE_DESC = "Lnet/minecraft/core/Registry;";
        public static final String CREATIVE_MODE_TAB = "CREATIVE_MODE_TAB";
        public static final String CREATIVE_MODE_TAB_DESC = "Lnet/minecraft/core/Registry;";
    }

    public static final class RegistryGeneric {
        public static final String CLASS = "net.minecraft.core.Registry";
        public static final String REGISTER = "register";
        public static final String REGISTER_DESC = "(Lnet/minecraft/core/Holder$Owner;Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;";
        public static final String REGISTER_KEY = "register";
        public static final String REGISTER_KEY_DESC = "(Lnet/minecraft/resources/ResourceKey;Ljava/lang/Object;)Ljava/lang/Object;";
    }

    public static final class Bootstrap {
        public static final String CLASS = "net.minecraft.core.Bootstrap";
        public static final String BOOTSTRAP = "bootStrap";
        public static final String BOOTSTRAP_DESC = "()V";
    }

    public static final class ItemProperties {
        public static final String CLASS = "net.minecraft.world.item.Item$Properties";
        public static final String STACKS_TO = "stacksTo";
        public static final String STACKS_TO_DESC = "(I)Lnet/minecraft/world/item/Item$Properties;";
        public static final String RARITY = "rarity";
        public static final String RARITY_DESC = "(Lnet/minecraft/world/item/Rarity;)Lnet/minecraft/world/item/Item$Properties;";
        public static final String FIRE_RESISTANT = "fireResistant";
        public static final String FIRE_RESISTANT_DESC = "()Lnet/minecraft/world/item/Item$Properties;";
    }

    public static final class BlockBehaviourProperties {
        public static final String CLASS = "net.minecraft.world.level.block.state.BlockBehaviour$Properties";
        public static final String OF = "of";
        public static final String OF_DESC = "(Lnet/minecraft/world/level/material/MapColor;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String STRENGTH = "strength";
        public static final String STRENGTH_DESC = "(FF)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String LIGHT_LEVEL = "lightLevel";
        public static final String LIGHT_LEVEL_DESC = "(Ljava/util/function/ToIntFunction;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String SOUND = "sound";
        public static final String SOUND_DESC = "(Lnet/minecraft/world/level/block/SoundType;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String REQUIRES_CORRECT_TOOL_FOR_DROPS = "requiresCorrectToolForDrops";
        public static final String REQUIRES_CORRECT_TOOL_FOR_DROPS_DESC = "()Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String NO_COLLISION = "noCollission";
        public static final String NO_COLLISION_DESC = "()Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String NO_OCCLUSION = "noOcclusion";
        public static final String NO_OCCLUSION_DESC = "()Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String IS_REDSTONE_CONDUCTOR = "isRedstoneConductor";
        public static final String IS_REDSTONE_CONDUCTOR_DESC = "(Ljava/util/function/BiPredicate;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String IS_SUFFOCATING = "isSuffocating";
        public static final String IS_SUFFOCATING_DESC = "(Ljava/util/function/BiPredicate;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
        public static final String IS_VIEW_BLOCKING = "isViewBlocking";
        public static final String IS_VIEW_BLOCKING_DESC = "(Ljava/util/function/BiPredicate;)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
    }

    public static final class MapColor {
        public static final String CLASS = "net.minecraft.world.level.material.MapColor";
        public static final String NONE = "NONE";
        public static final String NONE_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String STONE = "STONE";
        public static final String STONE_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String GRASS = "GRASS";
        public static final String GRASS_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String DIRT = "DIRT";
        public static final String DIRT_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String WOOD = "WOOD";
        public static final String WOOD_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String METAL = "METAL";
        public static final String METAL_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String SAND = "SAND";
        public static final String SAND_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String SNOW = "SNOW";
        public static final String SNOW_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String CLAY = "CLAY";
        public static final String CLAY_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String DIRT_LIGHT = "DIRT_LIGHT";
        public static final String DIRT_LIGHT_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String GOLD = "GOLD";
        public static final String GOLD_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String QUARTZ = "QUARTZ";
        public static final String QUARTZ_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_LIGHT_GRAY = "COLOR_LIGHT_GRAY";
        public static final String COLOR_LIGHT_GRAY_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_GRAY = "COLOR_GRAY";
        public static final String COLOR_GRAY_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_BLACK = "COLOR_BLACK";
        public static final String COLOR_BLACK_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_RED = "COLOR_RED";
        public static final String COLOR_RED_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_GREEN = "COLOR_GREEN";
        public static final String COLOR_GREEN_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_BROWN = "COLOR_BROWN";
        public static final String COLOR_BROWN_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_BLUE = "COLOR_BLUE";
        public static final String COLOR_BLUE_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_PURPLE = "COLOR_PURPLE";
        public static final String COLOR_PURPLE_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_CYAN = "COLOR_CYAN";
        public static final String COLOR_CYAN_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_LIGHT_BLUE = "COLOR_LIGHT_BLUE";
        public static final String COLOR_LIGHT_BLUE_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_YELLOW = "COLOR_YELLOW";
        public static final String COLOR_YELLOW_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_WHITE = "COLOR_WHITE";
        public static final String COLOR_WHITE_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_ORANGE = "COLOR_ORANGE";
        public static final String COLOR_ORANGE_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_MAGENTA = "COLOR_MAGENTA";
        public static final String COLOR_MAGENTA_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String COLOR_PINK = "COLOR_PINK";
        public static final String COLOR_PINK_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String EMERALD = "EMERALD";
        public static final String EMERALD_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String DIAMOND = "DIAMOND";
        public static final String DIAMOND_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String LAPIS = "LAPIS";
        public static final String LAPIS_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String REDSTONE = "REDSTONE";
        public static final String REDSTONE_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String NETHER = "NETHER";
        public static final String NETHER_DESC = "Lnet/minecraft/world/level/material/MapColor;";
        public static final String END = "END";
        public static final String END_DESC = "Lnet/minecraft/world/level/material/MapColor;";
    }

    public static final class SoundType {
        public static final String CLASS = "net.minecraft.world.level.block.SoundType";
        public static final String STONE = "STONE";
        public static final String STONE_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String WOOD = "WOOD";
        public static final String WOOD_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String GRAVEL = "GRAVEL";
        public static final String GRAVEL_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String GRASS = "GRASS";
        public static final String GRASS_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String SAND = "SAND";
        public static final String SAND_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String SNOW = "SNOW";
        public static final String SNOW_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String METAL = "METAL";
        public static final String METAL_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String GLASS = "GLASS";
        public static final String GLASS_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String WOOL = "WOOL";
        public static final String WOOL_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String SLIME = "SLIME_BLOCK";
        public static final String SLIME_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String HONEY = "HONEY_BLOCK";
        public static final String HONEY_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String WET_GRASS = "WET_GRASS";
        public static final String WET_GRASS_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String LILY_PAD = "LILY_PAD";
        public static final String LILY_PAD_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String NETHER_WART = "NETHER_WART";
        public static final String NETHER_WART_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String SCULK = "SCULK_BLOCK";
        public static final String SCULK_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String AMETHYST = "AMETHYST_BLOCK";
        public static final String AMETHYST_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String COPPER = "COPPER";
        public static final String COPPER_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String COPPER_GRATE = "COPPER_GRATE";
        public static final String COPPER_GRATE_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String TUFF = "TUFF";
        public static final String TUFF_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String SCULK_VEIN = "SCULK_VEIN";
        public static final String SCULK_VEIN_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String MANGROVE_WOOD = "MANGROVE_WOOD";
        public static final String MANGROVE_WOOD_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String CHERRY_WOOD = "CHERRY_WOOD";
        public static final String CHERRY_WOOD_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String BAMBOO_WOOD = "BAMBOO_WOOD";
        public static final String BAMBOO_WOOD_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String BAMBOO = "BAMBOO";
        public static final String BAMBOO_DESC = "Lnet/minecraft/world/level/block/SoundType;";
        public static final String HANGING_SIGNS = "HANGING_SIGNS";
        public static final String HANGING_SIGNS_DESC = "Lnet/minecraft/world/level/block/SoundType;";
    }

    public static final class CreativeModeTab {
        public static final String CLASS = "net.minecraft.world.item.CreativeModeTab";
        public static final String BUILDER = "Builder";
        public static final String BUILDER_CLASS = "net.minecraft.world.item.CreativeModeTab$Builder";
        public static final String BUILDER_CREATE = "create";
        public static final String BUILDER_CREATE_DESC = "()Lnet/minecraft/world/item/CreativeModeTab$Builder;";
        public static final String BUILDER_TITLE = "title";
        public static final String BUILDER_TITLE_DESC = "(Lnet/minecraft/network/chat/Component;)Lnet/minecraft/world/item/CreativeModeTab$Builder;";
        public static final String BUILDER_ICON = "icon";
        public static final String BUILDER_ICON_DESC = "(Ljava/util/function/Supplier;)Lnet/minecraft/world/item/CreativeModeTab$Builder;";
        public static final String BUILDER_DISPLAY_ITEMS = "displayItems";
        public static final String BUILDER_DISPLAY_ITEMS_DESC = "(Lnet/minecraft/world/item/CreativeModeTab$Output;)Lnet/minecraft/world/item/CreativeModeTab$Builder;";
        public static final String BUILDER_BUILD = "build";
        public static final String BUILDER_BUILD_DESC = "()Lnet/minecraft/world/item/CreativeModeTab;";
        public static final String TABS = "TABS";
        public static final String TABS_DESC = "Lnet/minecraft/core/Registry;";
    }

    public static final class CreativeModeTabOutput {
        public static final String CLASS = "net.minecraft.world.item.CreativeModeTab$Output";
        public static final String ACCEPT = "accept";
        public static final String ACCEPT_DESC = "(Lnet/minecraft/world/item/Item;)V";
    }

    public static final class BlockItem {
        public static final String CLASS = "net.minecraft.world.item.BlockItem";
        public static final String CONSTRUCTOR = "<init>";
        public static final String CONSTRUCTOR_DESC = "(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/item/Item$Properties;)V";
    }

    public static final class BlockItemUseContext {
        public static final String CLASS = "net.minecraft.world.item.context.BlockPlaceContext";
    }

    public static final class ResourceLocation {
        public static final String CLASS = "net.minecraft.resources.ResourceLocation";
        public static final String CONSTRUCTOR = "<init>";
        public static final String CONSTRUCTOR_DESC = "(Ljava/lang/String;)V";
        public static final String TRY_PARSE = "tryParse";
        public static final String TRY_PARSE_DESC = "(Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;";
        public static final String TO_STRING = "toString";
        public static final String TO_STRING_DESC = "()Ljava/lang/String;";
    }

    public static final class ResourceKey {
        public static final String CLASS = "net.minecraft.resources.ResourceKey";
        public static final String CREATE = "create";
        public static final String CREATE_DESC = "(Lnet/minecraft/core/Registry;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/resources/ResourceKey;";
    }

    public static final class Rarity {
        public static final String CLASS = "net.minecraft.world.item.Rarity";
        public static final String COMMON = "COMMON";
        public static final String COMMON_DESC = "Lnet/minecraft/world/item/Rarity;";
        public static final String UNCOMMON = "UNCOMMON";
        public static final String UNCOMMON_DESC = "Lnet/minecraft/world/item/Rarity;";
        public static final String RARE = "RARE";
        public static final String RARE_DESC = "Lnet/minecraft/world/item/Rarity;";
        public static final String EPIC = "EPIC";
        public static final String EPIC_DESC = "Lnet/minecraft/world/item/Rarity;";
    }

    public static final class ServerGamePacketListenerImpl {
        public static final String CLASS = "net.minecraft.server.network.ServerGamePacketListenerImpl";
        public static final String SEND = "send";
        public static final String SEND_DESC = "(Lnet/minecraft/network/protocol/Packet;)V";
        public static final String PLAYER = "player";
        public static final String PLAYER_DESC = "Lnet/minecraft/server/level/ServerPlayer;";
    }

    public static final class Packet {
        public static final String CLASS = "net.minecraft.network.protocol.Packet";
    }

    public static final class ClientboundPackets {
        public static final String CLASS = "net.minecraft.network.protocol.game.ClientboundPacketType";
    }

    public static final class ServerboundPackets {
        public static final String CLASS = "net.minecraft.network.protocol.game.ServerboundPacketType";
    }

    public static final class Screen {
        public static final String CLASS = "net.minecraft.client.gui.screens.Screen";
        public static final String INIT = "init";
        public static final String INIT_DESC = "()V";
        public static final String RENDER = "render";
        public static final String RENDER_DESC = "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V";
        public static final String TICK = "tick";
        public static final String TICK_DESC = "()V";
        public static final String ON_CLOSE = "onClose";
        public static final String ON_CLOSE_DESC = "()V";
        public static final String IS_PAUSING = "isPauseScreen";
        public static final String IS_PAUSING_DESC = "()Z";
    }

    public static final class GuiGraphics {
        public static final String CLASS = "net.minecraft.client.gui.GuiGraphics";
        public static final String BLIT = "blit";
        public static final String DRAW_STRING = "drawString";
        public static final String DRAW_STRING_DESC = "(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V";
        public static final String FILL = "fill";
        public static final String FILL_DESC = "(IIIII)V";
        public static final String FILL_GRADIENT = "fillGradient";
        public static final String FILL_GRADIENT_DESC = "(IIIIII)V";
    }

    public static final class Font {
        public static final String CLASS = "net.minecraft.client.gui.Font";
        public static final String DRAW = "drawInBatch";
        public static final String DRAW_DESC = "(Ljava/lang/String;FFLnet/minecraft/client/gui/Font$RenderType;ZLjava/util/Function;Lnet/minecraft/client/renderer/RenderType;I)V";
    }

    public static String internal(String className) {
        return className.replace('.', '/');
    }

    public static String desc(String returnType, String... paramTypes) {
        StringBuilder sb = new StringBuilder("(");
        for (String p : paramTypes) sb.append(p);
        sb.append(")").append(returnType);
        return sb.toString();
    }

    public static String voidDesc(String... paramTypes) {
        return desc("V", paramTypes);
    }

    public static String obj(String className) {
        return "L" + internal(className) + ";";
    }

    public static String array(String elementDesc) {
        return "[" + elementDesc;
    }

    public static final class GameMode {
        public static final String CLASS = "net.minecraft.client.GameMode";
        public static final String ATTACK = "attack";
        public static final String ATTACK_DESC = "()Z";
        public static final String DESTROY_BLOCK = "destroyBlock";
        public static final String DESTROY_BLOCK_DESC = "(Lnet/minecraft/core/BlockPos;)Z";
    }

    public static final class ServerGameMode {
        public static final String CLASS = "net.minecraft.server.level.ServerGameMode";
        public static final String DESTROY_BLOCK = "destroyBlock";
        public static final String DESTROY_BLOCK_DESC = "(Lnet/minecraft/core/BlockPos;)Z";
    }

    public static final class LivingEntity {
        public static final String CLASS = "net.minecraft.world.entity.LivingEntity";
        public static final String DIE = "die";
        public static final String DIE_DESC = "(Lnet/minecraft/world/damagesources/DamageSource;)V";
    }

    public static final class Entity {
        public static final String CLASS = "net.minecraft.world.entity.Entity";
        public static final String TICK = "tick";
        public static final String TICK_DESC = "()V";
    }

    public static String intDesc() { return "I"; }
    public static String floatDesc() { return "F"; }
    public static String booleanDesc() { return "Z"; }
    public static String stringDesc() { return "Ljava/lang/String;"; }
}
