package dev.nova.compiler;

import dev.nova.compiler.Ast.*;
import java.util.*;
import java.util.regex.Pattern;

/** Semantic analysis: scopes, types, declaration rules. Annotates Expr.type for the backend. */
public final class Checker {
    /** Events the runtime can fire, with their parameter types. */
    public static final Map<String, List<Type>> EVENTS = new LinkedHashMap<>();
    static {
        EVENTS.put("player_join", List.of(Type.PLAYER));
        EVENTS.put("player_leave", List.of(Type.PLAYER));
        EVENTS.put("tick", List.of(Type.INT));
        EVENTS.put("game_start", List.of()); // fired by the Nova launcher right before Minecraft's main()
        EVENTS.put("game_stop", List.of());  // fired from a JVM shutdown hook (not guaranteed if the process is halted)
        // Minecraft gameplay events (fired from NovaHooks via bytecode hooks)
        EVENTS.put("block_break", List.of(Type.PLAYER, Type.BLOCK_POS));
        EVENTS.put("block_place", List.of(Type.BLOCK_EVENT, Type.PLAYER));
        EVENTS.put("entity_death", List.of(Type.ENTITY_EVENT));
        EVENTS.put("player_heal", List.of(Type.PLAYER, Type.FLOAT));
        EVENTS.put("client_chat", List.of(Type.CHAT_EVENT));
        EVENTS.put("server_chat", List.of(Type.CHAT_EVENT));
        EVENTS.put("screen_open", List.of(Type.SCREEN_EVENT));
        EVENTS.put("screen_close", List.of(Type.SCREEN_EVENT));
        EVENTS.put("registries_ready", List.of());
        EVENTS.put("resource_reload", List.of());
        EVENTS.put("resource_pack_change", List.of());
        EVENTS.put("server_tick", List.of(Type.INT));
    }
    /** Methods of Player: name -> (java name, param types, return type). */
    record Sig(String java, List<Type> params, Type ret) {}
    static final Map<String, Sig> PLAYER_METHODS = Map.of(
            "send_message", new Sig("sendMessage", List.of(Type.STRING), Type.VOID),
            "heal", new Sig("heal", List.of(Type.FLOAT), Type.VOID));
    static final Map<String, Sig> PLAYER_PROPS = Map.of(
            "name", new Sig("name", List.of(), Type.STRING),
            "health", new Sig("health", List.of(), Type.FLOAT));

    // Collection methods (use INT as default element type; generics would be needed for full type safety)
    static final Map<String, Sig> LIST_METHODS = Map.of(
            "size", new Sig("size", List.of(), Type.INT),
            "add", new Sig("add", List.of(Type.INT), Type.BOOL), // simplified - element type would be generic
            "get", new Sig("get", List.of(Type.INT), Type.INT),
            "clear", new Sig("clear", List.of(), Type.VOID));
    static final Map<String, Sig> MAP_METHODS = Map.of(
            "size", new Sig("size", List.of(), Type.INT),
            "put", new Sig("put", List.of(Type.STRING, Type.INT), Type.INT), // simplified - key/value types would be generic
            "get", new Sig("get", List.of(Type.STRING), Type.INT), // simplified - value type would be generic
            "contains_key", new Sig("containsKey", List.of(Type.STRING), Type.BOOL), // simplified - key type would be generic
            "clear", new Sig("clear", List.of(), Type.VOID));
    static final Map<String, Sig> SET_METHODS = Map.of(
            "size", new Sig("size", List.of(), Type.INT),
            "add", new Sig("add", List.of(Type.INT), Type.BOOL), // simplified - element type would be generic
            "contains", new Sig("contains", List.of(Type.INT), Type.BOOL), // simplified - element type would be generic
            "clear", new Sig("clear", List.of(), Type.VOID));
    // Map.Entry methods (supports both snake_case and camelCase Nova syntax)
    static final Map<String, Sig> MAP_ENTRY_METHODS = Map.of(
            "get_key", new Sig("getKey", List.of(), Type.STRING),
            "getKey", new Sig("getKey", List.of(), Type.STRING),
            "get_value", new Sig("getValue", List.of(), Type.INT),
            "getValue", new Sig("getValue", List.of(), Type.INT));

    // String methods
    static final Map<String, Sig> STRING_METHODS = Map.of(
            "length", new Sig("length", List.of(), Type.INT),
            "starts_with", new Sig("startsWith", List.of(Type.STRING), Type.BOOL),
            "ends_with", new Sig("endsWith", List.of(Type.STRING), Type.BOOL),
            "contains", new Sig("contains", List.of(Type.STRING), Type.BOOL),
            "to_upper", new Sig("toUpperCase", List.of(), Type.STRING),
            "to_lower", new Sig("toLowerCase", List.of(), Type.STRING),
            "trim", new Sig("trim", List.of(), Type.STRING));

