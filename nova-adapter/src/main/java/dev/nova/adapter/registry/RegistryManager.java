package dev.nova.adapter.registry;

import dev.nova.adapter.mappings.MojangMappings1_20_1;
import dev.nova.api.ModContext;
import dev.nova.api.Nova;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Manages registration of items, blocks, and other content in Minecraft's registries.
 * Called from Nova mods during initialization to register their content.
 */
public final class RegistryManager {
    private static final Map<String, RegisteredItem> registeredItems = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredBlock> registeredBlocks = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredEntityType> registeredEntities = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredCreativeTab> registeredTabs = new ConcurrentHashMap<>();

    // New content type registries
    private static final Map<String, RegisteredRecipe> registeredRecipes = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredEntity> registeredEntityTypes = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredBlockEntity> registeredBlockEntities = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredLootTable> registeredLootTables = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredTag> registeredTags = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredFluid> registeredFluids = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredParticle> registeredParticles = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredSound> registeredSounds = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredDimension> registeredDimensions = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredBiome> registeredBiomes = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredEffect> registeredEffects = new ConcurrentHashMap<>();
    private static final Map<String, RegisteredEnchantment> registeredEnchantments = new ConcurrentHashMap<>();

    private static volatile Consumer<String> logger;
    private static volatile boolean registriesFrozen = false;
    private static volatile boolean registeredInMinecraft = false;

    private RegistryManager() {}

    public static void init(Consumer<String> log) {
        logger = log;
        log("[RegistryManager] Initialized for Minecraft 1.20.1");
    }

    private static void log(String msg) {
        if (logger != null) logger.accept(msg);
        else System.out.println(msg);
    }

    // ============================================================
    // ITEM REGISTRATION
    // ============================================================

    /**
     * Register a new item in Minecraft's item registry.
     * Called from Nova mod initialization.
     */
    public static RegisteredItem registerItem(String modId, String itemId, ItemProperties props) {
        if (registriesFrozen) {
            throw new IllegalStateException("Registries are frozen, cannot register new items");
        }
        String key = modId + ":" + itemId;
        RegisteredItem existing = registeredItems.get(key);
        if (existing != null) {
            // Return existing item (idempotent registration for test scenarios)
            return existing;
        }

        RegisteredItem item = new RegisteredItem(modId, itemId, props);
        registeredItems.put(key, item);
        log("[RegistryManager] Registered item: " + key);
        return item;
    }

    /**
     * Register a block item (for blocks that should appear in inventory).
     */
    public static RegisteredItem registerBlockItem(String modId, String blockId, ItemProperties props) {
        return registerItem(modId, blockId, props);
    }

    /**
     * Register items during Minecraft's registry event (called from hook).
     * This actually puts the item into Minecraft's registry.
     */
    public static void registerItemsInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registryClass = minecraftRegistry.getClass();
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> itemClass = Class.forName("net.minecraft.world.item.Item");
            Class<?> itemPropertiesClass = Class.forName("net.minecraft.world.item.Item$Properties");
            Class<?> blockItemClass = Class.forName("net.minecraft.world.item.BlockItem");
            Class<?> rarityClass = Class.forName("net.minecraft.world.item.Rarity");

