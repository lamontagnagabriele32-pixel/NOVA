# Nova Content Pack System

## Overview

The Content Pack system allows mod developers to create and distribute content packs - collections of items, blocks, entities, recipes, and other game content that can be loaded dynamically at runtime without requiring a full mod restart.

## Version Convention

- **1.0.0** = Release
- **1.0.1** = Update (content/feature addition)
- **1.0.1-hotfix** = Live fix candidate (logic only, no structural changes)
- **1.1.0** = Structural change (requires restart)

## ContentPack API

```java
// Create a content pack
ContentPack pack = ContentPack.builder()
    .id("myaddon:ruby_pack")
    .name("Ruby Content Pack")
    .version(new Version(1, 0, 0))
    .description("Adds ruby-themed content")
    .entry("item", "ruby_sword", Map.of(
        "max_stack_size", 1,
        "rarity", "rare",
        "texture", "myaddon:item/ruby_sword"
    ))
    .entry("block", "ruby_block", Map.of(
        "hardness", 5.0f,
        "resistance", 6.0f,
        "sound_type", "metal"
    ))
    .build();

// Load the pack
ContentManager manager = new ContentManager(logger);
manager.loadPack(pack);
```

## Supported Content Types

- `item` - Items (tools, food, armor, etc.)
- `block` - Blocks
- `recipe` - Crafting/smelting recipes
- `entity` - Entities (mobs, projectiles)
- `block_entity` - Block entities (tile entities)
- `loot_table` - Loot tables
- `tag` - Tags (block, item, entity_type, fluid, biome)
- `fluid` - Fluids
- `particle` - Particles
- `sound` - Sounds
- `dimension` - Dimensions
- `biome` - Biomes
- `effect` - Status effects
- `enchantment` - Enchantments

## ContentUpdate API

```java
// Create an update
ContentUpdate update = ContentUpdate.builder()
    .id("myaddon:ruby_pack_update_1")
    .targetPackId("myaddon:ruby_pack")
    .version(new Version(1, 0, 1))
    .description("Add ruby armor")
    .add("item", "ruby_helmet", Map.of(
        "max_stack_size", 1,
        "rarity", "rare",
        "texture", "myaddon:item/ruby_helmet"
    ))
    .modify("item", "ruby_sword", Map.of(
        "rarity", "epic"
    ))
    .build();

// Apply the update
manager.applyUpdate(update);
```

## ContentManager

The ContentManager handles:
- Loading/unloading content packs
- Applying content updates
- Dependency resolution between packs
- Integration with Minecraft registries via RegistryManager

```java
ContentManager manager = new ContentManager(logger);
manager.start(30); // Check for updates every 30 minutes

// Check available hotfixes
List<HotfixPatch> hotfixes = manager.getAvailableHotfixes();

// Apply a hotfix
manager.applyHotfix("1.0.1-hotfix.1").thenAccept(result -> {
    if (result.success()) {
        System.out.println("Hotfix applied!");
    }
});

// Rollback a hotfix
manager.rollbackHotfix("1.0.1-hotfix.1");
```

## Integration with Nova Mods

Content packs can be declared in `nova.mod.json`:

```json
{
  "id": "myaddon",
  "version": "1.0.0",
  "contentPacks": [
    {
      "id": "myaddon:ruby_pack",
      "file": "content/ruby_pack.json"
    }
  ]
}
```

Or loaded programmatically in the mod's `onLoad`:

```java
public class MyMod implements NovaModule {
    @Override
    public void onLoad(ModContext ctx) {
        ContentManager manager = new ContentManager(ctx.log());
        ContentPack pack = loadPackFromFile(ctx.root().resolve("content/ruby_pack.json"));
        manager.loadPack(pack);
    }
}
```

## Limitations

- **ADD operations**: Fully supported for all content types
- **MODIFY operations**: Only supported for non-structural properties (requires restart for items/blocks/entities)
- **REMOVE operations**: Not supported at runtime (requires restart)
- **Structural changes**: Changing item/block/entity definitions requires restart

## Hotfix Versioning

Hotfixes use the convention: `baseVersion-hotfix.N`
- `1.0.1-hotfix.1` - First hotfix for version 1.0.1
- `1.0.1-hotfix.2` - Second hotfix for version 1.0.1
- Hotfixes are only compatible with their base version

## CurseForge Integration

The CurseForgeClient provides:
- Mod search and discovery
- File download with version filtering
- Release type detection (release, beta, alpha, hotfix)
- Version parsing with hotfix convention support

```java
CurseForgeClient client = new CurseForgeClient(apiKey, logger);

// Search for mods
List<ModInfo> mods = client.searchMods("ruby", 432, null, 10).get();

// Get files for a mod
List<ModFile> files = client.getModFiles(modId, "1.20.1", "forge").get();

// Download a file
Path downloaded = client.downloadFile(file, destinationDir).get();
```