    // Event type properties
    static final Map<String, Sig> BLOCK_POS_PROPS = Map.of(
            "x", new Sig("x", List.of(), Type.INT),
            "y", new Sig("y", List.of(), Type.INT),
            "z", new Sig("z", List.of(), Type.INT));
    static final Map<String, Sig> BLOCK_EVENT_PROPS = Map.of(
            "type", new Sig("type", List.of(), Type.STRING),
            "pos", new Sig("pos", List.of(), Type.BLOCK_POS),
            "block_id", new Sig("blockId", List.of(), Type.STRING),
            "blockId", new Sig("blockId", List.of(), Type.STRING));
    static final Map<String, Sig> ENTITY_EVENT_PROPS = Map.of(
            "type", new Sig("type", List.of(), Type.STRING),
            "entity_id", new Sig("entityId", List.of(), Type.STRING),
            "entityId", new Sig("entityId", List.of(), Type.STRING),
            "minecraft_entity", new Sig("minecraftEntity", List.of(), Type.ERROR),
            "minecraftEntity", new Sig("minecraftEntity", List.of(), Type.ERROR));
    static final Map<String, Sig> CHAT_EVENT_PROPS = Map.of(
            "type", new Sig("type", List.of(), Type.STRING),
            "player", new Sig("player", List.of(), Type.PLAYER),
            "message", new Sig("message", List.of(), Type.STRING));
    static final Map<String, Sig> SCREEN_EVENT_PROPS = Map.of(
            "type", new Sig("type", List.of(), Type.STRING),
            "screen_class", new Sig("screenClass", List.of(), Type.STRING),
            "screenClass", new Sig("screenClass", List.of(), Type.STRING),
            "screen", new Sig("screen", List.of(), Type.ERROR));

