package dev.nova.compiler;

import dev.nova.compiler.Ast.*;
import java.util.*;

/** Generates one Java class implementing dev.nova.api.NovaProgram from a checked Nova program. */
public final class JavaBackend {
    public record Generated(String className, String source, String signature, List<String> declarations) {}

    public static final String PACKAGE = "nova_gen";

    // Map Nova property names (snake_case) to Java field names (camelCase)
    private static final Map<String, String> ITEM_PROP_MAP = Map.of(
        "stack_size", "maxStackSize",
        "fire_resistant", "fireResistant"
    );

    // Properties that accept identifiers but should be emitted as string literals
    private static final Set<String> STRING_IDENT_PROPS = new LinkedHashSet<>(List.of("rarity", "sound_type", "map_color", "type", "category", "effects", "supported_items"));

    private static final Map<String, String> BLOCK_PROP_MAP = Map.of(
        "light_level", "lightLevel",
        "sound_type", "soundType",
        "map_color", "mapColor",
        "requires_correct_tool", "requiresCorrectTool",
        "no_collision", "noCollision",
        "no_occlusion", "noOcclusion",
        "creative_tab", "creativeTab"
    );

    private static final Map<String, String> CREATIVE_TAB_PROP_MAP = Map.of(
        "icon", "iconItem"
    );

    // Property maps for new declaration kinds
    private static final Map<String, String> RECIPE_PROP_MAP = Map.of(
        "cooking_time", "cookingTime"
    );
    private static final Map<String, String> ENTITY_PROP_MAP = Map.of(
        "spawn_egg_color", "spawnEggColor",
        "spawn_egg_spots", "spawnEggSpots"
    );
    private static final Map<String, String> BLOCK_ENTITY_PROP_MAP = Map.of();
    private static final Map<String, String> LOOT_TABLE_PROP_MAP = Map.of();
    private static final Map<String, String> TAG_PROP_MAP = Map.of();
    private static final Map<String, String> FLUID_PROP_MAP = Map.of(
        "texture_still", "textureStill",
        "texture_flowing", "textureFlowing",
        "bucket_color", "bucketColor",
        "is_source", "isSource"
    );
    private static final Map<String, String> PARTICLE_PROP_MAP = Map.of();
    private static final Map<String, String> SOUND_PROP_MAP = Map.of(
        "sound_file", "soundFile"
    );
    private static final Map<String, String> DIMENSION_PROP_MAP = new LinkedHashMap<>(Map.ofEntries(
        Map.entry("ambient_light", "ambientLight"),
        Map.entry("has_sky_light", "hasSkyLight"),
        Map.entry("has_ceiling", "hasCeiling"),
        Map.entry("ultrawarm", "ultrawarm"),
        Map.entry("coordinate_scale", "coordinateScale"),
        Map.entry("piglin_safe", "piglinSafe"),
        Map.entry("bed_works", "bedWorks"),
        Map.entry("respawn_anchor_works", "respawnAnchorWorks"),
        Map.entry("has_raids", "hasRaids"),
        Map.entry("logical_height", "logicalHeight"),
        Map.entry("infiniburn", "infiniburn")
    ));
    private static final Map<String, String> BIOME_PROP_MAP = Map.of(
        "surface_builder", "surfaceBuilder"
    );
    private static final Map<String, String> EFFECT_PROP_MAP = Map.of(
        "display_name", "displayName"
    );
    private static final Map<String, String> ENCHANTMENT_PROP_MAP = Map.of(
        "max_level", "maxLevel",
        "min_cost", "minCost",
        "max_cost", "maxCost",
        "anvil_cost", "anvilCost",
        "supported_items", "supportedItems"
    );

