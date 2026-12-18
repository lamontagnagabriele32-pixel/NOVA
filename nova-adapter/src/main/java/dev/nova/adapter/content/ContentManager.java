package dev.nova.adapter.content;

import dev.nova.api.ContentPack;
import dev.nova.api.ContentUpdate;
import dev.nova.api.Version;
import dev.nova.adapter.registry.RegistryManager;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Manages Content Packs and Content Updates.
 * Handles loading, applying, and unloading of dynamic content.
 */
public final class ContentManager {
    private final Map<String, LoadedPack> loadedPacks = new ConcurrentHashMap<>();
    private final Map<String, List<ContentUpdate>> pendingUpdates = new ConcurrentHashMap<>();
    private final Consumer<String> logger;

    public ContentManager(Consumer<String> logger) {
        this.logger = logger;
    }

    private void log(String msg) {
        if (logger != null) logger.accept("[ContentManager] " + msg);
        else System.out.println("[ContentManager] " + msg);
    }

    /**
     * Load a content pack. Returns true if successful.
     */
    public boolean loadPack(ContentPack pack) {
        if (loadedPacks.containsKey(pack.id())) {
            log("Pack already loaded: " + pack.id());
            return false;
        }

        // Check dependencies
        for (String dep : pack.dependencies()) {
            if (!loadedPacks.containsKey(dep)) {
                log("Missing dependency: " + dep + " for pack " + pack.id());
                return false;
            }
        }

        // Apply all entries in the pack
        for (ContentPack.ContentEntry entry : pack.entries().values()) {
            if (!applyEntry(entry, pack.id())) {
                log("Failed to apply entry: " + entry.type() + ":" + entry.id() + " from pack " + pack.id());
                // Rollback: remove already applied entries from this pack
                unloadPack(pack.id());
                return false;
            }
        }

        loadedPacks.put(pack.id(), new LoadedPack(pack, new ArrayList<>()));
        log("Loaded content pack: " + pack.id() + " v" + pack.version());
        return true;
    }

    /**
     * Unload a content pack. Returns true if successful.
     */
    public boolean unloadPack(String packId) {
        LoadedPack loaded = loadedPacks.remove(packId);
        if (loaded == null) {
            log("Pack not loaded: " + packId);
            return false;
        }

        // Note: In a real implementation, we'd need to track which entries belong to which pack
        // and unregister them from the registry. For now, we just mark as unloaded.
        log("Unloaded content pack: " + packId);
        return true;
    }

    /**
     * Apply a content update. Returns true if successful.
     */
    public boolean applyUpdate(ContentUpdate update) {
        String targetPackId = update.targetPackId();
        LoadedPack target = loadedPacks.get(targetPackId);

        if (target == null) {
            // Queue the update for when the target pack is loaded
            pendingUpdates.computeIfAbsent(targetPackId, k -> new ArrayList<>()).add(update);
            log("Queued update " + update.id() + " for pack " + targetPackId);
            return true;
        }

        for (ContentUpdate.UpdateOperation op : update.operations()) {
            if (!applyOperation(op, targetPackId)) {
                log("Failed to apply operation: " + op.type() + " " + op.contentType() + ":" + op.entryId());
                return false;
            }
        }

        target.appliedUpdates.add(update);
        log("Applied content update: " + update.id() + " to pack " + targetPackId);
        return true;
    }

    /**
     * Get a loaded pack by ID.
     */
    public Optional<ContentPack> getPack(String packId) {
        LoadedPack loaded = loadedPacks.get(packId);
        return loaded != null ? Optional.of(loaded.pack) : Optional.empty();
    }

    /**
     * Get all loaded pack IDs.
     */
    public Set<String> getLoadedPackIds() {
        return Collections.unmodifiableSet(loadedPacks.keySet());
    }

    /**
     * Check if a pack is loaded.
     */
    public boolean isLoaded(String packId) {
        return loadedPacks.containsKey(packId);
    }