    /** Property schema for declarations. */
    record Spec(Type type, Set<String> enumValues, boolean required, long min, long max) {}
    static final Set<String> RARITIES = new LinkedHashSet<>(List.of("common", "uncommon", "rare", "epic"));
    static final Map<String, Spec> MOD_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> ITEM_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> BLOCK_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> CREATIVE_TAB_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> RECIPE_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> ENTITY_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> BLOCK_ENTITY_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> LOOT_TABLE_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> TAG_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> FLUID_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> PARTICLE_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> SOUND_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> DIMENSION_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> BIOME_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> EFFECT_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> ENCHANTMENT_PROPS = new LinkedHashMap<>();
    static final Map<String, Spec> COMMAND_PROPS = new LinkedHashMap<>();
    static {
        MOD_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        MOD_PROPS.put("version", new Spec(Type.STRING, null, true, 0, 0));
        ITEM_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        ITEM_PROPS.put("texture", new Spec(Type.STRING, null, false, 0, 0));
        ITEM_PROPS.put("stack_size", new Spec(Type.INT, null, false, 1, 64));
        ITEM_PROPS.put("rarity", new Spec(Type.STRING, RARITIES, false, 0, 0));
        ITEM_PROPS.put("fire_resistant", new Spec(Type.BOOL, null, false, 0, 0));
        BLOCK_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        BLOCK_PROPS.put("texture", new Spec(Type.STRING, null, false, 0, 0));
        BLOCK_PROPS.put("hardness", new Spec(Type.FLOAT, null, false, 0, 1000));
        BLOCK_PROPS.put("resistance", new Spec(Type.FLOAT, null, false, 0, 1000));
        BLOCK_PROPS.put("light_level", new Spec(Type.INT, null, false, 0, 15));
        BLOCK_PROPS.put("sound_type", new Spec(Type.STRING, null, false, 0, 0));
        BLOCK_PROPS.put("map_color", new Spec(Type.STRING, null, false, 0, 0));
        BLOCK_PROPS.put("requires_correct_tool", new Spec(Type.BOOL, null, false, 0, 0));
        BLOCK_PROPS.put("no_collision", new Spec(Type.BOOL, null, false, 0, 0));
        BLOCK_PROPS.put("no_occlusion", new Spec(Type.BOOL, null, false, 0, 0));
        BLOCK_PROPS.put("creative_tab", new Spec(Type.STRING, null, false, 0, 0));
        CREATIVE_TAB_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        CREATIVE_TAB_PROPS.put("title", new Spec(Type.STRING, null, true, 0, 0));
        CREATIVE_TAB_PROPS.put("icon", new Spec(Type.STRING, null, false, 0, 0)); // item id for icon

        // Recipe properties (crafting, smelting, etc.)
        RECIPE_PROPS.put("type", new Spec(Type.STRING, new LinkedHashSet<>(List.of("crafting_shaped", "crafting_shapeless", "smelting", "blasting", "smoking", "campfire_cooking", "stonecutting", "smithing")), true, 0, 0));
        RECIPE_PROPS.put("group", new Spec(Type.STRING, null, false, 0, 0));
        RECIPE_PROPS.put("pattern", new Spec(Type.STRING, null, false, 0, 0)); // for shaped: array of strings
        RECIPE_PROPS.put("key", new Spec(Type.STRING, null, false, 0, 0)); // JSON for key mapping
        RECIPE_PROPS.put("ingredients", new Spec(Type.STRING, null, false, 0, 0)); // for shapeless/smelting: JSON array
        RECIPE_PROPS.put("result", new Spec(Type.STRING, null, true, 0, 0)); // item id
        RECIPE_PROPS.put("count", new Spec(Type.INT, null, false, 1, 64));
        RECIPE_PROPS.put("experience", new Spec(Type.FLOAT, null, false, 0, 1000));
        RECIPE_PROPS.put("cooking_time", new Spec(Type.INT, null, false, 0, 6000));

        // Entity properties
        ENTITY_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        ENTITY_PROPS.put("texture", new Spec(Type.STRING, null, false, 0, 0));
        ENTITY_PROPS.put("width", new Spec(Type.FLOAT, null, false, 0, 16));
        ENTITY_PROPS.put("height", new Spec(Type.FLOAT, null, false, 0, 16));
        ENTITY_PROPS.put("category", new Spec(Type.STRING, new LinkedHashSet<>(List.of("mob", "creature", "ambient", "water_creature", "water_ambient", "misc")), false, 0, 0));
        ENTITY_PROPS.put("spawn_egg_color", new Spec(Type.STRING, null, false, 0, 0));
        ENTITY_PROPS.put("spawn_egg_spots", new Spec(Type.STRING, null, false, 0, 0));

        // Block Entity properties
        BLOCK_ENTITY_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        BLOCK_ENTITY_PROPS.put("block", new Spec(Type.STRING, null, true, 0, 0)); // associated block id

        // Loot Table properties
        LOOT_TABLE_PROPS.put("type", new Spec(Type.STRING, new LinkedHashSet<>(List.of("block", "entity", "chest", "fishing", "gift")), true, 0, 0));
        LOOT_TABLE_PROPS.put("entries", new Spec(Type.STRING, null, true, 0, 0)); // JSON array of entries

        // Tag properties
        TAG_PROPS.put("type", new Spec(Type.STRING, new LinkedHashSet<>(List.of("block", "item", "entity_type", "fluid", "biome")), true, 0, 0));
        TAG_PROPS.put("values", new Spec(Type.STRING, null, true, 0, 0)); // JSON array of ids

        // Fluid properties
        FLUID_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        FLUID_PROPS.put("texture_still", new Spec(Type.STRING, null, false, 0, 0));
        FLUID_PROPS.put("texture_flowing", new Spec(Type.STRING, null, false, 0, 0));
        FLUID_PROPS.put("color", new Spec(Type.STRING, null, false, 0, 0)); // hex color
        FLUID_PROPS.put("bucket_color", new Spec(Type.STRING, null, false, 0, 0));
        FLUID_PROPS.put("viscosity", new Spec(Type.INT, null, false, 0, 2000));
        FLUID_PROPS.put("density", new Spec(Type.INT, null, false, 0, 2000));
        FLUID_PROPS.put("luminosity", new Spec(Type.INT, null, false, 0, 15));
        FLUID_PROPS.put("is_source", new Spec(Type.BOOL, null, false, 0, 0));

        // Particle properties
        PARTICLE_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        PARTICLE_PROPS.put("texture", new Spec(Type.STRING, null, false, 0, 0));
        PARTICLE_PROPS.put("type", new Spec(Type.STRING, new LinkedHashSet<>(List.of("basic", "animated", "colored", "textured")), false, 0, 0));

        // Sound properties
        SOUND_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        SOUND_PROPS.put("category", new Spec(Type.STRING, new LinkedHashSet<>(List.of("master", "music", "record", "weather", "block", "hostile", "neutral", "player", "ambient", "voice")), false, 0, 0));
        SOUND_PROPS.put("sound_file", new Spec(Type.STRING, null, true, 0, 0)); // path to .ogg
        SOUND_PROPS.put("volume", new Spec(Type.FLOAT, null, false, 0, 10));
        SOUND_PROPS.put("pitch", new Spec(Type.FLOAT, null, false, 0, 2));

        // Dimension properties
        DIMENSION_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        DIMENSION_PROPS.put("type", new Spec(Type.STRING, new LinkedHashSet<>(List.of("overworld", "the_nether", "the_end", "custom")), false, 0, 0));
        DIMENSION_PROPS.put("ambient_light", new Spec(Type.FLOAT, null, false, 0, 1));
        DIMENSION_PROPS.put("has_sky_light", new Spec(Type.BOOL, null, false, 0, 0));
        DIMENSION_PROPS.put("has_ceiling", new Spec(Type.BOOL, null, false, 0, 0));
        DIMENSION_PROPS.put("ultrawarm", new Spec(Type.BOOL, null, false, 0, 0));
        DIMENSION_PROPS.put("natural", new Spec(Type.BOOL, null, false, 0, 0));
        DIMENSION_PROPS.put("coordinate_scale", new Spec(Type.FLOAT, null, false, 0, 1000));
        DIMENSION_PROPS.put("piglin_safe", new Spec(Type.BOOL, null, false, 0, 0));
        DIMENSION_PROPS.put("bed_works", new Spec(Type.BOOL, null, false, 0, 0));
        DIMENSION_PROPS.put("respawn_anchor_works", new Spec(Type.BOOL, null, false, 0, 0));
        DIMENSION_PROPS.put("has_raids", new Spec(Type.BOOL, null, false, 0, 0));
        DIMENSION_PROPS.put("logical_height", new Spec(Type.INT, null, false, 0, 384));
        DIMENSION_PROPS.put("infiniburn", new Spec(Type.STRING, null, false, 0, 0)); // tag id
        DIMENSION_PROPS.put("effects", new Spec(Type.STRING, new LinkedHashSet<>(List.of("overworld", "the_nether", "the_end", "none")), false, 0, 0));

        // Biome properties
        BIOME_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        BIOME_PROPS.put("temperature", new Spec(Type.FLOAT, null, false, -2, 2));
        BIOME_PROPS.put("downfall", new Spec(Type.FLOAT, null, false, 0, 1));
        BIOME_PROPS.put("category", new Spec(Type.STRING, new LinkedHashSet<>(List.of("none", "taiga", "extreme_hills", "jungle", "mesa", "plains", "savanna", "icy", "the_end", "beach", "forest", "ocean", "desert", "river", "swamp", "mushroom", "nether_wastes", "the_nether", "basalt_deltas", "crimson_forest", "warped_forest", "soul_sand_valley")), false, 0, 0));
        BIOME_PROPS.put("depth", new Spec(Type.FLOAT, null, false, -2, 2));
        BIOME_PROPS.put("scale", new Spec(Type.FLOAT, null, false, 0, 2));
        BIOME_PROPS.put("surface_builder", new Spec(Type.STRING, null, false, 0, 0));

        // Effect properties
        EFFECT_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        EFFECT_PROPS.put("color", new Spec(Type.STRING, null, true, 0, 0)); // hex color
        EFFECT_PROPS.put("instant", new Spec(Type.BOOL, null, false, 0, 0));
        EFFECT_PROPS.put("beneficial", new Spec(Type.BOOL, null, false, 0, 0));
        EFFECT_PROPS.put("display_name", new Spec(Type.STRING, null, false, 0, 0));

        // Enchantment properties
        ENCHANTMENT_PROPS.put("name", new Spec(Type.STRING, null, true, 0, 0));
        ENCHANTMENT_PROPS.put("type", new Spec(Type.STRING, new LinkedHashSet<>(List.of("armor", "armor_feet", "armor_legs", "armor_chest", "armor_head", "weapon", "digger", "fishing_rod", "trident", "crossbow", "mace", "wearable", "breakable", "vanishable")), true, 0, 0));
        ENCHANTMENT_PROPS.put("max_level", new Spec(Type.INT, null, false, 1, 5));
        ENCHANTMENT_PROPS.put("min_cost", new Spec(Type.INT, null, false, 0, 100));
        ENCHANTMENT_PROPS.put("max_cost", new Spec(Type.INT, null, false, 0, 100));
        ENCHANTMENT_PROPS.put("anvil_cost", new Spec(Type.INT, null, false, 0, 100));
        ENCHANTMENT_PROPS.put("supported_items", new Spec(Type.STRING, null, false, 0, 0)); // tag id

        COMMAND_PROPS.put("description", new Spec(Type.STRING, null, true, 0, 0));
    }
    private static final Pattern MOD_ID = Pattern.compile("[a-z][a-z0-9_]{1,63}");
    private static final Pattern SNAKE = Pattern.compile("[a-z][a-z0-9_]*");
    private static final Pattern SEMVER = Pattern.compile("\\d+\\.\\d+\\.\\d+");