    private static String mapProp(String kind, String novaName) {
        return switch (kind) {
            case "item" -> ITEM_PROP_MAP.getOrDefault(novaName, novaName);
            case "block" -> BLOCK_PROP_MAP.getOrDefault(novaName, novaName);
            case "creative_tab" -> CREATIVE_TAB_PROP_MAP.getOrDefault(novaName, novaName);
            case "recipe" -> RECIPE_PROP_MAP.getOrDefault(novaName, novaName);
            case "entity" -> ENTITY_PROP_MAP.getOrDefault(novaName, novaName);
            case "block_entity" -> BLOCK_ENTITY_PROP_MAP.getOrDefault(novaName, novaName);
            case "loot_table" -> LOOT_TABLE_PROP_MAP.getOrDefault(novaName, novaName);
            case "tag" -> TAG_PROP_MAP.getOrDefault(novaName, novaName);
            case "fluid" -> FLUID_PROP_MAP.getOrDefault(novaName, novaName);
            case "particle" -> PARTICLE_PROP_MAP.getOrDefault(novaName, novaName);
            case "sound" -> SOUND_PROP_MAP.getOrDefault(novaName, novaName);
            case "dimension" -> DIMENSION_PROP_MAP.getOrDefault(novaName, novaName);
            case "biome" -> BIOME_PROP_MAP.getOrDefault(novaName, novaName);
            case "effect" -> EFFECT_PROP_MAP.getOrDefault(novaName, novaName);
            case "enchantment" -> ENCHANTMENT_PROP_MAP.getOrDefault(novaName, novaName);
            default -> novaName;
        };
    }