    /**
     * Apply a single content entry from a pack.
     */
    private boolean applyEntry(ContentPack.ContentEntry entry, String packId) {
        try {
            Map<String, Object> props = entry.properties();
            switch (entry.type()) {
                case "item" -> {
                    RegistryManager.ItemProperties itemProps = new RegistryManager.ItemProperties();
                    itemProps.maxStackSize = getInt(props, "stack_size", 64);
                    itemProps.rarity = getString(props, "rarity", "common");
                    itemProps.fireResistant = getBoolean(props, "fire_resistant", false);
                    itemProps.texture = getString(props, "texture", null);
                    RegistryManager.registerItem(packId, entry.id(), itemProps);
                }
                case "block" -> {
                    RegistryManager.BlockProperties blockProps = new RegistryManager.BlockProperties();
                    blockProps.hardness = getFloat(props, "hardness", -1f);
                    blockProps.resistance = getFloat(props, "resistance", -1f);
                    blockProps.lightLevel = getInt(props, "light_level", 0);
                    blockProps.soundType = getString(props, "sound_type", "stone");
                    blockProps.mapColor = getString(props, "map_color", "STONE");
                    blockProps.requiresCorrectTool = getBoolean(props, "requires_correct_tool", false);
                    blockProps.noCollision = getBoolean(props, "no_collision", false);
                    blockProps.noOcclusion = getBoolean(props, "no_occlusion", false);
                    blockProps.texture = getString(props, "texture", null);
                    RegistryManager.registerBlock(packId, entry.id(), blockProps);
                }
                case "recipe" -> {
                    RegistryManager.RecipeProperties recipeProps = new RegistryManager.RecipeProperties();
                    recipeProps.type = getString(props, "type", "crafting_shaped");
                    recipeProps.group = getString(props, "group", "");
                    recipeProps.pattern = getString(props, "pattern", "");
                    recipeProps.key = getString(props, "key", "");
                    recipeProps.ingredients = getString(props, "ingredients", "");
                    recipeProps.result = getString(props, "result", "");
                    recipeProps.count = getInt(props, "count", 1);
                    recipeProps.experience = getFloat(props, "experience", 0f);
                    recipeProps.cookingTime = getInt(props, "cooking_time", 200);
                    RegistryManager.registerRecipe(packId, entry.id(), recipeProps);
                }
                case "entity" -> {
                    RegistryManager.EntityProperties entityProps = new RegistryManager.EntityProperties();
                    entityProps.name = getString(props, "name", "");
                    entityProps.texture = getString(props, "texture", "");
                    entityProps.width = getFloat(props, "width", 0.6f);
                    entityProps.height = getFloat(props, "height", 1.8f);
                    entityProps.category = getString(props, "category", "mob");
                    entityProps.spawnEggColor = getString(props, "spawn_egg_color", "");
                    entityProps.spawnEggSpots = getString(props, "spawn_egg_spots", "");
                    RegistryManager.registerEntity(packId, entry.id(), entityProps);
                }
                case "block_entity" -> {
                    RegistryManager.BlockEntityProperties beProps = new RegistryManager.BlockEntityProperties();
                    beProps.name = getString(props, "name", "");
                    beProps.block = getString(props, "block", "");
                    RegistryManager.registerBlockEntity(packId, entry.id(), beProps);
                }
                case "loot_table" -> {
                    RegistryManager.LootTableProperties lootProps = new RegistryManager.LootTableProperties();
                    lootProps.type = getString(props, "type", "block");
                    lootProps.entries = getString(props, "entries", "");
                    RegistryManager.registerLootTable(packId, entry.id(), lootProps);
                }
                case "tag" -> {
                    RegistryManager.TagProperties tagProps = new RegistryManager.TagProperties();
                    tagProps.type = getString(props, "type", "block");
                    tagProps.values = getString(props, "values", "");
                    RegistryManager.registerTag(packId, entry.id(), tagProps);
                }
                case "fluid" -> {
                    RegistryManager.FluidProperties fluidProps = new RegistryManager.FluidProperties();
                    fluidProps.name = getString(props, "name", "");
                    fluidProps.textureStill = getString(props, "texture_still", "");
                    fluidProps.textureFlowing = getString(props, "texture_flowing", "");
                    fluidProps.color = getString(props, "color", "");
                    fluidProps.bucketColor = getString(props, "bucket_color", "");
                    fluidProps.viscosity = getInt(props, "viscosity", 1000);
                    fluidProps.density = getInt(props, "density", 1000);
                    fluidProps.luminosity = getInt(props, "luminosity", 0);
                    fluidProps.isSource = getBoolean(props, "is_source", false);
                    RegistryManager.registerFluid(packId, entry.id(), fluidProps);
                }
                case "particle" -> {
                    RegistryManager.ParticleProperties particleProps = new RegistryManager.ParticleProperties();
                    particleProps.name = getString(props, "name", "");
                    particleProps.texture = getString(props, "texture", "");
                    particleProps.type = getString(props, "type", "basic");
                    RegistryManager.registerParticle(packId, entry.id(), particleProps);
                }
                case "sound" -> {
                    RegistryManager.SoundProperties soundProps = new RegistryManager.SoundProperties();
                    soundProps.name = getString(props, "name", "");
                    soundProps.category = getString(props, "category", "master");
                    soundProps.soundFile = getString(props, "sound_file", "");
                    soundProps.volume = getFloat(props, "volume", 1.0f);
                    soundProps.pitch = getFloat(props, "pitch", 1.0f);
                    RegistryManager.registerSound(packId, entry.id(), soundProps);
                }
                case "dimension" -> {
                    RegistryManager.DimensionProperties dimProps = new RegistryManager.DimensionProperties();
                    dimProps.name = getString(props, "name", "");
                    dimProps.type = getString(props, "type", "overworld");
                    dimProps.ambientLight = getFloat(props, "ambient_light", 0.0f);
                    dimProps.hasSkyLight = getBoolean(props, "has_sky_light", true);
                    dimProps.hasCeiling = getBoolean(props, "has_ceiling", false);
                    dimProps.ultrawarm = getBoolean(props, "ultrawarm", false);
                    dimProps.natural = getBoolean(props, "natural", true);
                    dimProps.coordinateScale = getFloat(props, "coordinate_scale", 1.0f);
                    dimProps.piglinSafe = getBoolean(props, "piglin_safe", false);
                    dimProps.bedWorks = getBoolean(props, "bed_works", true);
                    dimProps.respawnAnchorWorks = getBoolean(props, "respawn_anchor_works", false);
                    dimProps.hasRaids = getBoolean(props, "has_raids", true);
                    dimProps.logicalHeight = getInt(props, "logical_height", 256);
                    dimProps.infiniburn = getString(props, "infiniburn", "");
                    dimProps.effects = getString(props, "effects", "overworld");
                    RegistryManager.registerDimension(packId, entry.id(), dimProps);
                }
                case "biome" -> {
                    RegistryManager.BiomeProperties biomeProps = new RegistryManager.BiomeProperties();
                    biomeProps.name = getString(props, "name", "");
                    biomeProps.temperature = getFloat(props, "temperature", 0.5f);
                    biomeProps.downfall = getFloat(props, "downfall", 0.5f);
                    biomeProps.category = getString(props, "category", "none");
                    biomeProps.depth = getFloat(props, "depth", 0.125f);
                    biomeProps.scale = getFloat(props, "scale", 0.05f);
                    biomeProps.surfaceBuilder = getString(props, "surface_builder", "");
                    RegistryManager.registerBiome(packId, entry.id(), biomeProps);
                }
                case "effect" -> {
                    RegistryManager.EffectProperties effectProps = new RegistryManager.EffectProperties();
                    effectProps.name = getString(props, "name", "");
                    effectProps.color = getString(props, "color", "FFFFFF");
                    effectProps.instant = getBoolean(props, "instant", false);
                    effectProps.beneficial = getBoolean(props, "beneficial", false);
                    effectProps.displayName = getString(props, "display_name", "");
                    RegistryManager.registerEffect(packId, entry.id(), effectProps);
                }
                case "enchantment" -> {
                    RegistryManager.EnchantmentProperties enchProps = new RegistryManager.EnchantmentProperties();
                    enchProps.name = getString(props, "name", "");
                    enchProps.type = getString(props, "type", "weapon");
                    enchProps.maxLevel = getInt(props, "max_level", 1);
                    enchProps.minCost = getInt(props, "min_cost", 1);
                    enchProps.maxCost = getInt(props, "max_cost", 30);
                    enchProps.anvilCost = getInt(props, "anvil_cost", 0);
                    enchProps.supportedItems = getString(props, "supported_items", "");
                    RegistryManager.registerEnchantment(packId, entry.id(), enchProps);
                }
                default -> {
                    log("Unknown content type: " + entry.type());
                    return false;
                }
            }
            log("Applied " + entry.type() + ":" + entry.id() + " from pack " + packId);
            return true;
        } catch (Throwable t) {
            log("Error applying entry " + entry.type() + ":" + entry.id() + ": " + t);
            return false;
        }
    }