    private record Var(Type type, boolean mutable) {}
    private record FnSig(List<Type> params, Type ret) {}

    private final String file;
    private final List<Diagnostic> diags;
    private final Map<String, FnSig> fns = new LinkedHashMap<>();
    private final Deque<Map<String, Var>> scopes = new ArrayDeque<>();
    private Type currentReturn = Type.VOID;

    public Checker(String file, List<Diagnostic> diags) { this.file = file; this.diags = diags; }

    public void check(Program prog) {
        int mods = 0;
        Set<String> seen = new HashSet<>();
        for (Decl d : prog.decls()) {
            if (d instanceof ModDecl m) {
                if (++mods > 1) error("NOVA2002", "only one mod declaration is allowed per file", "remove this declaration", m.pos);
            } else if (d instanceof FnDecl f) {
                if (f.name.equals("log")) error("NOVA2010", "'log' is a built-in function and cannot be redefined", "choose another name", f.pos);
                else if (fns.containsKey(f.name)) error("NOVA2010", "function '" + f.name + "' is already defined", "rename one of them", f.pos);
                else fns.put(f.name, new FnSig(f.params.stream().map(Param::type).toList(), f.returnType));
            } else if (d instanceof EventDecl e) {
                if (!seen.add("on:" + e.event)) error("NOVA2011", "event handler for '" + e.event + "' is already defined", "merge the two handlers", e.pos);
            } else if (d instanceof CommandDecl c) {
                if (!seen.add("cmd:" + c.name)) error("NOVA2011", "command '" + c.name + "' is already defined", "rename one of them", c.pos);
            } else if (d instanceof ObjectDecl o) {
                if (!seen.add(o.kind + ":" + o.id)) error("NOVA2011", o.kind + " '" + o.id + "' is already defined", "use a unique id", o.pos);
            } else if (d instanceof ImportDecl imp) {
                // Import declarations are handled during resolution phase
                if (!seen.add("import:" + imp.module)) error("NOVA2011", "module '" + imp.module + "' is already imported", "remove duplicate import", d.pos);
            } else if (d instanceof ModuleDecl mod) {
                if (!seen.add("module:" + mod.name)) error("NOVA2011", "module '" + mod.name + "' is already declared", "use a unique module name", d.pos);
            }
        }
        if (mods == 0) diags.add(Diagnostic.error("NOVA2001", "missing mod declaration", "add: mod \"my_mod\" { name = \"My Mod\"  version = \"1.0.0\" }", file, 1, 1, 1));

        for (Decl d : prog.decls()) {
            if (d instanceof ModDecl m) checkMod(m);
            else if (d instanceof FnDecl f) checkFn(f);
            else if (d instanceof EventDecl e) checkEvent(e);
            else if (d instanceof CommandDecl c) checkCommand(c);
            else if (d instanceof ObjectDecl o) checkObject(o);
            else if (d instanceof ImportDecl imp) checkImport(imp);
            else if (d instanceof ModuleDecl mod) checkModule(mod);
        }
    }

    // ---------- declarations ----------
    private void checkMod(ModDecl m) {
        if (!MOD_ID.matcher(m.id).matches())
            error("NOVA2004", "invalid mod id '" + m.id + "'", "use 2-64 chars: lowercase letters, digits, '_' (start with a letter)", m.pos);
        checkProps(m.props, MOD_PROPS, "mod", m.pos);
        for (Property p : m.props)
            if (p.key().equals("version") && p.value() instanceof StrLit s && !SEMVER.matcher(s.value).matches())
                error("NOVA2007", "version '" + s.value + "' is not of the form MAJOR.MINOR.PATCH", "e.g. \"1.0.0\"", p.value().pos);
    }