    public static Generated generate(Program prog) {
        String modId = null;
        for (Decl d : prog.decls()) if (d instanceof ModDecl m) modId = m.id;
        if (modId == null) throw new IllegalStateException("no mod declaration (checker should have rejected the program)");
        String cls = "M_" + modId;

        List<String> decls = new ArrayList<>();
        List<String> structural = new ArrayList<>();
        Set<String> events = new TreeSet<>(), commands = new TreeSet<>();
        List<ObjectDecl> items = new ArrayList<>();
        List<ObjectDecl> blocks = new ArrayList<>();
        List<ObjectDecl> creativeTabs = new ArrayList<>();
        List<ObjectDecl> recipes = new ArrayList<>();
        List<ObjectDecl> entities = new ArrayList<>();
        List<ObjectDecl> blockEntities = new ArrayList<>();
        List<ObjectDecl> lootTables = new ArrayList<>();
        List<ObjectDecl> tags = new ArrayList<>();
        List<ObjectDecl> fluids = new ArrayList<>();
        List<ObjectDecl> particles = new ArrayList<>();
        List<ObjectDecl> sounds = new ArrayList<>();
        List<ObjectDecl> dimensions = new ArrayList<>();
        List<ObjectDecl> biomes = new ArrayList<>();
        List<ObjectDecl> effects = new ArrayList<>();
        List<ObjectDecl> enchantments = new ArrayList<>();
        StringBuilder body = new StringBuilder();

        for (Decl d : prog.decls()) {
            if (d instanceof ModDecl m) {
                String line = "mod:" + m.id + props(m.props);
                decls.add(line); structural.add(line);
            } else if (d instanceof ImportDecl imp) {
                decls.add("import:" + imp.module + (imp.names.isEmpty() ? "" : " {" + String.join(", ", imp.names) + "}"));
            } else if (d instanceof ModuleDecl mod) {
                decls.add("module:" + mod.name + (mod.exports.isEmpty() ? "" : " exports " + String.join(", ", mod.exports)) + (mod.opens.isEmpty() ? "" : " opens " + String.join(", ", mod.opens)));
            } else if (d instanceof ObjectDecl o) {
                String line = o.kind + ":" + o.id + props(o.props);
                decls.add(line); structural.add(line);
                switch (o.kind) {
                    case "item": items.add(o); break;
                    case "block": blocks.add(o); break;
                    case "creative_tab": creativeTabs.add(o); break;
                    case "recipe": recipes.add(o); break;
                    case "entity": entities.add(o); break;
                    case "block_entity": blockEntities.add(o); break;
                    case "loot_table": lootTables.add(o); break;
                    case "tag": tags.add(o); break;
                    case "fluid": fluids.add(o); break;
                    case "particle": particles.add(o); break;
                    case "sound": sounds.add(o); break;
                    case "dimension": dimensions.add(o); break;
                    case "biome": biomes.add(o); break;
                    case "effect": effects.add(o); break;
                    case "enchantment": enchantments.add(o); break;
                }
            } else if (d instanceof CommandDecl c) {
                decls.add("command:" + c.name + props(c.props));
                commands.add(c.name);
                body.append("    static void c_").append(c.name).append("(NovaPlayer v_").append(c.params.get(0).name()).append(") {\n");
                emitStmts(body, c.body.stmts, 2);
                body.append("    }\n\n");
            } else if (d instanceof EventDecl e) {
                events.add(e.event);
                body.append("    static void h_").append(e.event).append('(');
                List<Type> ts = Checker.EVENTS.get(e.event);
                for (int i = 0; i < e.params.size(); i++) {
                    if (i > 0) body.append(", ");
                    body.append(ts.get(i).java).append(" v_").append(e.params.get(i).name());
                }
                body.append(") {\n");
                emitStmts(body, e.body.stmts, 2);
                body.append("    }\n\n");
            } else if (d instanceof FnDecl f) {
                body.append("    static ").append(f.returnType.java).append(" f_").append(f.name).append('(');
                for (int i = 0; i < f.params.size(); i++) {
                    if (i > 0) body.append(", ");
                    body.append(f.params.get(i).type().java).append(" v_").append(f.params.get(i).name());
                }
                body.append(") {\n");
                emitStmts(body, f.body.stmts, 2);
                body.append("    }\n\n");
            }
        }
        String signature = String.join("\n", structural);

        boolean hasRegistryDeclarations = !items.isEmpty() || !blocks.isEmpty() || !creativeTabs.isEmpty()
                || !recipes.isEmpty() || !entities.isEmpty() || !blockEntities.isEmpty()
                || !lootTables.isEmpty() || !tags.isEmpty() || !fluids.isEmpty()
                || !particles.isEmpty() || !sounds.isEmpty() || !dimensions.isEmpty()
                || !biomes.isEmpty() || !effects.isEmpty() || !enchantments.isEmpty();

        StringBuilder s = new StringBuilder();
        s.append("package ").append(PACKAGE).append(";\n\nimport dev.nova.api.*;\n");
        if (hasRegistryDeclarations) {
            s.append("import dev.nova.adapter.registry.RegistryManager;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.ItemProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.BlockProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.CreativeTabProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.RecipeProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.EntityProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.BlockEntityProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.LootTableProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.TagProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.FluidProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.ParticleProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.SoundProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.DimensionProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.BiomeProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.EffectProperties;\n");
            s.append("import dev.nova.adapter.registry.RegistryManager.EnchantmentProperties;\n");
        }
        s.append("\n");
        s.append("public final class ").append(cls).append(" implements NovaProgram {\n");
        s.append("    private static final String MOD_ID = ").append(lit(modId)).append(";\n\n");

        // Static initialization block to register items, blocks, and creative tabs
        if (hasRegistryDeclarations) {
            s.append("    static {\n");
            s.append("        RegistryManager.init(msg -> Nova.log(MOD_ID, \"[RegistryManager] \" + msg));\n");

            // Register items first (no dependencies)
            for (ObjectDecl item : items) {
                s.append("        {\n");
                s.append("            ItemProperties props = new ItemProperties();\n");
                for (Property p : item.props) {
                    String key = p.key();
                    if (key.equals("name")) continue; // name is derived from id
                    String javaKey = mapProp("item", key);
                    boolean isStringIdent = STRING_IDENT_PROPS.contains(key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof IntLit il) {
                        s.append("            props.").append(javaKey).append(" = ").append(il.value).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        if (isStringIdent) {
                            s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                        } else {
                            s.append("            props.").append(javaKey).append(" = ").append(id.name).append(";\n");
                        }
                    }
                }
                s.append("            RegistryManager.registerItem(MOD_ID, ").append(lit(item.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register creative tabs second (may reference items for icon)
            for (ObjectDecl tab : creativeTabs) {
                s.append("        {\n");
                s.append("            CreativeTabProperties props = new CreativeTabProperties();\n");
                for (Property p : tab.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("creative_tab", key);
                    boolean isStringIdent = STRING_IDENT_PROPS.contains(key);
                    if (key.equals("icon") && p.value() instanceof StrLit sl) {
                        // Special handling: icon references an item by ID, look it up
                        s.append("            props.iconItem = RegistryManager.getItem(MOD_ID, ").append(lit(sl.value)).append(");\n");
                    } else if (key.equals("icon") && p.value() instanceof Ident id) {
                        s.append("            props.iconItem = RegistryManager.getItem(MOD_ID, ").append(lit(id.name)).append(");\n");
                    } else if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        if (isStringIdent) {
                            s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                        } else {
                            s.append("            props.").append(javaKey).append(" = ").append(id.name).append(";\n");
                        }
                    }
                }
                s.append("            RegistryManager.registerCreativeTab(MOD_ID, ").append(lit(tab.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register blocks last (may reference creative tabs)
            for (ObjectDecl block : blocks) {
                s.append("        {\n");
                s.append("            BlockProperties props = new BlockProperties();\n");
                for (Property p : block.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("block", key);
                    boolean isStringIdent = STRING_IDENT_PROPS.contains(key);
                    if (key.equals("creative_tab")) {
                        // Special handling: creative_tab references a creative tab by ID, look it up
                        if (p.value() instanceof StrLit sl) {
                            s.append("            props.creativeTab = RegistryManager.getCreativeTab(MOD_ID, ").append(lit(sl.value)).append(");\n");
                        } else if (p.value() instanceof Ident id) {
                            s.append("            props.creativeTab = RegistryManager.getCreativeTab(MOD_ID, ").append(lit(id.name)).append(");\n");
                        }
                    } else if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof IntLit il) {
                        s.append("            props.").append(javaKey).append(" = ").append(il.value).append(";\n");
                    } else if (p.value() instanceof FloatLit fl) {
                        s.append("            props.").append(javaKey).append(" = ").append(fl.text).append("f;\n");
                    } else if (p.value() instanceof Ident id) {
                        if (isStringIdent) {
                            s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                        } else {
                            s.append("            props.").append(javaKey).append(" = ").append(id.name).append(";\n");
                        }
                    }
                }
                s.append("            RegistryManager.registerBlock(MOD_ID, ").append(lit(block.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register recipes
            for (ObjectDecl recipe : recipes) {
                s.append("        {\n");
                s.append("            RecipeProperties props = new RecipeProperties();\n");
                for (Property p : recipe.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("recipe", key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof IntLit il) {
                        s.append("            props.").append(javaKey).append(" = ").append(il.value).append(";\n");
                    } else if (p.value() instanceof FloatLit fl) {
                        s.append("            props.").append(javaKey).append(" = ").append(fl.text).append("f;\n");
                    } else if (p.value() instanceof Ident id) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                    }
                }
                s.append("            RegistryManager.registerRecipe(MOD_ID, ").append(lit(recipe.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register entities
            for (ObjectDecl entity : entities) {
                s.append("        {\n");
                s.append("            EntityProperties props = new EntityProperties();\n");
                for (Property p : entity.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("entity", key);
                    boolean isStringIdent = STRING_IDENT_PROPS.contains(key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof IntLit il) {
                        s.append("            props.").append(javaKey).append(" = ").append(il.value).append(";\n");
                    } else if (p.value() instanceof FloatLit fl) {
                        s.append("            props.").append(javaKey).append(" = ").append(fl.text).append("f;\n");
                    } else if (p.value() instanceof Ident id) {
                        if (isStringIdent) {
                            s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                        } else {
                            s.append("            props.").append(javaKey).append(" = ").append(id.name).append(";\n");
                        }
                    }
                }
                s.append("            RegistryManager.registerEntity(MOD_ID, ").append(lit(entity.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register block entities
            for (ObjectDecl be : blockEntities) {
                s.append("        {\n");
                s.append("            BlockEntityProperties props = new BlockEntityProperties();\n");
                for (Property p : be.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("block_entity", key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                    }
                }
                s.append("            RegistryManager.registerBlockEntity(MOD_ID, ").append(lit(be.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register loot tables
            for (ObjectDecl loot : lootTables) {
                s.append("        {\n");
                s.append("            LootTableProperties props = new LootTableProperties();\n");
                for (Property p : loot.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("loot_table", key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                    }
                }
                s.append("            RegistryManager.registerLootTable(MOD_ID, ").append(lit(loot.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register tags
            for (ObjectDecl tag : tags) {
                s.append("        {\n");
                s.append("            TagProperties props = new TagProperties();\n");
                for (Property p : tag.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("tag", key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                    }
                }
                s.append("            RegistryManager.registerTag(MOD_ID, ").append(lit(tag.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register fluids
            for (ObjectDecl fluid : fluids) {
                s.append("        {\n");
                s.append("            FluidProperties props = new FluidProperties();\n");
                for (Property p : fluid.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("fluid", key);
                    boolean isStringIdent = STRING_IDENT_PROPS.contains(key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof IntLit il) {
                        s.append("            props.").append(javaKey).append(" = ").append(il.value).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        if (isStringIdent) {
                            s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                        } else {
                            s.append("            props.").append(javaKey).append(" = ").append(id.name).append(";\n");
                        }
                    }
                }
                s.append("            RegistryManager.registerFluid(MOD_ID, ").append(lit(fluid.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register particles
            for (ObjectDecl particle : particles) {
                s.append("        {\n");
                s.append("            ParticleProperties props = new ParticleProperties();\n");
                for (Property p : particle.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("particle", key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                    }
                }
                s.append("            RegistryManager.registerParticle(MOD_ID, ").append(lit(particle.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register sounds
            for (ObjectDecl sound : sounds) {
                s.append("        {\n");
                s.append("            SoundProperties props = new SoundProperties();\n");
                for (Property p : sound.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("sound", key);
                    boolean isStringIdent = STRING_IDENT_PROPS.contains(key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof FloatLit fl) {
                        s.append("            props.").append(javaKey).append(" = ").append(fl.text).append("f;\n");
                    } else if (p.value() instanceof Ident id) {
                        if (isStringIdent) {
                            s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                        } else {
                            s.append("            props.").append(javaKey).append(" = ").append(id.name).append(";\n");
                        }
                    }
                }
                s.append("            RegistryManager.registerSound(MOD_ID, ").append(lit(sound.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register dimensions
            for (ObjectDecl dim : dimensions) {
                s.append("        {\n");
                s.append("            DimensionProperties props = new DimensionProperties();\n");
                for (Property p : dim.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("dimension", key);
                    boolean isStringIdent = STRING_IDENT_PROPS.contains(key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof IntLit il) {
                        s.append("            props.").append(javaKey).append(" = ").append(il.value).append(";\n");
                    } else if (p.value() instanceof FloatLit fl) {
                        s.append("            props.").append(javaKey).append(" = ").append(fl.text).append("f;\n");
                    } else if (p.value() instanceof BoolLit bl) {
                        s.append("            props.").append(javaKey).append(" = ").append(bl.value).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        if (isStringIdent) {
                            s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                        } else {
                            s.append("            props.").append(javaKey).append(" = ").append(id.name).append(";\n");
                        }
                    }
                }
                s.append("            RegistryManager.registerDimension(MOD_ID, ").append(lit(dim.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register biomes
            for (ObjectDecl biome : biomes) {
                s.append("        {\n");
                s.append("            BiomeProperties props = new BiomeProperties();\n");
                for (Property p : biome.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("biome", key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof FloatLit fl) {
                        s.append("            props.").append(javaKey).append(" = ").append(fl.text).append("f;\n");
                    } else if (p.value() instanceof Ident id) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                    }
                }
                s.append("            RegistryManager.registerBiome(MOD_ID, ").append(lit(biome.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register effects
            for (ObjectDecl effect : effects) {
                s.append("        {\n");
                s.append("            EffectProperties props = new EffectProperties();\n");
                for (Property p : effect.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("effect", key);
                    boolean isStringIdent = STRING_IDENT_PROPS.contains(key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof BoolLit bl) {
                        s.append("            props.").append(javaKey).append(" = ").append(bl.value).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        if (isStringIdent) {
                            s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                        } else {
                            s.append("            props.").append(javaKey).append(" = ").append(id.name).append(";\n");
                        }
                    }
                }
                s.append("            RegistryManager.registerEffect(MOD_ID, ").append(lit(effect.id)).append(", props);\n");
                s.append("        }\n");
            }

            // Register enchantments
            for (ObjectDecl enchant : enchantments) {
                s.append("        {\n");
                s.append("            EnchantmentProperties props = new EnchantmentProperties();\n");
                for (Property p : enchant.props) {
                    String key = p.key();
                    if (key.equals("name")) continue;
                    String javaKey = mapProp("enchantment", key);
                    boolean isStringIdent = STRING_IDENT_PROPS.contains(key);
                    if (p.value() instanceof StrLit sl) {
                        s.append("            props.").append(javaKey).append(" = ").append(lit(sl.value)).append(";\n");
                    } else if (p.value() instanceof IntLit il) {
                        s.append("            props.").append(javaKey).append(" = ").append(il.value).append(";\n");
                    } else if (p.value() instanceof Ident id) {
                        if (isStringIdent) {
                            s.append("            props.").append(javaKey).append(" = ").append(lit(id.name)).append(";\n");
                        } else {
                            s.append("            props.").append(javaKey).append(" = ").append(id.name).append(";\n");
                        }
                    }
                }
                s.append("            RegistryManager.registerEnchantment(MOD_ID, ").append(lit(enchant.id)).append(", props);\n");
                s.append("        }\n");
            }

            s.append("    }\n\n");
        }

        s.append("    public String modId() { return MOD_ID; }\n");
        s.append("    public String structuralSignature() { return ").append(lit(signature)).append("; }\n");
        s.append("    public java.util.List<String> declarations() { return java.util.List.of(").append(joinLits(decls)).append("); }\n");
        s.append("    public java.util.Set<String> events() { return java.util.Set.of(").append(joinLits(events)).append("); }\n");
        s.append("    public java.util.Set<String> commands() { return java.util.Set.of(").append(joinLits(commands)).append("); }\n\n");
        s.append(body);
        s.append("    public void dispatch(String event, Object[] args) {\n        switch (event) {\n");
        for (String ev : events) {
            s.append("            case ").append(lit(ev)).append(": h_").append(ev).append('(');
            List<Type> ts = Checker.EVENTS.get(ev);
            for (int i = 0; i < ts.size(); i++) {
                if (i > 0) s.append(", ");
                s.append(ts.get(i) == Type.INT ? "((Number) args[" + i + "]).intValue()" : "(" + ts.get(i).java + ") args[" + i + "]");
            }
            s.append("); return;\n");
        }
        s.append("            default: return;\n        }\n    }\n\n");
        s.append("    public boolean runCommand(String name, NovaPlayer player) {\n        switch (name) {\n");
        for (String c : commands) s.append("            case ").append(lit(c)).append(": c_").append(c).append("(player); return true;\n");
        s.append("            default: return false;\n        }\n    }\n}\n");
        return new Generated(PACKAGE + "." + cls, s.toString(), signature, decls);
    }

    // ---------- statements ----------
    private static void emitStmts(StringBuilder sb, List<Stmt> stmts, int ind) { for (Stmt s : stmts) emit(sb, s, ind); }

    private static void emit(StringBuilder sb, Stmt s, int ind) {
        String pad = "    ".repeat(ind);
        if (s instanceof Let l) {
            String javaType = l.type.java;
            // Use concrete implementation types for collection literals
            if (l.init instanceof Call c) {
                if (c.name.equals("list")) javaType = "java.util.ArrayList<Integer>";
                else if (c.name.equals("map")) javaType = "java.util.HashMap<String, Integer>";
                else if (c.name.equals("set")) javaType = "java.util.HashSet<Integer>";
            }
            sb.append(pad).append(javaType).append(" v_").append(l.name).append(" = ").append(expr(l.init)).append(";\n");
        } else if (s instanceof Assign a) sb.append(pad).append("v_").append(a.name).append(" = ").append(expr(a.value)).append(";\n");
        else if (s instanceof If i) emitIf(sb, i, ind, false);
        else if (s instanceof While w) {
            sb.append(pad).append("while (Nova.cond(").append(expr(w.cond)).append(")) {\n");
            emitStmts(sb, w.body.stmts, ind + 1);
            sb.append(pad).append("}\n");
        } else if (s instanceof For f) {
            String iterableExpr = expr(f.iterable);
            Type iterableType = f.iterable.type;
            String elementType = "int"; // default
            String actualIterable = iterableExpr;
            if (iterableType == Type.LIST || iterableType == Type.SET) {
                elementType = "Integer";
            } else if (iterableType == Type.MAP) {
                elementType = "java.util.Map.Entry<String, Integer>";
                actualIterable = iterableExpr + ".entrySet()";
            }
            // Check if iterable is a Java array (Type.ARRAY would be the Nova array type if it existed)
            // Nova doesn't have native arrays - LIST/MAP/SET are used instead
            // This check is kept for potential future array support
            if (iterableType == Type.ARRAY || (iterableType != Type.LIST && iterableType != Type.SET && iterableType != Type.MAP && iterableExpr.contains("[]"))) {
                sb.append(pad).append("for (int v_").append(f.var).append(" : ").append(iterableExpr).append(") {\n");
            } else {
                sb.append(pad).append("for (").append(elementType).append(" v_").append(f.var).append(" : ").append(actualIterable).append(") {\n");
            }
            emitStmts(sb, f.body.stmts, ind + 1);
            sb.append(pad).append("}\n");
        } else if (s instanceof Return r) sb.append(pad).append("return").append(r.value == null ? "" : " " + expr(r.value)).append(";\n");
        else if (s instanceof ExprStmt e) sb.append(pad).append(expr(e.expr)).append(";\n");
        else if (s instanceof Block b) { sb.append(pad).append("{\n"); emitStmts(sb, b.stmts, ind + 1); sb.append(pad).append("}\n"); }
    }

    private static void emitIf(StringBuilder sb, If i, int ind, boolean isElseIf) {
        String pad = "    ".repeat(ind);
        sb.append(isElseIf ? " else if (" : pad + "if (").append(expr(i.cond)).append(") {\n");
        emitStmts(sb, i.then.stmts, ind + 1);
        sb.append(pad).append("}");
        if (i.otherwise instanceof If next) emitIf(sb, next, ind, true);
        else if (i.otherwise instanceof Block b) { sb.append(" else {\n"); emitStmts(sb, b.stmts, ind + 1); sb.append(pad).append("}\n"); }
        else sb.append('\n');
    }

    // ---------- expressions ----------
    static String expr(Expr e) {
        if (e instanceof IntLit i) return Long.toString(i.value);
        if (e instanceof FloatLit f) return f.text;
        if (e instanceof StrLit s) return lit(s.value);
        if (e instanceof BoolLit b) return Boolean.toString(b.value);
        if (e instanceof Ident id) return "v_" + id.name;
        if (e instanceof Unary u) return "(" + u.op + expr(u.operand) + ")";
        if (e instanceof Binary b) {
            Type l = b.left.type, r = b.right.type;
            if (b.op.equals("+") && (l == Type.STRING || r == Type.STRING))
                return "(String.valueOf(" + expr(b.left) + ") + String.valueOf(" + expr(b.right) + "))";
            if ((b.op.equals("==") || b.op.equals("!=")) && l == Type.STRING)
                return (b.op.equals("!=") ? "(!" : "(") + expr(b.left) + ".equals(" + expr(b.right) + "))";
            return "(" + expr(b.left) + " " + b.op + " " + expr(b.right) + ")";
        }
        if (e instanceof Call c) {
            if (c.name.equals("log")) return "Nova.log(MOD_ID, " + expr(c.args.get(0)) + ")";
            if (c.name.equals("list")) return "new java.util.ArrayList<Integer>()";
            if (c.name.equals("map")) return "new java.util.HashMap<String, Integer>()";
            if (c.name.equals("set")) return "new java.util.HashSet<Integer>()";
            return "f_" + c.name + "(" + args(c.args) + ")";
        }
        if (e instanceof MethodCall m) {
            // Handle Map.Entry methods (get_key -> getKey, get_value -> getValue)
            Type targetType = m.target.type;
            if (targetType == Type.MAP && (m.name.equals("get_key") || m.name.equals("get_value"))) {
                String javaMethod = m.name.equals("get_key") ? "getKey" : "getValue";
                return expr(m.target) + "." + javaMethod + "()";
            }
            return expr(m.target) + "." + m.javaName + "(" + args(m.args) + ")";
        }
        if (e instanceof Member m) return expr(m.target) + "." + m.javaName + "()";
        throw new IllegalStateException("unhandled expression " + e.getClass());
    }

    private static String args(List<Expr> a) {
        StringJoiner j = new StringJoiner(", ");
        for (Expr x : a) j.add(expr(x));
        return j.toString();
    }

    private static String props(List<Property> props) {
        List<Property> sorted = new ArrayList<>(props);
        sorted.sort(Comparator.comparing(Property::key));
        StringBuilder sb = new StringBuilder();
        for (Property p : sorted) {
            sb.append(' ').append(p.key()).append('=');
            Expr v = p.value();
            if (v instanceof StrLit s) sb.append(lit(s.value));
            else if (v instanceof IntLit i) sb.append(i.value);
            else if (v instanceof FloatLit f) sb.append(f.text);
            else if (v instanceof Ident id) sb.append(id.name);
        }
        return sb.toString();
    }

    private static String joinLits(Collection<String> xs) {
        StringJoiner j = new StringJoiner(", ");
        for (String x : xs) j.add(lit(x));
        return j.toString();
    }

    /** Java string literal with every non-printable/non-ASCII char escaped. */
    static String lit(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> { if (c < 0x20 || c > 0x7e) sb.append(String.format("\\u%04x", (int) c)); else sb.append(c); }
            }
        }
        return sb.append('"').toString();
    }
}