    /**
     * Apply a single update operation.
     */
    private boolean applyOperation(ContentUpdate.UpdateOperation op, String packId) {
        try {
            switch (op.type()) {
                case ADD -> {
                    // Create a pseudo-entry and apply it
                    ContentPack.ContentEntry entry = new ContentPack.ContentEntry(
                        op.contentType(), op.entryId(), op.properties()
                    );
                    return applyEntry(entry, packId);
                }
                case MODIFY -> {
                    // For modify, we'd need to update existing entry
                    // This is complex because Minecraft registries are mostly immutable after startup
                    // For now, log and return false (requires restart for structural changes)
                    log("MODIFY operations require restart for structural content types: " + op.contentType() + ":" + op.entryId());
                    return false;
                }
                case REMOVE -> {
                    // For remove, we'd need to unregister from Minecraft
                    // This is complex and generally requires restart
                    log("REMOVE operations require restart for structural content types: " + op.contentType() + ":" + op.entryId());
                    return false;
                }
            }
            return false;
        } catch (Throwable t) {
            log("Error applying operation: " + t);
            return false;
        }
    }

    private String getString(Map<String, Object> map, String key, String defaultValue) {
        Object v = map.get(key);
        return v != null ? v.toString() : defaultValue;
    }

    private int getInt(Map<String, Object> map, String key, int defaultValue) {
        Object v = map.get(key);
        if (v instanceof Number) return ((Number) v).intValue();
        if (v instanceof String) try { return Integer.parseInt((String) v); } catch (NumberFormatException ignored) {}
        return defaultValue;
    }

    private float getFloat(Map<String, Object> map, String key, float defaultValue) {
        Object v = map.get(key);
        if (v instanceof Number) return ((Number) v).floatValue();
        if (v instanceof String) try { return Float.parseFloat((String) v); } catch (NumberFormatException ignored) {}
        return defaultValue;
    }

    private boolean getBoolean(Map<String, Object> map, String key, boolean defaultValue) {
        Object v = map.get(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) return Boolean.parseBoolean((String) v);
        return defaultValue;
    }

    private static class LoadedPack {
        final ContentPack pack;
        final List<ContentUpdate> appliedUpdates;

        LoadedPack(ContentPack pack, List<ContentUpdate> appliedUpdates) {
            this.pack = pack;
            this.appliedUpdates = appliedUpdates;
        }
    }
}