    private void checkFn(FnDecl f) {
        scopes.clear(); scopes.push(new HashMap<>());
        for (Param p : f.params) declare(p.name(), new Var(p.type(), false), p.pos());
        currentReturn = f.returnType;
        checkBlock(f.body, false);
        if (f.returnType != Type.VOID && !alwaysReturns(f.body))
            error("NOVA2053", "function '" + f.name + "' may finish without returning a value", "make sure every path ends with 'return <" + f.returnType.nova + ">'", f.pos);
    }

    private void checkEvent(EventDecl e) {
        List<Type> expected = EVENTS.get(e.event);
        if (expected == null) {
            error("NOVA2031", "unknown event '" + e.event + "'", suggest(e.event, EVENTS.keySet(), "available events: " + String.join(", ", EVENTS.keySet())), e.pos);
            return;
        }
        if (expected.size() != e.params.size()) {
            error("NOVA2030", "event '" + e.event + "' takes " + expected.size() + " parameter(s) but the handler declares " + e.params.size(),
                    "write: on " + e.event + "(" + String.join(", ", paramNames(expected)) + ")", e.pos);
            return;
        }
        scopes.clear(); scopes.push(new HashMap<>());
        for (int i = 0; i < expected.size(); i++) declare(e.params.get(i).name(), new Var(expected.get(i), false), e.params.get(i).pos());
        currentReturn = Type.VOID;
        checkBlock(e.body, false);
    }

    private static List<String> paramNames(List<Type> ts) {
        List<String> r = new ArrayList<>();
        for (Type t : ts) r.add(t == Type.PLAYER ? "player" : "n");
        return r;
    }

    private void checkCommand(CommandDecl c) {
        if (!SNAKE.matcher(c.name).matches())
            error("NOVA2006", "invalid command name '" + c.name + "'", "use lowercase letters, digits and '_'", c.pos);
        checkProps(c.props, COMMAND_PROPS, "command", c.pos);
        if (c.body == null) { error("NOVA2032", "command '" + c.name + "' has no execute block", "add: execute(player) { ... }", c.pos); return; }
        if (c.params.size() != 1) { error("NOVA2033", "execute takes exactly one parameter (the player)", "write: execute(player) { ... }", c.params.isEmpty() ? c.pos : c.params.get(0).pos()); return; }
        scopes.clear(); scopes.push(new HashMap<>());
        declare(c.params.get(0).name(), new Var(Type.PLAYER, false), c.params.get(0).pos());
        currentReturn = Type.VOID;
        checkBlock(c.body, false);
    }

    private void checkObject(ObjectDecl o) {
        if (!SNAKE.matcher(o.id).matches())
            error("NOVA2005", "invalid " + o.kind + " id '" + o.id + "'", "use lowercase letters, digits and '_'", o.pos);
        switch (o.kind) {
            case "item": checkProps(o.props, ITEM_PROPS, "item", o.pos); break;
            case "block": checkProps(o.props, BLOCK_PROPS, "block", o.pos); break;
            case "creative_tab": checkProps(o.props, CREATIVE_TAB_PROPS, "creative_tab", o.pos); break;
            case "recipe": checkProps(o.props, RECIPE_PROPS, "recipe", o.pos); break;
            case "entity": checkProps(o.props, ENTITY_PROPS, "entity", o.pos); break;
            case "block_entity": checkProps(o.props, BLOCK_ENTITY_PROPS, "block_entity", o.pos); break;
            case "loot_table": checkProps(o.props, LOOT_TABLE_PROPS, "loot_table", o.pos); break;
            case "tag": checkProps(o.props, TAG_PROPS, "tag", o.pos); break;
            case "fluid": checkProps(o.props, FLUID_PROPS, "fluid", o.pos); break;
            case "particle": checkProps(o.props, PARTICLE_PROPS, "particle", o.pos); break;
            case "sound": checkProps(o.props, SOUND_PROPS, "sound", o.pos); break;
            case "dimension": checkProps(o.props, DIMENSION_PROPS, "dimension", o.pos); break;
            case "biome": checkProps(o.props, BIOME_PROPS, "biome", o.pos); break;
            case "effect": checkProps(o.props, EFFECT_PROPS, "effect", o.pos); break;
            case "enchantment": checkProps(o.props, ENCHANTMENT_PROPS, "enchantment", o.pos); break;
            default:
                error("NOVA2003", "unknown declaration kind '" + o.kind + "'", "use 'item', 'block', 'creative_tab', 'recipe', 'entity', 'block_entity', 'loot_table', 'tag', 'fluid', 'particle', 'sound', 'dimension', 'biome', 'effect', or 'enchantment'", o.pos);
        }
    }

    private void checkImport(ImportDecl imp) {
        diags.add(new Diagnostic(Diagnostic.Severity.WARNING, "NOVA2074",
                "Import is recorded as metadata only. External symbols are unavailable.",
                "Define functions in this entry file. Supply project dependencies through nova.mod.json.",
                file, imp.pos.line(), imp.pos.col(), imp.pos.length()));
        if (imp.module.isEmpty()) {
            error("NOVA2070", "import requires a module name", "write: import my_module", imp.pos);
        }
    }