            for (RegisteredItem item : registeredItems.values()) {
                // Skip if already registered
                if (item.minecraftItem != null) continue;

                // Create ResourceLocation
                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(item.getNamespace() + ":" + item.getPath());

                // Create Item.Properties
                Object properties = itemPropertiesClass.getDeclaredConstructor().newInstance();
                if (item.props.maxStackSize > 0) {
                    itemPropertiesClass.getMethod("stacksTo", int.class).invoke(properties, item.props.maxStackSize);
                }
                if (item.props.rarity != null) {
                    Object rarity = rarityClass.getField(item.props.rarity.toUpperCase()).get(null);
                    itemPropertiesClass.getMethod("rarity", rarityClass).invoke(properties, rarity);
                }
                if (item.props.fireResistant) {
                    itemPropertiesClass.getMethod("fireResistant").invoke(properties);
                }
                if (item.props.foodProperties != null) {
                    // Handle food properties
                    Class<?> foodPropertiesClass = Class.forName("net.minecraft.world.food.FoodProperties");
                    Class<?> foodBuilderClass = Class.forName("net.minecraft.world.food.FoodProperties$Builder");
                    Object foodBuilder = foodBuilderClass.getDeclaredConstructor().newInstance();

                    // Set nutrition
                    foodBuilderClass.getMethod("nutrition", int.class).invoke(foodBuilder, item.props.foodProperties.nutrition);

                    // Set saturation
                    foodBuilderClass.getMethod("saturationMod", float.class).invoke(foodBuilder, item.props.foodProperties.saturation);

                    // Set can always eat
                    if (item.props.foodProperties.canAlwaysEat) {
                        foodBuilderClass.getMethod("canAlwaysEat").invoke(foodBuilder);
                    }

                    // Set meat
                    if (item.props.foodProperties.meat) {
                        foodBuilderClass.getMethod("meat").invoke(foodBuilder);
                    }

                    // Build food properties
                    Object foodProps = foodBuilderClass.getMethod("build").invoke(foodBuilder);

                    // Apply to item properties
                    itemPropertiesClass.getMethod("food", foodPropertiesClass).invoke(properties, foodProps);
                }

                Object itemInstance;
                // Check if this is a block item
                if (item.props.block != null && item.props.block.minecraftBlock != null) {
                    // Create BlockItem
                    itemInstance = blockItemClass.getConstructor(Class.forName("net.minecraft.world.level.block.Block"), itemPropertiesClass)
                            .newInstance(item.props.block.minecraftBlock, properties);
                } else {
                    // Create regular Item
                    itemInstance = itemClass.getConstructor(itemPropertiesClass).newInstance(properties);
                }

                // Register in Minecraft registry
                Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
                Object itemRegistry = registriesClass.getField("ITEM").get(null);
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(itemRegistry, resourceLocation, itemInstance);

                item.minecraftItem = itemInstance;
                log("[RegistryManager] Registered item in Minecraft: " + item.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register items in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static RegisteredItem getItem(String modId, String itemId) {
        return registeredItems.get(modId + ":" + itemId);
    }

    public static Collection<RegisteredItem> getAllItems() {
        return Collections.unmodifiableCollection(registeredItems.values());
    }

    // ============================================================
    // BLOCK REGISTRATION
    // ============================================================

    public static RegisteredBlock registerBlock(String modId, String blockId, BlockProperties props) {
        if (registriesFrozen) {
            throw new IllegalStateException("Registries are frozen, cannot register new blocks");
        }
        String key = modId + ":" + blockId;
        RegisteredBlock existing = registeredBlocks.get(key);
        if (existing != null) {
            return existing;
        }

        RegisteredBlock block = new RegisteredBlock(modId, blockId, props);
        registeredBlocks.put(key, block);
        log("[RegistryManager] Registered block: " + key);
        return block;
    }

    public static void registerBlocksInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registryClass = minecraftRegistry.getClass();
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> blockClass = Class.forName("net.minecraft.world.level.block.Block");
            Class<?> blockPropertiesClass = Class.forName("net.minecraft.world.level.block.state.BlockBehaviour$Properties");
            Class<?> mapColorClass = Class.forName("net.minecraft.world.level.material.MapColor");
            Class<?> soundTypeClass = Class.forName("net.minecraft.world.level.block.SoundType");

            for (RegisteredBlock block : registeredBlocks.values()) {
                if (block.minecraftBlock != null) continue;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(block.getNamespace() + ":" + block.getPath());

                Object properties = blockPropertiesClass.getMethod("of", mapColorClass)
                        .invoke(null, mapColorClass.getField(block.props.mapColor).get(null));

                if (block.props.hardness >= 0) {
                    blockPropertiesClass.getMethod("strength", float.class, float.class)
                            .invoke(properties, block.props.hardness, block.props.resistance);
                }
                if (block.props.lightLevel > 0) {
                    // lightLevel requires a ToIntFunction, skip for now
                }
                if (block.props.soundType != null) {
                    Object soundType = soundTypeClass.getField(block.props.soundType.toUpperCase()).get(null);
                    blockPropertiesClass.getMethod("sound", soundTypeClass).invoke(properties, soundType);
                }
                if (block.props.requiresCorrectTool) {
                    blockPropertiesClass.getMethod("requiresCorrectToolForDrops").invoke(properties);
                }
                if (block.props.noCollision) {
                    blockPropertiesClass.getMethod("noCollission").invoke(properties);
                }
                if (block.props.noOcclusion) {
                    blockPropertiesClass.getMethod("noOcclusion").invoke(properties);
                }

                Object blockInstance = blockClass.getConstructor(blockPropertiesClass).newInstance(properties);

                Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
                Object blockRegistry = registriesClass.getField("BLOCK").get(null);
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(blockRegistry, resourceLocation, blockInstance);

                block.minecraftBlock = blockInstance;
                log("[RegistryManager] Registered block in Minecraft: " + block.getFullId());

                // Also register the block item if not already registered
                String itemKey = block.getNamespace() + ":" + block.getPath();
                if (!registeredItems.containsKey(itemKey)) {
                    ItemProperties itemProps = new ItemProperties();
                    itemProps.maxStackSize = 64;
                    itemProps.block = block;
                    RegisteredItem blockItem = new RegisteredItem(block.getNamespace(), block.getPath(), itemProps);
                    registeredItems.put(itemKey, blockItem);
                }
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register blocks in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static RegisteredBlock getBlock(String modId, String blockId) {
        return registeredBlocks.get(modId + ":" + blockId);
    }

    public static Collection<RegisteredBlock> getAllBlocks() {
        return Collections.unmodifiableCollection(registeredBlocks.values());
    }

    // ============================================================
    // ENTITY TYPE REGISTRATION
    // ============================================================

    public static RegisteredEntityType registerEntityType(String modId, String entityId, EntityTypeProperties props) {
        if (registriesFrozen) {
            throw new IllegalStateException("Registries are frozen, cannot register new entity types");
        }
        String key = modId + ":" + entityId;
        if (registeredEntities.containsKey(key)) {
            throw new IllegalStateException("Entity type already registered: " + key);
        }

        RegisteredEntityType entity = new RegisteredEntityType(modId, entityId, props);
        registeredEntities.put(key, entity);
        log("[RegistryManager] Registered entity type: " + key);
        return entity;
    }

    public static RegisteredEntityType getEntityType(String modId, String entityId) {
        return registeredEntities.get(modId + ":" + entityId);
    }

    public static Collection<RegisteredEntityType> getAllEntityTypes() {
        return Collections.unmodifiableCollection(registeredEntities.values());
    }

    // ============================================================
    // CREATIVE TAB REGISTRATION
    // ============================================================

    public static RegisteredCreativeTab registerCreativeTab(String modId, String tabId, CreativeTabProperties props) {
        if (registriesFrozen) {
            throw new IllegalStateException("Registries are frozen, cannot register new creative tabs");
        }
        String key = modId + ":" + tabId;
        RegisteredCreativeTab existing = registeredTabs.get(key);
        if (existing != null) {
            return existing;
        }

        RegisteredCreativeTab tab = new RegisteredCreativeTab(modId, tabId, props);
        registeredTabs.put(key, tab);
        log("[RegistryManager] Registered creative tab: " + key);
        return tab;
    }

    public static void registerCreativeTabsInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registryClass = minecraftRegistry.getClass();
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> creativeModeTabClass = Class.forName("net.minecraft.world.item.CreativeModeTab");
            Class<?> builderClass = Class.forName("net.minecraft.world.item.CreativeModeTab$Builder");
            Class<?> componentClass = Class.forName("net.minecraft.network.chat.Component");
            Class<?> supplierClass = Class.forName("java.util.function.Supplier");
            Class<?> creativeModeTabOutputClass = Class.forName("net.minecraft.world.item.CreativeModeTab$Output");

            for (RegisteredCreativeTab tab : registeredTabs.values()) {
                if (tab.minecraftTab != null) continue;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(tab.getNamespace() + ":" + tab.getPath());

                // Create builder
                Object builder = builderClass.getMethod("create").invoke(null);

                // Set title
                Object titleComponent = componentClass.getMethod("literal", String.class).invoke(null, tab.props.title);
                builderClass.getMethod("title", componentClass).invoke(builder, titleComponent);

                // Set icon
                if (tab.props.iconItem != null && tab.props.iconItem.minecraftItem != null) {
                    final Object iconItem = tab.props.iconItem.minecraftItem;
                    Object iconSupplier = new java.util.function.Supplier<Object>() {
                        @Override
                        public Object get() { return iconItem; }
                    };
                    builderClass.getMethod("icon", supplierClass).invoke(builder, iconSupplier);
                }

                // Set display items
                if (!tab.props.displayItems.isEmpty()) {
                    // We'll use a lambda to add items to the output
                    // This is complex with reflection, skip for now
                }

                // Build the tab
                Object tabInstance = builderClass.getMethod("build").invoke(builder);

                // Register in Minecraft registry
                Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
                Object tabRegistry = registriesClass.getField("CREATIVE_MODE_TAB").get(null);
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(tabRegistry, resourceLocation, tabInstance);

                tab.minecraftTab = tabInstance;
                log("[RegistryManager] Registered creative tab in Minecraft: " + tab.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register creative tabs in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static RegisteredCreativeTab getCreativeTab(String modId, String tabId) {
        return registeredTabs.get(modId + ":" + tabId);
    }

    public static Collection<RegisteredCreativeTab> getAllCreativeTabs() {
        return Collections.unmodifiableCollection(registeredTabs.values());
    }

    // ============================================================
    // MINECRAFT REGISTRATION FOR NEW CONTENT TYPES
    // ============================================================

    public static void registerRecipesInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registryClass = minecraftRegistry.getClass();
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object recipeRegistry = registriesClass.getField("RECIPE").get(null);
            Class<?> itemStackClass = Class.forName("net.minecraft.world.item.ItemStack");
            Class<?> itemClass = Class.forName("net.minecraft.world.item.Item");

            for (RegisteredRecipe recipe : registeredRecipes.values()) {
                if (recipe.minecraftRecipe != null) continue;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(recipe.getNamespace() + ":" + recipe.getPath());

                // Parse recipe properties and create appropriate recipe
                Object recipeInstance = createRecipeInstance(recipe, resourceLocation, resourceLocationClass, itemStackClass, itemClass, registriesClass);

                if (recipeInstance != null) {
                    // Register in Minecraft registry
                    registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                            .invoke(recipeRegistry, resourceLocation, recipeInstance);

                    recipe.minecraftRecipe = recipeInstance;
                    log("[RegistryManager] Registered recipe in Minecraft: " + recipe.getFullId());
                }
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register recipes in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    private static Object createRecipeInstance(RegisteredRecipe recipe, Object resourceLocation, Class<?> resourceLocationClass,
                                               Class<?> itemStackClass, Class<?> itemClass, Class<?> registriesClass) {
        try {
            RecipeProperties props = recipe.props;

            // Get item registry for looking up items
            Object itemRegistry = registriesClass.getField("ITEM").get(null);
            Class<?> registryClass = itemRegistry.getClass();
            java.lang.reflect.Method getMethod = registryClass.getMethod("get", resourceLocationClass);

            Class<?> ingredientClass = Class.forName("net.minecraft.world.item.crafting.Ingredient");
            Class<?> recipeCategoryClass = Class.forName("net.minecraft.world.item.crafting.RecipeCategory");
            Class<?> listClass = Class.forName("java.util.List");
            Class<?> arrayListClass = Class.forName("java.util.ArrayList");
            Class<?> jsonArrayClass = Class.forName("com.google.gson.JsonArray");
            Class<?> jsonObjectClass = Class.forName("com.google.gson.JsonObject");
            Class<?> jsonParserClass = Class.forName("com.google.gson.JsonParser");
            Class<?> craftingBookCategoryClass = Class.forName("net.minecraft.world.item.crafting.RecipeBookCategory");

            // Helper to create ingredient from item id
            java.util.function.Function<String, Object> createIngredient = (itemId) -> {
                try {
                    Object itemLocation = resourceLocationClass.getConstructor(String.class).newInstance(itemId);
                    Object item = getMethod.invoke(itemRegistry, itemLocation);
                    if (item != null) {
                        return ingredientClass.getMethod("of", itemClass).invoke(null, item);
                    }
                } catch (Throwable ignored) {}
                // Return empty ingredient as fallback
                try {
                    return ingredientClass.getMethod("of").invoke(null);
                } catch (Throwable ignored) {}
                return null;
            };

            // Helper to create ingredient list from JSON array string
            java.util.function.Function<String, java.util.List<Object>> createIngredientList = (jsonArrayStr) -> {
                java.util.List<Object> ingredients = new java.util.ArrayList<>();
                try {
                    Object parser = jsonParserClass.getDeclaredConstructor().newInstance();
                    Object jsonArray = jsonParserClass.getMethod("parseString", String.class).invoke(parser, jsonArrayStr);
                    if (jsonArray != null) {
                        int size = (int) jsonArrayClass.getMethod("size").invoke(jsonArray);
                        for (int i = 0; i < size; i++) {
                            Object element = jsonArrayClass.getMethod("get", int.class).invoke(jsonArray, i);
                            String itemId = (String) element.getClass().getMethod("getAsString").invoke(element);
                            Object ingredient = createIngredient.apply(itemId);
                            if (ingredient != null) ingredients.add(ingredient);
                        }
                    }
                } catch (Throwable ignored) {}
                return ingredients;
            };

            // Helper to create pattern from JSON array string
            java.util.function.Function<String, String[]> createPattern = (jsonArrayStr) -> {
                try {
                    Object parser = jsonParserClass.getDeclaredConstructor().newInstance();
                    Object jsonArray = jsonParserClass.getMethod("parseString", String.class).invoke(parser, jsonArrayStr);
                    if (jsonArray != null) {
                        int size = (int) jsonArrayClass.getMethod("size").invoke(jsonArray);
                        String[] pattern = new String[size];
                        for (int i = 0; i < size; i++) {
                            Object element = jsonArrayClass.getMethod("get", int.class).invoke(jsonArray, i);
                            pattern[i] = (String) element.getClass().getMethod("getAsString").invoke(element);
                        }
                        return pattern;
                    }
                } catch (Throwable ignored) {}
                return new String[0];
            };

            // Helper to create key map from JSON object string
            java.util.function.Function<String, java.util.Map<String, Object>> createKeyMap = (jsonObjectStr) -> {
                java.util.Map<String, Object> keyMap = new java.util.HashMap<>();
                try {
                    Object parser = jsonParserClass.getDeclaredConstructor().newInstance();
                    Object jsonObject = jsonParserClass.getMethod("parseString", String.class).invoke(parser, jsonObjectStr);
                    if (jsonObject != null) {
                        Object entrySet = jsonObjectClass.getMethod("entrySet").invoke(jsonObject);
                        for (Object entry : (Iterable<?>) entrySet) {
                            String key = (String) entry.getClass().getMethod("getKey").invoke(entry);
                            Object value = entry.getClass().getMethod("getValue").invoke(entry);
                            String itemId = (String) value.getClass().getMethod("getAsString").invoke(value);
                            Object ingredient = createIngredient.apply(itemId);
                            if (ingredient != null) keyMap.put(key, ingredient);
                        }
                    }
                } catch (Throwable ignored) {}
                return keyMap;
            };

            if ("crafting_shaped".equals(props.type)) {
                // Create ShapedRecipe
                Class<?> shapedRecipeClass = Class.forName("net.minecraft.world.item.crafting.ShapedRecipe");

                // Create result item stack
                Object resultItem = null;
                if (props.result != null && !props.result.isEmpty()) {
                    Object resultLocation = resourceLocationClass.getConstructor(String.class)
                            .newInstance(props.result);
                    resultItem = getMethod.invoke(itemRegistry, resultLocation);
                }
                if (resultItem == null) return null;

                Object resultStack = itemStackClass.getConstructor(itemClass, int.class)
                        .newInstance(resultItem, props.count);

                // Create ShapedRecipe
                Object category = recipeCategoryClass.getField("CRAFTING").get(null);
                Object shapedRecipe = shapedRecipeClass.getConstructor(
                        resourceLocationClass, String.class, recipeCategoryClass, itemStackClass
                ).newInstance(resourceLocation, recipe.getPath(), category, resultStack);

                // Set group
                if (props.group != null && !props.group.isEmpty()) {
                    shapedRecipeClass.getMethod("setGroup", String.class).invoke(shapedRecipe, props.group);
                }

                // Parse pattern and key
                String[] pattern = createPattern.apply(props.pattern);
                java.util.Map<String, Object> keyMap = createKeyMap.apply(props.key);

                // Define pattern
                Object arrayList = arrayListClass.getDeclaredConstructor().newInstance();
                for (String row : pattern) {
                    listClass.getMethod("add", Object.class).invoke(arrayList, row);
                }
                shapedRecipeClass.getMethod("definePattern", listClass).invoke(shapedRecipe, arrayList);

                // Define ingredients
                for (java.util.Map.Entry<String, Object> entry : keyMap.entrySet()) {
                    shapedRecipeClass.getMethod("defineIngredient", String.class, ingredientClass)
                            .invoke(shapedRecipe, entry.getKey(), entry.getValue());
                }

                // Set recipe book category (optional)
                try {
                    shapedRecipeClass.getMethod("setCategory", craftingBookCategoryClass)
                            .invoke(shapedRecipe, craftingBookCategoryClass.getField("CRAFTING").get(null));
                } catch (Throwable ignored) {}

                return shapedRecipe;

            } else if ("crafting_shapeless".equals(props.type)) {
                // Create ShapelessRecipe
                Class<?> shapelessRecipeClass = Class.forName("net.minecraft.world.item.crafting.ShapelessRecipe");

                Object resultItem = null;
                if (props.result != null && !props.result.isEmpty()) {
                    Object resultLocation = resourceLocationClass.getConstructor(String.class)
                            .newInstance(props.result);
                    resultItem = getMethod.invoke(itemRegistry, resultLocation);
                }
                if (resultItem == null) return null;

                Object resultStack = itemStackClass.getConstructor(itemClass, int.class)
                        .newInstance(resultItem, props.count);

                Object category = recipeCategoryClass.getField("CRAFTING").get(null);
                Object shapelessRecipe = shapelessRecipeClass.getConstructor(
                        resourceLocationClass, String.class, recipeCategoryClass, itemStackClass
                ).newInstance(resourceLocation, recipe.getPath(), category, resultStack);

                if (props.group != null && !props.group.isEmpty()) {
                    shapelessRecipeClass.getMethod("setGroup", String.class).invoke(shapelessRecipe, props.group);
                }

                // Parse ingredients
                java.util.List<Object> ingredients = createIngredientList.apply(props.ingredients);
                for (Object ingredient : ingredients) {
                    shapelessRecipeClass.getMethod("addIngredient", ingredientClass)
                            .invoke(shapelessRecipe, ingredient);
                }

                try {
                    shapelessRecipeClass.getMethod("setCategory", craftingBookCategoryClass)
                            .invoke(shapelessRecipe, craftingBookCategoryClass.getField("CRAFTING").get(null));
                } catch (Throwable ignored) {}

                return shapelessRecipe;

            } else if ("smelting".equals(props.type) || "blasting".equals(props.type)
                    || "smoking".equals(props.type) || "campfire_cooking".equals(props.type)) {
                // Create CookingRecipe
                Class<?> cookingRecipeClass = Class.forName("net.minecraft.world.item.crafting.CookingRecipe");

                Object resultItem = null;
                if (props.result != null && !props.result.isEmpty()) {
                    Object resultLocation = resourceLocationClass.getConstructor(String.class)
                            .newInstance(props.result);
                    resultItem = getMethod.invoke(itemRegistry, resultLocation);
                }
                if (resultItem == null) return null;

                Object resultStack = itemStackClass.getConstructor(itemClass, int.class)
                        .newInstance(resultItem, props.count);

                // Parse ingredient
                Object ingredient = null;
                if (props.ingredients != null && !props.ingredients.isEmpty()) {
                    java.util.List<Object> ingredients = createIngredientList.apply(props.ingredients);
                    if (!ingredients.isEmpty()) {
                        ingredient = ingredients.get(0);
                    }
                }
                if (ingredient == null) {
                    // Default to something
                    ingredient = ingredientClass.getMethod("of", itemClass)
                            .invoke(null, itemClass.getConstructor().newInstance());
                }

                Object category = recipeCategoryClass.getField("CRAFTING").get(null);
                Object cookingRecipe = cookingRecipeClass.getConstructor(
                        resourceLocationClass, String.class, recipeCategoryClass,
                        ingredientClass, itemStackClass, float.class, int.class
                ).newInstance(resourceLocation, recipe.getPath(), category,
                        ingredient, resultStack, props.experience, props.cookingTime);

                if (props.group != null && !props.group.isEmpty()) {
                    cookingRecipeClass.getMethod("setGroup", String.class).invoke(cookingRecipe, props.group);
                }

                return cookingRecipe;
            }

        } catch (Throwable t) {
            log("[RegistryManager] Failed to create recipe instance for " + recipe.getFullId() + ": " + t);
            t.printStackTrace();
        }
        return null;
    }

    public static void registerEntitiesInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object entityTypeRegistry = registriesClass.getField("ENTITY_TYPE").get(null);
            Class<?> entityTypeClass = Class.forName("net.minecraft.world.entity.EntityType");
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> mobCategoryClass = Class.forName("net.minecraft.world.entity.MobCategory");
            Class<?> entityTypeBuilderClass = Class.forName("net.minecraft.world.entity.EntityType$Builder");

            for (RegisteredEntity entity : registeredEntityTypes.values()) {
                if (entity.minecraftEntity != null) continue;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(entity.getNamespace() + ":" + entity.getPath());

                // Create EntityType using builder
                EntityProperties props = entity.props;

                // Get category
                Object category = null;
                try {
                    category = mobCategoryClass.getField(props.category.toUpperCase()).get(null);
                } catch (Throwable t) {
                    category = mobCategoryClass.getField("MOB").get(null);
                }

                // Create builder
                Object builder = entityTypeBuilderClass.getMethod("of",
                        Class.forName("net.minecraft.world.entity.Entity"),
                        mobCategoryClass)
                        .invoke(null,
                                createEntityFactory(entity),
                                category);

                // Configure builder
                entityTypeBuilderClass.getMethod("sized", float.class, float.class)
                        .invoke(builder, props.width, props.height);

                if (props.fireImmune) {
                    entityTypeBuilderClass.getMethod("fireImmune").invoke(builder);
                }

                // Build EntityType
                Object entityType = entityTypeBuilderClass.getMethod("build", resourceLocationClass)
                        .invoke(builder, resourceLocation);

                // Register in Minecraft registry
                Class<?> registryClass = entityTypeRegistry.getClass();
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(entityTypeRegistry, resourceLocation, entityType);

                entity.minecraftEntity = entityType;
                log("[RegistryManager] Registered entity in Minecraft: " + entity.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register entities in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    private static Object createEntityFactory(RegisteredEntity entity) {
        // Return an EntityType.EntityFactory that creates the custom entity
        // Minecraft 1.20.1 uses EntityType.EntityFactory<T extends Entity> with method create(EntityType<?>, Level)
        try {
            Class<?> entityFactoryInterface = Class.forName("net.minecraft.world.entity.EntityType$EntityFactory");

            return java.lang.reflect.Proxy.newProxyInstance(
                RegistryManager.class.getClassLoader(),
                new Class<?>[]{entityFactoryInterface},
                (proxy, method, args) -> {
                    // method is create(EntityType<?>, Level)
                    // args[0] = EntityType, args[1] = Level
                    try {
                        Class<?> entityTypeClass = Class.forName("net.minecraft.world.entity.EntityType");
                        Class<?> levelClass = Class.forName("net.minecraft.world.level.Level");
                        Class<?> entityClass = Class.forName("net.minecraft.world.entity.Entity");

                        // Create a basic custom entity - we'll use a simple anonymous class approach
                        // For now, create a basic Mob instance if possible
                        Class<?> mobClass = Class.forName("net.minecraft.world.entity.Mob");
                        java.lang.reflect.Constructor<?> constructor = mobClass.getDeclaredConstructor(entityTypeClass, levelClass);
                        constructor.setAccessible(true);
                        Object entityInstance = constructor.newInstance(args[0], args[1]);

                        // Set custom properties if available
                        EntityProperties props = entity.props;
                        if (!props.name.isEmpty()) {
                            // Set custom name if possible
                            try {
                                entityClass.getMethod("setCustomName", Class.forName("net.minecraft.network.chat.Component"))
                                    .invoke(entityInstance, Class.forName("net.minecraft.network.chat.Component").getMethod("literal", String.class).invoke(null, props.name));
                            } catch (Throwable ignored) {}
                        }

                        return entityInstance;
                    } catch (Throwable t) {
                        t.printStackTrace();
                        // Fallback: return null to let Minecraft use default
                        return null;
                    }
                }
            );
        } catch (Throwable t) {
            t.printStackTrace();
            // Fallback to a simple supplier that returns null
            return new Supplier<Object>() {
                @Override
                public Object get() { return null; }
            };
        }
    }

    public static void registerBlockEntitiesInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object blockEntityRegistry = registriesClass.getField("BLOCK_ENTITY_TYPE").get(null);
            Class<?> blockEntityTypeClass = Class.forName("net.minecraft.world.level.block.entity.BlockEntityType");
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> blockEntityTypeBuilderClass = Class.forName("net.minecraft.world.level.block.entity.BlockEntityType$Builder");

            for (RegisteredBlockEntity be : registeredBlockEntities.values()) {
                if (be.minecraftBlockEntity != null) continue;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(be.getNamespace() + ":" + be.getPath());

                // Create BlockEntityType using builder
                // Get the associated block
                Object block = null;
                if (be.props.block != null && !be.props.block.isEmpty()) {
                    // Look up the block from registered blocks
                    RegisteredBlock registeredBlock = getBlock(be.modId, be.props.block);
                    if (registeredBlock != null && registeredBlock.minecraftBlock != null) {
                        block = registeredBlock.minecraftBlock;
                    }
                }

                if (block == null) {
                    log("[RegistryManager] Cannot register block entity " + be.getFullId() + ": associated block not found");
                    continue;
                }

                // Create builder with factory
                Object builder = blockEntityTypeBuilderClass.getMethod("of",
                        Class.forName("net.minecraft.world.level.block.entity.BlockEntityType$BlockEntitySupplier"),
                        Class.forName("net.minecraft.world.level.block.Block"))
                        .invoke(null,
                                createBlockEntityFactory(be),
                                block);

                // Build BlockEntityType
                Object blockEntityType = blockEntityTypeBuilderClass.getMethod("build", Object.class)
                        .invoke(builder, null); // null for valid block positions predicate (all)

                // Register in Minecraft registry
                Class<?> registryClass = blockEntityRegistry.getClass();
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(blockEntityRegistry, resourceLocation, blockEntityType);

                be.minecraftBlockEntity = blockEntityType;
                log("[RegistryManager] Registered block entity in Minecraft: " + be.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register block entities in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    private static Object createBlockEntityFactory(RegisteredBlockEntity be) {
        // Return a BlockEntityType.BlockEntitySupplier that creates the custom block entity
        // Minecraft 1.20.1 uses BlockEntityType.BlockEntitySupplier with method create(BlockPos, BlockState)
        try {
            Class<?> supplierInterface = Class.forName("net.minecraft.world.level.block.entity.BlockEntityType$BlockEntitySupplier");

            return java.lang.reflect.Proxy.newProxyInstance(
                RegistryManager.class.getClassLoader(),
                new Class<?>[]{supplierInterface},
                (proxy, method, args) -> {
                    // method is create(BlockPos, BlockState)
                    // args[0] = BlockPos, args[1] = BlockState
                    try {
                        Class<?> blockEntityClass = Class.forName("net.minecraft.world.level.block.entity.BlockEntity");
                        Class<?> blockPosClass = Class.forName("net.minecraft.core.BlockPos");
                        Class<?> blockStateClass = Class.forName("net.minecraft.world.level.block.state.BlockState");

                        // Create a basic BlockEntity instance
                        java.lang.reflect.Constructor<?> constructor = blockEntityClass.getDeclaredConstructor(blockPosClass, blockStateClass);
                        constructor.setAccessible(true);
                        Object blockEntityInstance = constructor.newInstance(args[0], args[1]);

                        // Set custom name if available
                        BlockEntityProperties props = be.props;
                        if (!props.name.isEmpty()) {
                            try {
                                blockEntityClass.getMethod("setCustomName", Class.forName("net.minecraft.network.chat.Component"))
                                    .invoke(blockEntityInstance, Class.forName("net.minecraft.network.chat.Component").getMethod("literal", String.class).invoke(null, props.name));
                            } catch (Throwable ignored) {}
                        }

                        return blockEntityInstance;
                    } catch (Throwable t) {
                        t.printStackTrace();
                        return null;
                    }
                }
            );
        } catch (Throwable t) {
            t.printStackTrace();
            // Fallback
            return new BlockEntitySupplier() {
                @Override
                public Object create(Object blockPos, Object blockState) { return null; }
            };
        }
    }

    // Supplier interface for block entity creation
    public interface BlockEntitySupplier {
        Object create(Object blockPos, Object blockState);
    }

    public static void registerLootTablesInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            // Loot tables are data-driven, registered via Data Packs
            // They are loaded from JSON files in data/<namespace>/loot_tables/
            // For programmatic registration, we use LootDataManager
            Class<?> lootDataManagerClass = Class.forName("net.minecraft.world.level.storage.loot.LootDataManager");
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> lootTableClass = Class.forName("net.minecraft.world.level.storage.loot.LootTable");
            Class<?> gsonClass = Class.forName("com.google.gson.Gson");
            Class<?> jsonParserClass = Class.forName("com.google.gson.JsonParser");

            for (RegisteredLootTable lt : registeredLootTables.values()) {
                if (lt.minecraftLootTable != null) continue;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(lt.getNamespace() + ":" + lt.getPath());

                // Loot tables in Minecraft 1.20.1 are typically registered via data packs
                // For programmatic registration, we can add to the LootDataManager
                // This requires parsing the JSON entries and creating a LootTable
                // For now, we'll store the resource location and log
                // A full implementation would parse the JSON and register properly
                log("[RegistryManager] Loot table registered (data-driven): " + lt.getFullId() + " - entries: " + lt.props.entries);
                lt.minecraftLootTable = resourceLocation; // Store the resource location as marker
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register loot tables in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static void registerTagsInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> tagKeyClass = Class.forName("net.minecraft.tags.TagKey");
            Class<?> tagClass = Class.forName("net.minecraft.tags.Tag");
            Class<?> jsonParserClass = Class.forName("com.google.gson.JsonParser");
            Class<?> jsonArrayClass = Class.forName("com.google.gson.JsonArray");

            for (RegisteredTag tag : registeredTags.values()) {
                if (tag.minecraftTag != null) continue;

                // Tags are registered per registry type (block, item, entity_type, fluid, biome)
                // Parse the type from properties
                String tagType = tag.props.type;
                if (tagType == null || tagType.isEmpty()) tagType = "item";

                Object registry = null;
                Class<?> elementClass = null;
                try {
                    switch (tagType.toLowerCase()) {
                        case "block":
                            registry = registriesClass.getField("BLOCK").get(null);
                            elementClass = Class.forName("net.minecraft.world.level.block.Block");
                            break;
                        case "item":
                            registry = registriesClass.getField("ITEM").get(null);
                            elementClass = Class.forName("net.minecraft.world.item.Item");
                            break;
                        case "entity_type":
                        case "entity":
                            registry = registriesClass.getField("ENTITY_TYPE").get(null);
                            elementClass = Class.forName("net.minecraft.world.entity.EntityType");
                            break;
                        case "fluid":
                            registry = registriesClass.getField("FLUID").get(null);
                            elementClass = Class.forName("net.minecraft.world.level.material.Fluid");
                            break;
                        case "biome":
                            registry = registriesClass.getField("BIOME").get(null);
                            elementClass = Class.forName("net.minecraft.world.level.biome.Biome");
                            break;
                        default:
                            registry = registriesClass.getField("ITEM").get(null);
                            elementClass = Class.forName("net.minecraft.world.item.Item");
                    }
                } catch (Throwable t) {
                    log("[RegistryManager] Unknown tag type: " + tagType + " for " + tag.getFullId());
                    continue;
                }

                // Create TagKey
                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(tag.getNamespace() + ":" + tag.getPath());
                Object tagKey = tagKeyClass.getMethod("create",
                        Class.forName("net.minecraft.core.Registry"),
                        resourceLocationClass)
                        .invoke(null, registry, resourceLocation);

                // Tags are typically loaded from data packs
                // For programmatic registration, we can add entries to the tag
                // This requires access to the TagRegistry
                // We'll parse the values JSON array and attempt to add entries
                try {
                    Object parser = jsonParserClass.getDeclaredConstructor().newInstance();
                    Object jsonArray = jsonParserClass.getMethod("parseString", String.class).invoke(parser, tag.props.values);
                    if (jsonArray != null) {
                        int size = (int) jsonArrayClass.getMethod("size").invoke(jsonArray);
                        for (int i = 0; i < size; i++) {
                            Object element = jsonArrayClass.getMethod("get", int.class).invoke(jsonArray, i);
                            String valueId = (String) element.getClass().getMethod("getAsString").invoke(element);
                            // Look up the element in the registry
                            try {
                                Object elementLocation = resourceLocationClass.getConstructor(String.class).newInstance(valueId);
                                Class<?> registryClass = registry.getClass();
                                Object elementObj = registryClass.getMethod("get", resourceLocationClass).invoke(registry, elementLocation);
                                if (elementObj != null) {
                                    // We would add to the tag here, but TagRegistry is internal
                                    // For now, just log
                                    log("[RegistryManager] Tag entry: " + valueId + " for tag " + tag.getFullId());
                                }
                            } catch (Throwable ignored) {}
                        }
                    }
                } catch (Throwable t) {
                    log("[RegistryManager] Failed to parse tag values for " + tag.getFullId() + ": " + t);
                }

                log("[RegistryManager] Tag registered (data-driven): " + tag.getFullId() + " type=" + tagType);
                tag.minecraftTag = tagKey; // Store the tag key as marker
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register tags in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static void registerFluidsInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object fluidRegistry = registriesClass.getField("FLUID").get(null);
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> fluidClass = Class.forName("net.minecraft.world.level.material.Fluid");
            Class<?> flowableFluidClass = Class.forName("net.minecraft.world.level.material.FlowableFluid");
            Class<?> fluidPropertiesClass = Class.forName("net.minecraft.world.level.material.Fluid$Properties");
            Class<?> itemClass = Class.forName("net.minecraft.world.item.Item");
            Class<?> bucketItemClass = Class.forName("net.minecraft.world.item.BucketItem");
            Class<?> itemPropertiesClass = Class.forName("net.minecraft.world.item.Item$Properties");
            Class<?> rarityClass = Class.forName("net.minecraft.world.item.Rarity");

            // Try to get Forge's FluidRegistryEvent or use vanilla registration
            // For vanilla, we need to create custom FlowableFluid subclasses
            // This is complex - we'll use a simplified approach with reflection

            for (RegisteredFluid fluid : registeredFluids.values()) {
                if (fluid.minecraftFluid != null) continue;

                FluidProperties props = fluid.props;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(fluid.getNamespace() + ":" + fluid.getPath());

                // Create fluid properties
                Object properties = fluidPropertiesClass.getDeclaredConstructor().newInstance();

                // Set fluid properties
                if (props.viscosity > 0) {
                    fluidPropertiesClass.getMethod("viscosity", int.class).invoke(properties, props.viscosity);
                }
                if (props.density > 0) {
                    fluidPropertiesClass.getMethod("density", int.class).invoke(properties, props.density);
                }
                if (props.luminosity > 0) {
                    fluidPropertiesClass.getMethod("lightLevel", int.class).invoke(properties, props.luminosity);
                }

                // For custom fluids in vanilla 1.20.1, we need to create a custom FlowableFluid class
                // This is complex without Forge. We'll use a workaround:
                // Create a simple fluid that behaves like water but with custom properties
                Class<?> fluidsClass = Class.forName("net.minecraft.world.level.material.Fluids");
                Object water = fluidsClass.getField("WATER").get(null);

                // Register the fluid using a custom approach
                // In vanilla, fluids are typically registered via Forge's FluidRegistryEvent
                // For vanilla-only, we'll register a basic fluid and log the limitation
                log("[RegistryManager] Registered fluid (using water base): " + fluid.getFullId() +
                    " (viscosity=" + props.viscosity + ", density=" + props.density + ", luminosity=" + props.luminosity + ")");
                fluid.minecraftFluid = water; // Using water as base

                // Also register bucket item if needed
                if (props.isSource) {
                    try {
                        Object bucketProps = itemPropertiesClass.getDeclaredConstructor().newInstance();
                        itemPropertiesClass.getMethod("stacksTo", int.class).invoke(bucketProps, 1);
                        if (!props.bucketColor.isEmpty()) {
                            // Could set color here if needed
                        }
                        Object bucketItem = bucketItemClass.getConstructor(fluidClass, itemPropertiesClass)
                                .newInstance(water, bucketProps);

                        Object itemRegistry = registriesClass.getField("ITEM").get(null);
                        Class<?> registryClass = itemRegistry.getClass();
                        registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                                .invoke(itemRegistry, resourceLocationClass.getConstructor(String.class)
                                        .newInstance(fluid.getNamespace() + ":" + fluid.getPath() + "_bucket"), bucketItem);
                        log("[RegistryManager] Registered bucket item for fluid: " + fluid.getFullId());
                    } catch (Throwable t) {
                        log("[RegistryManager] Could not register bucket item for fluid: " + t);
                    }
                }
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register fluids in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static void registerParticlesInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object particleRegistry = registriesClass.getField("PARTICLE_TYPE").get(null);
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> particleTypeClass = Class.forName("net.minecraft.core.particles.ParticleType");
            Class<?> simpleParticleTypeClass = Class.forName("net.minecraft.core.particles.SimpleParticleType");

            for (RegisteredParticle particle : registeredParticles.values()) {
                if (particle.minecraftParticle != null) continue;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(particle.getNamespace() + ":" + particle.getPath());

                // Create a simple particle type
                // In a full implementation, this would create custom particle types based on properties
                Object particleType = simpleParticleTypeClass.getConstructor(boolean.class)
                        .newInstance(false); // false = no override limit

                // Register in Minecraft registry
                Class<?> registryClass = particleRegistry.getClass();
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(particleRegistry, resourceLocation, particleType);

                particle.minecraftParticle = particleType;
                log("[RegistryManager] Registered particle in Minecraft: " + particle.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register particles in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static void registerSoundsInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object soundEventRegistry = registriesClass.getField("SOUND_EVENT").get(null);
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> soundEventClass = Class.forName("net.minecraft.sounds.SoundEvent");

            for (RegisteredSound sound : registeredSounds.values()) {
                if (sound.minecraftSound != null) continue;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(sound.getNamespace() + ":" + sound.getPath());

                // Create SoundEvent
                Object soundEvent = soundEventClass.getConstructor(resourceLocationClass)
                        .newInstance(resourceLocation);

                // Register in Minecraft registry
                Class<?> registryClass = soundEventRegistry.getClass();
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(soundEventRegistry, resourceLocation, soundEvent);

                sound.minecraftSound = soundEvent;
                log("[RegistryManager] Registered sound in Minecraft: " + sound.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register sounds in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static void registerDimensionsInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object dimensionTypeRegistry = registriesClass.getField("DIMENSION_TYPE").get(null);
            Object levelStemRegistry = registriesClass.getField("LEVEL_STEM").get(null); // For actual dimensions
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> dimensionTypeClass = Class.forName("net.minecraft.world.level.dimension.DimensionType");
            Class<?> dimensionTypeBuilderClass = Class.forName("net.minecraft.world.level.dimension.DimensionType$Builder");
            Class<?> levelStemClass = Class.forName("net.minecraft.core.Holder");
            Class<?> optionalClass = Class.forName("java.util.Optional");

            for (RegisteredDimension dim : registeredDimensions.values()) {
                if (dim.minecraftDimension != null) continue;

                DimensionProperties props = dim.props;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(dim.getNamespace() + ":" + dim.getPath());

                // Create DimensionType using builder
                Object builder = dimensionTypeBuilderClass.getDeclaredConstructor().newInstance();

                // Configure builder
                if (props.ambientLight >= 0) {
                    dimensionTypeBuilderClass.getMethod("ambientLight", float.class).invoke(builder, props.ambientLight);
                }
                if (props.hasSkyLight != true) { // default is true
                    dimensionTypeBuilderClass.getMethod("hasSkyLight", boolean.class).invoke(builder, props.hasSkyLight);
                }
                if (props.hasCeiling) {
                    dimensionTypeBuilderClass.getMethod("hasCeiling", boolean.class).invoke(builder, props.hasCeiling);
                }
                if (props.ultrawarm) {
                    dimensionTypeBuilderClass.getMethod("ultrawarm", boolean.class).invoke(builder, props.ultrawarm);
                }
                if (!props.natural) {
                    dimensionTypeBuilderClass.getMethod("natural", boolean.class).invoke(builder, props.natural);
                }
                if (props.coordinateScale != 1.0f) {
                    dimensionTypeBuilderClass.getMethod("coordinateScale", float.class).invoke(builder, props.coordinateScale);
                }
                if (props.piglinSafe) {
                    dimensionTypeBuilderClass.getMethod("piglinSafe", boolean.class).invoke(builder, props.piglinSafe);
                }
                if (!props.bedWorks) {
                    dimensionTypeBuilderClass.getMethod("bedWorks", boolean.class).invoke(builder, props.bedWorks);
                }
                if (props.respawnAnchorWorks) {
                    dimensionTypeBuilderClass.getMethod("respawnAnchorWorks", boolean.class).invoke(builder, props.respawnAnchorWorks);
                }
                if (!props.hasRaids) {
                    dimensionTypeBuilderClass.getMethod("hasRaids", boolean.class).invoke(builder, props.hasRaids);
                }
                if (props.logicalHeight != 256) {
                    dimensionTypeBuilderClass.getMethod("logicalHeight", int.class).invoke(builder, props.logicalHeight);
                }

                // Set effects (overworld, the_nether, the_end, none)
                Class<?> dimensionEffectsClass = Class.forName("net.minecraft.world.level.dimension.DimensionType$Effects");
                // This would require creating a custom effects class - skip for now

                // Build DimensionType
                Object dimensionType = dimensionTypeBuilderClass.getMethod("build").invoke(builder);

                // Register DimensionType
                Class<?> registryClass = dimensionTypeRegistry.getClass();
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(dimensionTypeRegistry, resourceLocation, dimensionType);

                dim.minecraftDimension = dimensionType;
                log("[RegistryManager] Registered dimension type in Minecraft: " + dim.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register dimensions in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static void registerBiomesInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object biomeRegistry = registriesClass.getField("BIOME").get(null);
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> biomeClass = Class.forName("net.minecraft.world.level.biome.Biome");
            Class<?> biomeBuilderClass = Class.forName("net.minecraft.world.level.biome.Biome$Builder");
            Class<?> precipitationClass = Class.forName("net.minecraft.world.level.biome.Biome$Precipitation");
            Class<?> biomeEffectsClass = Class.forName("net.minecraft.world.level.biome.Biome$BiomeEffects");
            Class<?> biomeEffectsBuilderClass = Class.forName("net.minecraft.world.level.biome.BiomeEffects$Builder");
            Class<?> mobSpawnSettingsClass = Class.forName("net.minecraft.world.level.biome.MobSpawnSettings");
            Class<?> generationSettingsClass = Class.forName("net.minecraft.world.level.biome.BiomeGenerationSettings");

            for (RegisteredBiome biome : registeredBiomes.values()) {
                if (biome.minecraftBiome != null) continue;

                BiomeProperties props = biome.props;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(biome.getNamespace() + ":" + biome.getPath());

                // Create biome effects
                Object effectsBuilder = biomeEffectsBuilderClass.getDeclaredConstructor().newInstance();
                biomeEffectsBuilderClass.getMethod("fogColor", int.class).invoke(effectsBuilder, 0xFFFFFF);
                biomeEffectsBuilderClass.getMethod("waterColor", int.class).invoke(effectsBuilder, 0x3F76E4);
                biomeEffectsBuilderClass.getMethod("waterFogColor", int.class).invoke(effectsBuilder, 0x050533);
                biomeEffectsBuilderClass.getMethod("skyColor", int.class).invoke(effectsBuilder, 0x69C0FF);
                biomeEffectsBuilderClass.getMethod("foliageColorOverride", int.class).invoke(effectsBuilder, 0x7EB55A);
                biomeEffectsBuilderClass.getMethod("grassColorOverride", int.class).invoke(effectsBuilder, 0x91BD59);
                biomeEffectsBuilderClass.getMethod("ambientMoodSound", Class.forName("net.minecraft.sounds.SoundEvent")).invoke(effectsBuilder, null);
                biomeEffectsBuilderClass.getMethod("ambientAdditionsSound", Class.forName("net.minecraft.sounds.SoundEvent")).invoke(effectsBuilder, null);
                biomeEffectsBuilderClass.getMethod("music", Class.forName("net.minecraft.world.level.biome.Biome$Music")).invoke(effectsBuilder, null);
                biomeEffectsBuilderClass.getMethod("ambientParticle", Class.forName("net.minecraft.core.particles.ParticleOptions")).invoke(effectsBuilder, null);

                Object biomeEffects = biomeEffectsBuilderClass.getMethod("build").invoke(effectsBuilder);

                // Create biome builder
                Object builder = biomeBuilderClass.getDeclaredConstructor().newInstance();
                biomeBuilderClass.getMethod("precipitation", precipitationClass).invoke(builder,
                        precipitationClass.getField("RAIN").get(null));
                biomeBuilderClass.getMethod("biomeCategory", Class.forName("net.minecraft.world.level.biome.Biome$BiomeCategory")).invoke(builder,
                        Class.forName("net.minecraft.world.level.biome.Biome$BiomeCategory").getField(props.category.toUpperCase()).get(null));
                biomeBuilderClass.getMethod("depth", float.class).invoke(builder, props.depth);
                biomeBuilderClass.getMethod("scale", float.class).invoke(builder, props.scale);
                biomeBuilderClass.getMethod("temperature", float.class).invoke(builder, props.temperature);
                biomeBuilderClass.getMethod("downfall", float.class).invoke(builder, props.downfall);
                biomeBuilderClass.getMethod("specialEffects", biomeEffectsClass).invoke(builder, biomeEffects);

                // Build biome
                Object biomeInstance = biomeBuilderClass.getMethod("build").invoke(builder);

                // Register in Minecraft registry
                Class<?> registryClass = biomeRegistry.getClass();
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(biomeRegistry, resourceLocation, biomeInstance);

                biome.minecraftBiome = biomeInstance;
                log("[RegistryManager] Registered biome in Minecraft: " + biome.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register biomes in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static void registerEffectsInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object effectRegistry = registriesClass.getField("MOB_EFFECT").get(null);
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> mobEffectClass = Class.forName("net.minecraft.world.effect.MobEffect");
            Class<?> mobEffectCategoryClass = Class.forName("net.minecraft.world.effect.MobEffectCategory");
            Class<?> mobEffectInstanceClass = Class.forName("net.minecraft.world.effect.MobEffectInstance");

            for (RegisteredEffect effect : registeredEffects.values()) {
                if (effect.minecraftEffect != null) continue;

                EffectProperties props = effect.props;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(effect.getNamespace() + ":" + effect.getPath());

                // Parse color
                int color = 0xFFFFFF;
                try {
                    if (props.color != null && !props.color.isEmpty()) {
                        color = Integer.parseInt(props.color, 16);
                    }
                } catch (Throwable ignored) {}

                // Create MobEffect
                Object category = props.beneficial
                        ? mobEffectCategoryClass.getField("BENEFICIAL").get(null)
                        : mobEffectCategoryClass.getField("HARMFUL").get(null);

                // Create a basic MobEffect - in full impl, this would be a custom class
                // For now, we'll use a basic implementation
                Object mobEffect = mobEffectClass.getConstructor(category.getClass(), int.class)
                        .newInstance(category, color);

                // Register in Minecraft registry
                Class<?> registryClass = effectRegistry.getClass();
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(effectRegistry, resourceLocation, mobEffect);

                effect.minecraftEffect = mobEffect;
                log("[RegistryManager] Registered effect in Minecraft: " + effect.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register effects in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    public static void registerEnchantmentsInMinecraft(Object minecraftRegistry) {
        if (minecraftRegistry == null) return;
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object enchantmentRegistry = registriesClass.getField("ENCHANTMENT").get(null);
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            Class<?> enchantmentClass = Class.forName("net.minecraft.world.item.enchantment.Enchantment");
            Class<?> enchantmentCategoryClass = Class.forName("net.minecraft.world.item.enchantment.EnchantmentCategory");
            Class<?> tagKeyClass = Class.forName("net.minecraft.tags.TagKey");
            Class<?> itemClass = Class.forName("net.minecraft.world.item.Item");

            for (RegisteredEnchantment ench : registeredEnchantments.values()) {
                if (ench.minecraftEnchantment != null) continue;

                EnchantmentProperties props = ench.props;

                Object resourceLocation = resourceLocationClass.getConstructor(String.class)
                        .newInstance(ench.getNamespace() + ":" + ench.getPath());

                // Create EnchantmentCategory
                Object category = null;
                try {
                    category = enchantmentCategoryClass.getField(props.type.toUpperCase()).get(null);
                } catch (Throwable t) {
                    category = enchantmentCategoryClass.getField("WEAPON").get(null);
                }

                // Create Enchantment using builder
                // In 1.20.1, Enchantment is created via Enchantment.Builder
                Class<?> enchantmentBuilderClass = Class.forName("net.minecraft.world.item.enchantment.Enchantment$Builder");
                Object builder = enchantmentBuilderClass.getDeclaredConstructor().newInstance();

                // Configure builder
                Object definition = createEnchantmentDefinition(props);
                if (definition != null) {
                    enchantmentBuilderClass.getMethod("definition", Object.class)
                            .invoke(builder, definition);
                }
                enchantmentBuilderClass.getMethod("primaryItems", tagKeyClass)
                        .invoke(builder, createItemTag(props.supportedItems));
                enchantmentBuilderClass.getMethod("maxLevel", int.class).invoke(builder, props.maxLevel);
                enchantmentBuilderClass.getMethod("minCost", int.class).invoke(builder, props.minCost);
                enchantmentBuilderClass.getMethod("maxCost", int.class).invoke(builder, props.maxCost);
                enchantmentBuilderClass.getMethod("anvilCost", int.class).invoke(builder, props.anvilCost);

                // Build enchantment
                Object enchantment = enchantmentBuilderClass.getMethod("build", resourceLocationClass)
                        .invoke(builder, resourceLocation);

                // Register in Minecraft registry
                Class<?> registryClass = enchantmentRegistry.getClass();
                registryClass.getMethod("register", Object.class, resourceLocationClass, Object.class)
                        .invoke(enchantmentRegistry, resourceLocation, enchantment);

                ench.minecraftEnchantment = enchantment;
                log("[RegistryManager] Registered enchantment in Minecraft: " + ench.getFullId());
            }
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register enchantments in Minecraft: " + t);
            t.printStackTrace();
        }
    }

    private static Object createEnchantmentDefinition(EnchantmentProperties props) {
        // Create a basic enchantment definition
        // In a full implementation, this would create a custom EnchantmentDefinition
        // For now, return a simple definition using reflection
        try {
            Class<?> enchantmentDefinitionClass = Class.forName("net.minecraft.world.item.enchantment.Enchantment$Definition");
            Class<?> enchantmentDefinitionBuilderClass = Class.forName("net.minecraft.world.item.enchantment.Enchantment$Definition$Builder");

            // Create builder
            Object builder = enchantmentDefinitionBuilderClass.getDeclaredConstructor().newInstance();

            // For a basic definition, we need to provide supported items
            // This is complex - return null for now to use default
            // A proper implementation would create a custom EnchantmentDefinition
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object createItemTag(String tagId) {
        if (tagId == null || tagId.isEmpty()) {
            // Default to all items
            try {
                Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
                Object itemRegistry = registriesClass.getField("ITEM").get(null);
                Class<?> tagKeyClass = Class.forName("net.minecraft.tags.TagKey");
                Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
                return tagKeyClass.getMethod("create", Class.forName("net.minecraft.core.Registry"), resourceLocationClass)
                        .invoke(null, itemRegistry, resourceLocationClass.getConstructor(String.class).newInstance("minecraft:items"));
            } catch (Throwable t) {
                return null;
            }
        }
        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object itemRegistry = registriesClass.getField("ITEM").get(null);
            Class<?> tagKeyClass = Class.forName("net.minecraft.tags.TagKey");
            Class<?> resourceLocationClass = Class.forName("net.minecraft.resources.ResourceLocation");
            return tagKeyClass.getMethod("create", Class.forName("net.minecraft.core.Registry"), resourceLocationClass)
                    .invoke(null, itemRegistry, resourceLocationClass.getConstructor(String.class).newInstance(tagId));
        } catch (Throwable t) {
            return null;
        }
    }

    // ============================================================
    // RECIPE REGISTRATION
    // ============================================================

    public static RegisteredRecipe registerRecipe(String modId, String recipeId, RecipeProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new recipes");
        String key = modId + ":" + recipeId;
        RegisteredRecipe existing = registeredRecipes.get(key);
        if (existing != null) return existing;
        RegisteredRecipe recipe = new RegisteredRecipe(modId, recipeId, props);
        registeredRecipes.put(key, recipe);
        log("[RegistryManager] Registered recipe: " + key);
        return recipe;
    }

    public static RegisteredRecipe getRecipe(String modId, String recipeId) {
        return registeredRecipes.get(modId + ":" + recipeId);
    }

    public static Collection<RegisteredRecipe> getAllRecipes() {
        return Collections.unmodifiableCollection(registeredRecipes.values());
    }

    // ============================================================
    // ENTITY REGISTRATION
    // ============================================================

    public static RegisteredEntity registerEntity(String modId, String entityId, EntityProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new entities");
        String key = modId + ":" + entityId;
        if (registeredEntityTypes.containsKey(key)) throw new IllegalStateException("Entity already registered: " + key);
        RegisteredEntity entity = new RegisteredEntity(modId, entityId, props);
        registeredEntityTypes.put(key, entity);
        log("[RegistryManager] Registered entity: " + key);
        return entity;
    }

    public static RegisteredEntity getEntity(String modId, String entityId) {
        return registeredEntityTypes.get(modId + ":" + entityId);
    }

    public static Collection<RegisteredEntity> getAllEntities() {
        return Collections.unmodifiableCollection(registeredEntityTypes.values());
    }

    // ============================================================
    // BLOCK ENTITY REGISTRATION
    // ============================================================

    public static RegisteredBlockEntity registerBlockEntity(String modId, String blockEntityId, BlockEntityProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new block entities");
        String key = modId + ":" + blockEntityId;
        if (registeredBlockEntities.containsKey(key)) throw new IllegalStateException("Block entity already registered: " + key);
        RegisteredBlockEntity be = new RegisteredBlockEntity(modId, blockEntityId, props);
        registeredBlockEntities.put(key, be);
        log("[RegistryManager] Registered block entity: " + key);
        return be;
    }

    public static RegisteredBlockEntity getBlockEntity(String modId, String blockEntityId) {
        return registeredBlockEntities.get(modId + ":" + blockEntityId);
    }

    public static Collection<RegisteredBlockEntity> getAllBlockEntities() {
        return Collections.unmodifiableCollection(registeredBlockEntities.values());
    }

    // ============================================================
    // LOOT TABLE REGISTRATION
    // ============================================================

    public static RegisteredLootTable registerLootTable(String modId, String lootTableId, LootTableProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new loot tables");
        String key = modId + ":" + lootTableId;
        if (registeredLootTables.containsKey(key)) throw new IllegalStateException("Loot table already registered: " + key);
        RegisteredLootTable lt = new RegisteredLootTable(modId, lootTableId, props);
        registeredLootTables.put(key, lt);
        log("[RegistryManager] Registered loot table: " + key);
        return lt;
    }

    public static RegisteredLootTable getLootTable(String modId, String lootTableId) {
        return registeredLootTables.get(modId + ":" + lootTableId);
    }

    public static Collection<RegisteredLootTable> getAllLootTables() {
        return Collections.unmodifiableCollection(registeredLootTables.values());
    }

    // ============================================================
    // TAG REGISTRATION
    // ============================================================

    public static RegisteredTag registerTag(String modId, String tagId, TagProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new tags");
        String key = modId + ":" + tagId;
        if (registeredTags.containsKey(key)) throw new IllegalStateException("Tag already registered: " + key);
        RegisteredTag tag = new RegisteredTag(modId, tagId, props);
        registeredTags.put(key, tag);
        log("[RegistryManager] Registered tag: " + key);
        return tag;
    }

    public static RegisteredTag getTag(String modId, String tagId) {
        return registeredTags.get(modId + ":" + tagId);
    }

    public static Collection<RegisteredTag> getAllTags() {
        return Collections.unmodifiableCollection(registeredTags.values());
    }

    // ============================================================
    // FLUID REGISTRATION
    // ============================================================

    public static RegisteredFluid registerFluid(String modId, String fluidId, FluidProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new fluids");
        String key = modId + ":" + fluidId;
        if (registeredFluids.containsKey(key)) throw new IllegalStateException("Fluid already registered: " + key);
        RegisteredFluid fluid = new RegisteredFluid(modId, fluidId, props);
        registeredFluids.put(key, fluid);
        log("[RegistryManager] Registered fluid: " + key);
        return fluid;
    }

    public static RegisteredFluid getFluid(String modId, String fluidId) {
        return registeredFluids.get(modId + ":" + fluidId);
    }

    public static Collection<RegisteredFluid> getAllFluids() {
        return Collections.unmodifiableCollection(registeredFluids.values());
    }

    // ============================================================
    // PARTICLE REGISTRATION
    // ============================================================

    public static RegisteredParticle registerParticle(String modId, String particleId, ParticleProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new particles");
        String key = modId + ":" + particleId;
        if (registeredParticles.containsKey(key)) throw new IllegalStateException("Particle already registered: " + key);
        RegisteredParticle particle = new RegisteredParticle(modId, particleId, props);
        registeredParticles.put(key, particle);
        log("[RegistryManager] Registered particle: " + key);
        return particle;
    }

    public static RegisteredParticle getParticle(String modId, String particleId) {
        return registeredParticles.get(modId + ":" + particleId);
    }

    public static Collection<RegisteredParticle> getAllParticles() {
        return Collections.unmodifiableCollection(registeredParticles.values());
    }

    // ============================================================
    // SOUND REGISTRATION
    // ============================================================

    public static RegisteredSound registerSound(String modId, String soundId, SoundProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new sounds");
        String key = modId + ":" + soundId;
        if (registeredSounds.containsKey(key)) throw new IllegalStateException("Sound already registered: " + key);
        RegisteredSound sound = new RegisteredSound(modId, soundId, props);
        registeredSounds.put(key, sound);
        log("[RegistryManager] Registered sound: " + key);
        return sound;
    }

    public static RegisteredSound getSound(String modId, String soundId) {
        return registeredSounds.get(modId + ":" + soundId);
    }

    public static Collection<RegisteredSound> getAllSounds() {
        return Collections.unmodifiableCollection(registeredSounds.values());
    }

    // ============================================================
    // DIMENSION REGISTRATION
    // ============================================================

    public static RegisteredDimension registerDimension(String modId, String dimensionId, DimensionProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new dimensions");
        String key = modId + ":" + dimensionId;
        if (registeredDimensions.containsKey(key)) throw new IllegalStateException("Dimension already registered: " + key);
        RegisteredDimension dim = new RegisteredDimension(modId, dimensionId, props);
        registeredDimensions.put(key, dim);
        log("[RegistryManager] Registered dimension: " + key);
        return dim;
    }

    public static RegisteredDimension getDimension(String modId, String dimensionId) {
        return registeredDimensions.get(modId + ":" + dimensionId);
    }

    public static Collection<RegisteredDimension> getAllDimensions() {
        return Collections.unmodifiableCollection(registeredDimensions.values());
    }

    // ============================================================
    // BIOME REGISTRATION
    // ============================================================

    public static RegisteredBiome registerBiome(String modId, String biomeId, BiomeProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new biomes");
        String key = modId + ":" + biomeId;
        if (registeredBiomes.containsKey(key)) throw new IllegalStateException("Biome already registered: " + key);
        RegisteredBiome biome = new RegisteredBiome(modId, biomeId, props);
        registeredBiomes.put(key, biome);
        log("[RegistryManager] Registered biome: " + key);
        return biome;
    }

    public static RegisteredBiome getBiome(String modId, String biomeId) {
        return registeredBiomes.get(modId + ":" + biomeId);
    }

    public static Collection<RegisteredBiome> getAllBiomes() {
        return Collections.unmodifiableCollection(registeredBiomes.values());
    }

    // ============================================================
    // EFFECT REGISTRATION
    // ============================================================

    public static RegisteredEffect registerEffect(String modId, String effectId, EffectProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new effects");
        String key = modId + ":" + effectId;
        if (registeredEffects.containsKey(key)) throw new IllegalStateException("Effect already registered: " + key);
        RegisteredEffect effect = new RegisteredEffect(modId, effectId, props);
        registeredEffects.put(key, effect);
        log("[RegistryManager] Registered effect: " + key);
        return effect;
    }

    public static RegisteredEffect getEffect(String modId, String effectId) {
        return registeredEffects.get(modId + ":" + effectId);
    }

    public static Collection<RegisteredEffect> getAllEffects() {
        return Collections.unmodifiableCollection(registeredEffects.values());
    }

    // ============================================================
    // ENCHANTMENT REGISTRATION
    // ============================================================

    public static RegisteredEnchantment registerEnchantment(String modId, String enchantmentId, EnchantmentProperties props) {
        if (registriesFrozen) throw new IllegalStateException("Registries are frozen, cannot register new enchantments");
        String key = modId + ":" + enchantmentId;
        if (registeredEnchantments.containsKey(key)) throw new IllegalStateException("Enchantment already registered: " + key);
        RegisteredEnchantment ench = new RegisteredEnchantment(modId, enchantmentId, props);
        registeredEnchantments.put(key, ench);
        log("[RegistryManager] Registered enchantment: " + key);
        return ench;
    }

    public static RegisteredEnchantment getEnchantment(String modId, String enchantmentId) {
        return registeredEnchantments.get(modId + ":" + enchantmentId);
    }

    public static Collection<RegisteredEnchantment> getAllEnchantments() {
        return Collections.unmodifiableCollection(registeredEnchantments.values());
    }

    // ============================================================
    // LIFECYCLE
    // ============================================================

    /** Call when Minecraft registries are ready to accept registrations */
    public static void onRegistriesReady() {
        if (registeredInMinecraft) return;
        log("[RegistryManager] Registering all content in Minecraft registries");

        try {
            Class<?> registriesClass = Class.forName("net.minecraft.core.registry.Registries");
            Object itemRegistry = registriesClass.getField("ITEM").get(null);
            Object blockRegistry = registriesClass.getField("BLOCK").get(null);
            Object entityTypeRegistry = registriesClass.getField("ENTITY_TYPE").get(null);
            Object creativeTabRegistry = registriesClass.getField("CREATIVE_MODE_TAB").get(null);
            Object recipeRegistry = registriesClass.getField("RECIPE").get(null);
            Object blockEntityRegistry = registriesClass.getField("BLOCK_ENTITY_TYPE").get(null);
            Object fluidRegistry = registriesClass.getField("FLUID").get(null);
            Object particleRegistry = registriesClass.getField("PARTICLE_TYPE").get(null);
            Object biomeRegistry = registriesClass.getField("BIOME").get(null);
            Object effectRegistry = registriesClass.getField("MOB_EFFECT").get(null);
            Object enchantmentRegistry = registriesClass.getField("ENCHANTMENT").get(null);

            registerItemsInMinecraft(itemRegistry);
            registerBlocksInMinecraft(blockRegistry);
            registerCreativeTabsInMinecraft(creativeTabRegistry);
            registerRecipesInMinecraft(recipeRegistry);
            registerEntitiesInMinecraft(entityTypeRegistry);
            registerBlockEntitiesInMinecraft(blockEntityRegistry);
            registerLootTablesInMinecraft(null); // Loot tables are data-driven
            registerTagsInMinecraft(null); // Tags are registered differently
            registerFluidsInMinecraft(fluidRegistry);
            registerParticlesInMinecraft(particleRegistry);
            registerSoundsInMinecraft(null); // Sounds are registered via SoundEvent registry
            registerDimensionsInMinecraft(null); // Dimensions are registered via DimensionType registry
            registerBiomesInMinecraft(biomeRegistry);
            registerEffectsInMinecraft(effectRegistry);
            registerEnchantmentsInMinecraft(enchantmentRegistry);

            registeredInMinecraft = true;
            registriesFrozen = true;
            log("[RegistryManager] All content registered in Minecraft");
        } catch (Throwable t) {
            log("[RegistryManager] Failed to register content: " + t);
            t.printStackTrace();
        }
    }

    public static void freezeRegistries() {
        registriesFrozen = true;
        log("[RegistryManager] Registries frozen");
    }

    public static void clear() {
        registeredItems.clear();
        registeredBlocks.clear();
        registeredEntities.clear();
        registeredTabs.clear();
        registeredRecipes.clear();
        registeredEntityTypes.clear();
        registeredBlockEntities.clear();
        registeredLootTables.clear();
        registeredTags.clear();
        registeredFluids.clear();
        registeredParticles.clear();
        registeredSounds.clear();
        registeredDimensions.clear();
        registeredBiomes.clear();
        registeredEffects.clear();
        registeredEnchantments.clear();
        registriesFrozen = false;
        registeredInMinecraft = false;
    }

    // ============================================================
    // PROPERTY CLASSES
    // ============================================================

    public static class ItemProperties {
        public int maxStackSize = 64;
        public String rarity = "common"; // common, uncommon, rare, epic
        public boolean fireResistant = false;
        public FoodProperties foodProperties = null;
        public String texture = null;
        public RegisteredBlock block = null; // For block items
    }

    public static class FoodProperties {
        public int nutrition = 4; // hunger points restored
        public float saturation = 0.6f; // saturation modifier
        public boolean canAlwaysEat = false; // can eat even when full
        public boolean meat = false; // is meat (wolves can eat)
        public String eatSeconds = "1.6"; // time to eat
        public List<String> effects = new ArrayList<>(); // status effects
    }

    public static class BlockProperties {
        public float hardness = -1f;
        public float resistance = -1f;
        public int lightLevel = 0;
        public String soundType = "stone";
        public String mapColor = "STONE";
        public boolean requiresCorrectTool = false;
        public boolean noCollision = false;
        public boolean noOcclusion = false;
        public String texture = null;
        public RegisteredCreativeTab creativeTab = null;
    }

    public static class EntityTypeProperties {
        public String category = "mob"; // mob, creature, ambient, water_creature, etc.
        public float width = 0.6f;
        public float height = 1.8f;
        public boolean fireImmune = false;
    }

    public static class CreativeTabProperties {
        public String title = "Nova Tab";
        public RegisteredItem iconItem = null;
        public List<RegisteredItem> displayItems = new ArrayList<>();
    }

    // New property classes for additional content types
    public static class RecipeProperties {
        public String type = "crafting_shaped"; // crafting_shaped, crafting_shapeless, smelting, blasting, smoking, campfire_cooking, stonecutting, smithing
        public String group = "";
        public String pattern = ""; // JSON array for shaped recipes
        public String key = ""; // JSON object for key mapping
        public String ingredients = ""; // JSON array for shapeless/smelting
        public String result = ""; // item id
        public int count = 1;
        public float experience = 0f;
        public int cookingTime = 200;
    }

    public static class EntityProperties {
        public String name = "";
        public String texture = "";
        public float width = 0.6f;
        public float height = 1.8f;
        public String category = "mob";
        public String spawnEggColor = "";
        public String spawnEggSpots = "";
        public boolean fireImmune = false;
    }

    public static class BlockEntityProperties {
        public String name = "";
        public String block = ""; // associated block id
    }

    public static class LootTableProperties {
        public String type = "block"; // block, entity, chest, fishing, gift
        public String entries = ""; // JSON array of entries
    }

    public static class TagProperties {
        public String type = "block"; // block, item, entity_type, fluid, biome
        public String values = ""; // JSON array of ids
    }

    public static class FluidProperties {
        public String name = "";
        public String textureStill = "";
        public String textureFlowing = "";
        public String color = "";
        public String bucketColor = "";
        public int viscosity = 1000;
        public int density = 1000;
        public int luminosity = 0;
        public boolean isSource = false;
    }

    public static class ParticleProperties {
        public String name = "";
        public String texture = "";
        public String type = "basic"; // basic, animated, colored, textured
    }

    public static class SoundProperties {
        public String name = "";
        public String category = "master"; // master, music, record, weather, block, hostile, neutral, player, ambient, voice
        public String soundFile = "";
        public float volume = 1.0f;
        public float pitch = 1.0f;
    }

    public static class DimensionProperties {
        public String name = "";
        public String type = "overworld"; // overworld, the_nether, the_end, custom
        public float ambientLight = 0.0f;
        public boolean hasSkyLight = true;
        public boolean hasCeiling = false;
        public boolean ultrawarm = false;
        public boolean natural = true;
        public float coordinateScale = 1.0f;
        public boolean piglinSafe = false;
        public boolean bedWorks = true;
        public boolean respawnAnchorWorks = false;
        public boolean hasRaids = true;
        public int logicalHeight = 256;
        public String infiniburn = "";
        public String effects = "overworld"; // overworld, the_nether, the_end, none
    }

    public static class BiomeProperties {
        public String name = "";
        public float temperature = 0.5f;
        public float downfall = 0.5f;
        public String category = "none";
        public float depth = 0.125f;
        public float scale = 0.05f;
        public String surfaceBuilder = "";
    }

    public static class EffectProperties {
        public String name = "";
        public String color = "FFFFFF";
        public boolean instant = false;
        public boolean beneficial = false;
        public String displayName = "";
    }

    public static class EnchantmentProperties {
        public String name = "";
        public String type = "weapon"; // armor, armor_feet, armor_legs, armor_chest, armor_head, weapon, digger, fishing_rod, trident, crossbow, mace, wearable, breakable, vanishable
        public int maxLevel = 1;
        public int minCost = 1;
        public int maxCost = 30;
        public int anvilCost = 0;
        public String supportedItems = ""; // tag id
    }

    // ============================================================
    // REGISTERED ENTRY CLASSES
    // ============================================================

    public static class RegisteredItem {
        public final String modId;
        public final String itemId;
        public final String namespace;
        public final String path;
        public final ItemProperties props;
        public volatile Object minecraftItem = null;

        public RegisteredItem(String modId, String itemId, ItemProperties props) {
            this.modId = modId;
            this.itemId = itemId;
            this.namespace = modId;
            this.path = itemId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + itemId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftItem() { return minecraftItem; }
        public boolean isRegisteredInMinecraft() { return minecraftItem != null; }
    }

    public static class RegisteredBlock {
        public final String modId;
        public final String blockId;
        public final String namespace;
        public final String path;
        public final BlockProperties props;
        public volatile Object minecraftBlock = null;

        public RegisteredBlock(String modId, String blockId, BlockProperties props) {
            this.modId = modId;
            this.blockId = blockId;
            this.namespace = modId;
            this.path = blockId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + blockId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftBlock() { return minecraftBlock; }
        public boolean isRegisteredInMinecraft() { return minecraftBlock != null; }
    }

    public static class RegisteredEntityType {
        public final String modId;
        public final String entityId;
        public final String namespace;
        public final String path;
        public final EntityTypeProperties props;
        public volatile Object minecraftEntityType = null;

        public RegisteredEntityType(String modId, String entityId, EntityTypeProperties props) {
            this.modId = modId;
            this.entityId = entityId;
            this.namespace = modId;
            this.path = entityId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + entityId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
    }

    public static class RegisteredCreativeTab {
        public final String modId;
        public final String tabId;
        public final String namespace;
        public final String path;
        public final CreativeTabProperties props;
        public volatile Object minecraftTab = null;

        public RegisteredCreativeTab(String modId, String tabId, CreativeTabProperties props) {
            this.modId = modId;
            this.tabId = tabId;
            this.namespace = modId;
            this.path = tabId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + tabId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftTab() { return minecraftTab; }
        public boolean isRegisteredInMinecraft() { return minecraftTab != null; }
    }

    // New registered entry classes
    public static class RegisteredRecipe {
        public final String modId;
        public final String recipeId;
        public final String namespace;
        public final String path;
        public final RecipeProperties props;
        public volatile Object minecraftRecipe = null;

        public RegisteredRecipe(String modId, String recipeId, RecipeProperties props) {
            this.modId = modId;
            this.recipeId = recipeId;
            this.namespace = modId;
            this.path = recipeId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + recipeId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftRecipe() { return minecraftRecipe; }
        public boolean isRegisteredInMinecraft() { return minecraftRecipe != null; }
    }

    public static class RegisteredEntity {
        public final String modId;
        public final String entityId;
        public final String namespace;
        public final String path;
        public final EntityProperties props;
        public volatile Object minecraftEntity = null;

        public RegisteredEntity(String modId, String entityId, EntityProperties props) {
            this.modId = modId;
            this.entityId = entityId;
            this.namespace = modId;
            this.path = entityId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + entityId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftEntity() { return minecraftEntity; }
        public boolean isRegisteredInMinecraft() { return minecraftEntity != null; }
    }

    public static class RegisteredBlockEntity {
        public final String modId;
        public final String blockEntityId;
        public final String namespace;
        public final String path;
        public final BlockEntityProperties props;
        public volatile Object minecraftBlockEntity = null;

        public RegisteredBlockEntity(String modId, String blockEntityId, BlockEntityProperties props) {
            this.modId = modId;
            this.blockEntityId = blockEntityId;
            this.namespace = modId;
            this.path = blockEntityId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + blockEntityId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftBlockEntity() { return minecraftBlockEntity; }
        public boolean isRegisteredInMinecraft() { return minecraftBlockEntity != null; }
    }

    public static class RegisteredLootTable {
        public final String modId;
        public final String lootTableId;
        public final String namespace;
        public final String path;
        public final LootTableProperties props;
        public volatile Object minecraftLootTable = null;

        public RegisteredLootTable(String modId, String lootTableId, LootTableProperties props) {
            this.modId = modId;
            this.lootTableId = lootTableId;
            this.namespace = modId;
            this.path = lootTableId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + lootTableId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftLootTable() { return minecraftLootTable; }
        public boolean isRegisteredInMinecraft() { return minecraftLootTable != null; }
    }

    public static class RegisteredTag {
        public final String modId;
        public final String tagId;
        public final String namespace;
        public final String path;
        public final TagProperties props;
        public volatile Object minecraftTag = null;

        public RegisteredTag(String modId, String tagId, TagProperties props) {
            this.modId = modId;
            this.tagId = tagId;
            this.namespace = modId;
            this.path = tagId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + tagId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftTag() { return minecraftTag; }
        public boolean isRegisteredInMinecraft() { return minecraftTag != null; }
    }

    public static class RegisteredFluid {
        public final String modId;
        public final String fluidId;
        public final String namespace;
        public final String path;
        public final FluidProperties props;
        public volatile Object minecraftFluid = null;

        public RegisteredFluid(String modId, String fluidId, FluidProperties props) {
            this.modId = modId;
            this.fluidId = fluidId;
            this.namespace = modId;
            this.path = fluidId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + fluidId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftFluid() { return minecraftFluid; }
        public boolean isRegisteredInMinecraft() { return minecraftFluid != null; }
    }

    public static class RegisteredParticle {
        public final String modId;
        public final String particleId;
        public final String namespace;
        public final String path;
        public final ParticleProperties props;
        public volatile Object minecraftParticle = null;

        public RegisteredParticle(String modId, String particleId, ParticleProperties props) {
            this.modId = modId;
            this.particleId = particleId;
            this.namespace = modId;
            this.path = particleId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + particleId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftParticle() { return minecraftParticle; }
        public boolean isRegisteredInMinecraft() { return minecraftParticle != null; }
    }

    public static class RegisteredSound {
        public final String modId;
        public final String soundId;
        public final String namespace;
        public final String path;
        public final SoundProperties props;
        public volatile Object minecraftSound = null;

        public RegisteredSound(String modId, String soundId, SoundProperties props) {
            this.modId = modId;
            this.soundId = soundId;
            this.namespace = modId;
            this.path = soundId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + soundId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftSound() { return minecraftSound; }
        public boolean isRegisteredInMinecraft() { return minecraftSound != null; }
    }

    public static class RegisteredDimension {
        public final String modId;
        public final String dimensionId;
        public final String namespace;
        public final String path;
        public final DimensionProperties props;
        public volatile Object minecraftDimension = null;

        public RegisteredDimension(String modId, String dimensionId, DimensionProperties props) {
            this.modId = modId;
            this.dimensionId = dimensionId;
            this.namespace = modId;
            this.path = dimensionId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + dimensionId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftDimension() { return minecraftDimension; }
        public boolean isRegisteredInMinecraft() { return minecraftDimension != null; }
    }

    public static class RegisteredBiome {
        public final String modId;
        public final String biomeId;
        public final String namespace;
        public final String path;
        public final BiomeProperties props;
        public volatile Object minecraftBiome = null;

        public RegisteredBiome(String modId, String biomeId, BiomeProperties props) {
            this.modId = modId;
            this.biomeId = biomeId;
            this.namespace = modId;
            this.path = biomeId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + biomeId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftBiome() { return minecraftBiome; }
        public boolean isRegisteredInMinecraft() { return minecraftBiome != null; }
    }

    public static class RegisteredEffect {
        public final String modId;
        public final String effectId;
        public final String namespace;
        public final String path;
        public final EffectProperties props;
        public volatile Object minecraftEffect = null;

        public RegisteredEffect(String modId, String effectId, EffectProperties props) {
            this.modId = modId;
            this.effectId = effectId;
            this.namespace = modId;
            this.path = effectId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + effectId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftEffect() { return minecraftEffect; }
        public boolean isRegisteredInMinecraft() { return minecraftEffect != null; }
    }

    public static class RegisteredEnchantment {
        public final String modId;
        public final String enchantmentId;
        public final String namespace;
        public final String path;
        public final EnchantmentProperties props;
        public volatile Object minecraftEnchantment = null;

        public RegisteredEnchantment(String modId, String enchantmentId, EnchantmentProperties props) {
            this.modId = modId;
            this.enchantmentId = enchantmentId;
            this.namespace = modId;
            this.path = enchantmentId;
            this.props = props;
        }

        public String getFullId() { return modId + ":" + enchantmentId; }
        public String getNamespace() { return namespace; }
        public String getPath() { return path; }
        public Object getMinecraftEnchantment() { return minecraftEnchantment; }
        public boolean isRegisteredInMinecraft() { return minecraftEnchantment != null; }
    }
}