    private void checkModule(ModuleDecl mod) {
        if (!SNAKE.matcher(mod.name).matches()) {
            error("NOVA2071", "invalid module name '" + mod.name + "'", "use lowercase letters, digits and '_'", mod.pos);
        }
        // Validate exports/opens reference valid packages
        for (String exp : mod.exports) {
            if (!SNAKE.matcher(exp).matches()) {
                error("NOVA2072", "invalid export '" + exp + "'", "use lowercase letters, digits and '_'", mod.pos);
            }
        }
        for (String op : mod.opens) {
            if (!SNAKE.matcher(op).matches()) {
                error("NOVA2073", "invalid open '" + op + "'", "use lowercase letters, digits and '_'", mod.pos);
            }
        }
    }

    private void checkProps(List<Property> props, Map<String, Spec> schema, String what, Pos at) {
        Set<String> seen = new HashSet<>();
        for (Property p : props) {
            Spec s = schema.get(p.key());
            if (s == null) {
                error("NOVA2003", "unknown property '" + p.key() + "' for " + what, suggest(p.key(), schema.keySet(), "valid properties: " + String.join(", ", schema.keySet())), p.pos());
                continue;
            }
            if (!seen.add(p.key())) { error("NOVA2008", "property '" + p.key() + "' is set more than once", "remove the duplicate", p.pos()); continue; }
            checkPropValue(p, s);
        }
        for (Map.Entry<String, Spec> e : schema.entrySet())
            if (e.getValue().required() && !seen.contains(e.getKey()))
                error("NOVA2009", what + " is missing required property '" + e.getKey() + "'", "add: " + e.getKey() + " = ...", at);
    }

    private void checkPropValue(Property p, Spec s) {
        Expr v = p.value();
        if (s.enumValues() != null) {
            String val = null;
            if (v instanceof Ident id) val = id.name;
            else if (v instanceof StrLit sl) val = sl.value;
            if (val != null && s.enumValues().contains(val)) {
                if (v instanceof Ident) v.type = Type.STRING;
                return;
            }
            error("NOVA2061", "invalid value for '" + p.key() + "'", "one of: " + String.join(", ", s.enumValues()), v.pos);
            return;
        }
        switch (s.type()) {
            case STRING:
                if (v instanceof StrLit) { v.type = Type.STRING; return; }
                break;
            case INT:
                if (v instanceof IntLit il) {
                    v.type = Type.INT;
                    if (il.value < s.min() || il.value > s.max()) error("NOVA2062", "'" + p.key() + "' must be between " + s.min() + " and " + s.max(), null, v.pos);
                    return;
                }
                break;
            case FLOAT:
                if (v instanceof IntLit il) { v.type = Type.INT; if (il.value > s.max()) error("NOVA2062", "'" + p.key() + "' must be at most " + s.max(), null, v.pos); return; }
                if (v instanceof FloatLit) { v.type = Type.FLOAT; return; }
                break;
            case BOOL:
                if (v instanceof BoolLit) { v.type = Type.BOOL; return; }
                break;
            default: break;
        }
        error("NOVA2063", "property '" + p.key() + "' expects a literal " + s.type().nova, "write a constant value, e.g. " + example(s.type()), v.pos);
    }
    private static String example(Type t) { return switch (t) { case STRING -> "\"text\""; case INT -> "64"; default -> "1.5"; }; }

    // ---------- statements ----------
    private void checkBlock(Block b, boolean newScope) {
        if (newScope) scopes.push(new HashMap<>());
        boolean reported = false;
        for (int i = 0; i < b.stmts.size(); i++) {
            Stmt s = b.stmts.get(i);
            if (i > 0 && b.stmts.get(i - 1) instanceof Return && !reported) {
                error("NOVA2052", "unreachable code after 'return'", "remove this statement", s.pos);
                reported = true;
            }
            checkStmt(s);
        }
        if (newScope) scopes.pop();
    }

    private void checkStmt(Stmt s) {
        if (s instanceof Let l) {
            Type t = value(l.init);
            // If initializer is list()/map()/set(), use concrete implementation type
            if (l.init instanceof Call c) {
                if (c.name.equals("list")) t = Type.LIST;
                else if (c.name.equals("map")) t = Type.MAP;
                else if (c.name.equals("set")) t = Type.SET;
            }
            if (l.declared != null) {
                if (!t.assignableTo(l.declared)) error("NOVA2042", "cannot initialize '" + l.name + "' of type " + l.declared.nova + " with a value of type " + t.nova, null, l.init.pos);
                t = l.declared;
            }
            l.type = t;
            declare(l.name, new Var(t, l.mutable), l.pos);
        } else if (s instanceof Assign a) {
            Var v = lookup(a.name);
            Type t = value(a.value);
            if (v == null) error("NOVA2012", "undefined variable '" + a.name + "'", suggest(a.name, allVars(), "declare it first with 'let' or 'var'"), a.pos);
            else {
                if (!v.mutable()) error("NOVA2020", "cannot assign to immutable variable '" + a.name + "'", "declare it with 'var' instead of 'let'", a.pos);
                if (!t.assignableTo(v.type())) error("NOVA2042", "cannot assign a value of type " + t.nova + " to '" + a.name + "' of type " + v.type().nova, null, a.value.pos);
            }
        } else if (s instanceof If i) {
            cond(i.cond);
            checkBlock(i.then, true);
            if (i.otherwise instanceof Block ob) checkBlock(ob, true);
            else if (i.otherwise != null) checkStmt(i.otherwise);
        } else if (s instanceof While w) {
            cond(w.cond);
            checkBlock(w.body, true);
        } else if (s instanceof For f) {
            Type iterType = value(f.iterable);
            Type elementType;
            if (iterType == Type.LIST || iterType == Type.SET) {
                elementType = Type.INT; // TODO: generic element type would come from parameterized type
            } else if (iterType == Type.MAP) {
                // For Map iteration, use a special pseudo-type for Map.Entry
                elementType = Type.MAP; // We'll handle Map.Entry methods specially
            } else {
                elementType = Type.INT; // default
            }
            declare(f.var, new Var(elementType, false), f.iterable.pos);
            checkBlock(f.body, true);
        } else if (s instanceof Return r) {
            if (currentReturn == Type.VOID) {
                if (r.value != null) error("NOVA2051", "this function does not return a value", "remove the value or declare a return type with '-> type'", r.value.pos);
            } else if (r.value == null) {
                error("NOVA2051", "missing return value (expected " + currentReturn.nova + ")", null, r.pos);
            } else {
                Type t = value(r.value);
                if (!t.assignableTo(currentReturn)) error("NOVA2042", "cannot return " + t.nova + " from a function returning " + currentReturn.nova, null, r.value.pos);
            }
        } else if (s instanceof ExprStmt e) {
            expr(e.expr);
        } else if (s instanceof Block b) {
            checkBlock(b, true);
        }
    }

    private void cond(Expr e) {
        Type t = value(e);
        if (t != Type.BOOL && t != Type.ERROR) error("NOVA2060", "condition must be bool but is " + t.nova, "use a comparison such as x > 0", e.pos);
    }

    private boolean alwaysReturns(Stmt s) {
        if (s instanceof Return) return true;
        if (s instanceof Block b) { for (Stmt x : b.stmts) if (alwaysReturns(x)) return true; return false; }
        if (s instanceof If i) return i.otherwise != null && alwaysReturns(i.then) && alwaysReturns(i.otherwise);
        return false;
    }

    // ---------- expressions ----------
    /** Like expr, but a void result is an error (values are needed here). */
    private Type value(Expr e) {
        Type t = expr(e);
        if (t == Type.VOID) { error("NOVA2041", "this call returns no value", "it cannot be used inside an expression", e.pos); e.type = Type.ERROR; return Type.ERROR; }
        return t;
    }

    private Type expr(Expr e) {
        Type t = exprInner(e);
        e.type = t;
        return t;
    }

    private Type exprInner(Expr e) {
        if (e instanceof IntLit) return Type.INT;
        if (e instanceof FloatLit) return Type.FLOAT;
        if (e instanceof StrLit) return Type.STRING;
        if (e instanceof BoolLit) return Type.BOOL;
        if (e instanceof Ident id) {
            Var v = lookup(id.name);
            if (v == null) { error("NOVA2012", "undefined variable '" + id.name + "'", suggest(id.name, allVars(), "declare it first with 'let' or 'var'"), id.pos); return Type.ERROR; }
            return v.type();
        }
        if (e instanceof Unary u) {
            Type t = value(u.operand);
            if (t == Type.ERROR) return Type.ERROR;
            if (u.op.equals("!")) { if (t == Type.BOOL) return Type.BOOL; error("NOVA2043", "operator '!' needs bool but got " + t.nova, null, u.pos); return Type.ERROR; }
            if (t.numeric()) return t;
            error("NOVA2043", "operator '-' needs int or float but got " + t.nova, null, u.pos);
            return Type.ERROR;
        }
        if (e instanceof Binary b) return binary(b);
        if (e instanceof Call c) return call(c);
        if (e instanceof MethodCall m) return methodCall(m);
        if (e instanceof Member m) {
            Type t = value(m.target);
            if (t == Type.ERROR) return Type.ERROR;
            Sig sig = null;
            String hint = null;
            if (t == Type.PLAYER) {
                sig = PLAYER_PROPS.get(m.name);
                hint = suggest(m.name, PLAYER_PROPS.keySet(), "Player properties: name, health");
            } else if (t == Type.BLOCK_POS) {
                sig = BLOCK_POS_PROPS.get(m.name);
                hint = suggest(m.name, BLOCK_POS_PROPS.keySet(), "BlockPos properties: x, y, z");
            } else if (t == Type.BLOCK_EVENT) {
                sig = BLOCK_EVENT_PROPS.get(m.name);
                hint = suggest(m.name, BLOCK_EVENT_PROPS.keySet(), "BlockEvent properties: type, pos, block_id");
            } else if (t == Type.ENTITY_EVENT) {
                sig = ENTITY_EVENT_PROPS.get(m.name);
                hint = suggest(m.name, ENTITY_EVENT_PROPS.keySet(), "EntityEvent properties: type, entity_id");
            } else if (t == Type.CHAT_EVENT) {
                sig = CHAT_EVENT_PROPS.get(m.name);
                hint = suggest(m.name, CHAT_EVENT_PROPS.keySet(), "ChatEvent properties: type, player, message");
            } else if (t == Type.SCREEN_EVENT) {
                sig = SCREEN_EVENT_PROPS.get(m.name);
                hint = suggest(m.name, SCREEN_EVENT_PROPS.keySet(), "ScreenEvent properties: type, screen_class");
            }
            if (sig == null) {
                error("NOVA2044", "type " + t.nova + " has no property '" + m.name + "'", hint, m.pos);
                return Type.ERROR;
            }
            m.javaName = sig.java();
            return sig.ret();
        }
        throw new IllegalStateException("unhandled expression " + e.getClass());
    }

    private Type binary(Binary b) {
        Type l = value(b.left), r = value(b.right);
        if (l == Type.ERROR || r == Type.ERROR) return Type.ERROR;
        switch (b.op) {
            case "+":
                if (l == Type.STRING || r == Type.STRING) {
                    if (l == Type.PLAYER || r == Type.PLAYER) break;
                    return Type.STRING;
                }
                if (l.numeric() && r.numeric()) return (l == Type.INT && r == Type.INT) ? Type.INT : Type.FLOAT;
                break;
            case "-": case "*": case "/": case "%":
                if (l.numeric() && r.numeric()) return (l == Type.INT && r == Type.INT) ? Type.INT : Type.FLOAT;
                break;
            case "<": case "<=": case ">": case ">=":
                if (l.numeric() && r.numeric()) return Type.BOOL;
                break;
            case "==": case "!=":
                if (l == r || (l.numeric() && r.numeric())) return Type.BOOL;
                break;
            case "&&": case "||":
                if (l == Type.BOOL && r == Type.BOOL) return Type.BOOL;
                break;
            default: break;
        }
        error("NOVA2043", "operator '" + b.op + "' cannot be applied to " + l.nova + " and " + r.nova,
                b.op.equals("+") ? "use a string on one side to concatenate" : null, b.pos);
        return Type.ERROR;
    }

    private Type call(Call c) {
        List<Type> params; Type ret;
        if (c.name.equals("log")) { params = List.of(Type.STRING); ret = Type.VOID; }
        else if (c.name.equals("list")) { params = List.of(); ret = Type.LIST; }
        else if (c.name.equals("map")) { params = List.of(); ret = Type.MAP; }
        else if (c.name.equals("set")) { params = List.of(); ret = Type.SET; }
        else {
            FnSig f = fns.get(c.name);
            if (f == null) {
                for (Expr a : c.args) expr(a);
                List<String> names = new ArrayList<>(fns.keySet()); names.add("log");
                error("NOVA2013", "undefined function '" + c.name + "'", suggest(c.name, names, "define it with: fn " + c.name + "(...) { ... }"), c.pos);
                return Type.ERROR;
            }
            params = f.params(); ret = f.ret();
        }
        checkArgs(c.name, c.args, params, c.pos);
        return ret;
    }

    private Type methodCall(MethodCall m) {
        Type t = value(m.target);
        if (t == Type.ERROR) { for (Expr a : m.args) expr(a); return Type.ERROR; }
        Sig sig = null;
        if (t == Type.PLAYER) sig = PLAYER_METHODS.get(m.name);
        else if (t == Type.LIST) sig = LIST_METHODS.get(m.name);
        else if (t == Type.MAP) {
            // First check Map methods, then Map.Entry methods (for for-loop iteration)
            sig = MAP_METHODS.get(m.name);
            if (sig == null) sig = MAP_ENTRY_METHODS.get(m.name);
        }
        else if (t == Type.SET) sig = SET_METHODS.get(m.name);
        else if (t == Type.STRING) sig = STRING_METHODS.get(m.name);
        if (sig == null) {
            for (Expr a : m.args) expr(a);
            String hint = null;
            if (t == Type.PLAYER) hint = suggest(m.name, PLAYER_METHODS.keySet(), "Player methods: send_message, heal");
            else if (t == Type.LIST) hint = suggest(m.name, LIST_METHODS.keySet(), "List methods: size, add, get, clear");
            else if (t == Type.MAP) hint = suggest(m.name, MAP_METHODS.keySet(), "Map methods: size, put, get, contains_key, clear");
            else if (t == Type.SET) hint = suggest(m.name, SET_METHODS.keySet(), "Set methods: size, add, contains, clear");
            else if (t == Type.STRING) hint = suggest(m.name, STRING_METHODS.keySet(), "String methods: length, starts_with, ends_with, contains, to_upper, to_lower, trim");
            error("NOVA2044", "type " + t.nova + " has no method '" + m.name + "'", hint, m.pos);
            return Type.ERROR;
        }
        m.javaName = sig.java();
        checkArgs(m.name, m.args, sig.params(), m.pos);
        return sig.ret();
    }

    private void checkArgs(String name, List<Expr> args, List<Type> params, Pos at) {
        if (args.size() != params.size()) {
            for (Expr a : args) expr(a);
            error("NOVA2040", "'" + name + "' takes " + params.size() + " argument(s) but " + args.size() + " were given", null, at);
            return;
        }
        for (int i = 0; i < args.size(); i++) {
            Type t = value(args.get(i));
            if (!t.assignableTo(params.get(i)))
                error("NOVA2042", "argument " + (i + 1) + " of '" + name + "' must be " + params.get(i).nova + " but is " + t.nova, null, args.get(i).pos);
        }
    }

    // ---------- scope helpers ----------
    private void declare(String name, Var v, Pos at) {
        if (lookup(name) != null) {
            error("NOVA2021", "variable '" + name + "' is already declared in this scope or an enclosing one", "Nova does not allow shadowing; pick another name", at);
            return;
        }
        scopes.peek().put(name, v);
    }
    private Var lookup(String name) { for (Map<String, Var> s : scopes) { Var v = s.get(name); if (v != null) return v; } return null; }
    private Set<String> allVars() { Set<String> r = new LinkedHashSet<>(); for (Map<String, Var> s : scopes) r.addAll(s.keySet()); return r; }

    private void error(String code, String msg, String hint, Pos at) {
        diags.add(Diagnostic.error(code, msg, hint, file, at.line(), at.col(), at.length()));
    }

    static String suggest(String name, Collection<String> candidates, String fallback) {
        String best = null; int bd = 3;
        for (String c : candidates) { int d = lev(name, c); if (d < bd) { bd = d; best = c; } }
        return best != null ? "did you mean '" + best + "'?" : fallback;
    }
    private static int lev(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }
}
