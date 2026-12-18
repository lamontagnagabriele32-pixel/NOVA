//! Hover provider for NOVA Studio

use lsp_types::*;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;

pub struct HoverManager {
    pub cache: HashMap<String, HoverContent>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct HoverContent {
    pub contents: HoverContents,
    pub range: Option<Range>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(untagged)]
pub enum HoverContents {
    Markup(MarkupContent),
    MarkedString(MarkedString),
    MarkedStrings(Vec<MarkedString>),
}

impl Default for HoverManager {
    fn default() -> Self {
        Self::new()
    }
}

impl HoverManager {
    pub fn new() -> Self {
        let mut cache = HashMap::new();

        // Add NOVA-specific hover content
        cache.insert("mod".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: r#"**mod** - NOVA Mod Declaration

Declares a new NOVA mod.

```nova
mod my_mod {
    version = "1.0.0"
    author = "Author Name"
    description = "Mod description"
}
```

**Fields:**
- `version` (String) - Mod version
- `author` (String) - Mod author
- `description` (String) - Mod description
- `dependencies` (List<String>) - Mod dependencies"#.to_string(),
            }),
            range: None,
        });

        cache.insert("fn".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: r#"**fn** - Function Declaration

Declares a new function.

```nova
fn my_function(param1: String, param2: Int) -> Bool {
    // function body
    return true
}
```

**Parameters:**
- `param1: String` - First parameter
- `param2: Int` - Second parameter

**Returns:** `Bool`"#.to_string(),
            }),
            range: None,
        });

        cache.insert("on".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: r#"**on** - Event Handler

Handles a game event.

```nova
on PlayerJoinEvent {
    // Event handling code
    player.sendMessage("Welcome!")
}
```

**Common Events:**
- `PlayerJoinEvent` - Player joins server
- `PlayerQuitEvent` - Player leaves server
- `BlockBreakEvent` - Block broken
- `BlockPlaceEvent` - Block placed
- `EntityDamageEvent` - Entity damaged
- `PlayerInteractEvent` - Player interaction
- `AsyncPlayerChatEvent` - Player chat"#.to_string(),
            }),
            range: None,
        });

        cache.insert("command".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: r#"**command** - Command Declaration

Declares a new command.

```nova
command mycommand {
    description = "Command description"
    permission = "mymod.command.mycommand"
    aliases = ["mc", "mycmd"]
    usage = "/mycommand <args>"

    executor = { sender, args, label ->
        // Command logic
        sender.sendMessage("Command executed!")
        return true
    }

    tab_completer = { sender, args, label ->
        return ["option1", "option2"]
    }
}
```

**Fields:**
- `description` (String) - Command description
- `permission` (String) - Required permission
- `aliases` (List<String>) - Command aliases
- `usage` (String) - Usage string
- `executor` (Closure) - Command execution logic
- `tab_completer` (Closure) - Tab completion logic"#.to_string(),
            }),
            range: None,
        });

        cache.insert("item".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: r#"**item** - Custom Item Declaration

Declares a custom item.

```nova
item my_sword {
    display_name = "&bMagic Sword"
    material = DIAMOND_SWORD
    lore = [
        "&7A powerful sword",
        "&7with magical powers"
    ]
    enchantments = [
        { enchantment = SHARPNESS, level = 5 },
        { enchantment = UNBREAKING, level = 3 }
    ]
    attributes = [
        { attribute = GENERIC_ATTACK_DAMAGE, value = 10.0, operation = ADD_NUMBER }
    ]
    unbreakable = true
    max_stack_size = 1
}
```

**Fields:**
- `display_name` (String) - Item display name (supports color codes)
- `material` (Material) - Base material
- `lore` (List<String>) - Item lore
- `enchantments` (List) - Enchantments
- `attributes` (List) - Attribute modifiers
- `unbreakable` (Bool) - Whether unbreakable
- `max_stack_size` (Int) - Max stack size"#.to_string(),
            }),
            range: None,
        });

        cache.insert("block".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: r#"**block** - Custom Block Declaration

Declares a custom block.

```nova
block my_block {
    material = DIAMOND_BLOCK
    hardness = 5.0
    resistance = 6.0
    light_level = 15
    harvest_tool = PICKAXE
    harvest_level = 3
    sound_type = METAL
    creative_tab = BUILDING_BLOCKS
}
```

**Fields:**
- `material` (Material) - Base material
- `hardness` (Float) - Block hardness
- `resistance` (Float) - Explosion resistance
- `light_level` (Int) - Light emission (0-15)
- `harvest_tool` (Tool) - Required tool
- `harvest_level` (Int) - Required tool level
- `sound_type` (Sound) - Block sound
- `creative_tab` (Tab) - Creative tab"#.to_string(),
            }),
            range: None,
        });

        cache.insert("entity".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: r#"**entity** - Custom Entity Declaration

Declares a custom entity.

```nova
entity my_zombie {
    type = ZOMBIE
    health = 40.0
    name = "&cTough Zombie"
    name_visible = true
    attributes = [
        { attribute = GENERIC_MAX_HEALTH, value = 40.0 },
        { attribute = GENERIC_MOVEMENT_SPEED, value = 0.3 },
        { attribute = GENERIC_ATTACK_DAMAGE, value = 8.0 }
    ]
    equipment = [
        { slot = MAINHAND, item = { material = IRON_SWORD } },
        { slot = HEAD, item = { material = IRON_HELMET } }
    ]
    ai = [
        { type = MELEE_ATTACK, priority = 1 },
        { type = MOVE_TOWARDS_TARGET, priority = 2 }
    ]
}
```

**Fields:**
- `type` (EntityType) - Base entity type
- `health` (Float) - Max health
- `name` (String) - Custom name
- `name_visible` (Bool) - Always show name
- `attributes` (List) - Attribute modifiers
- `equipment` (List) - Equipment
- `ai` (List) - AI goals"#.to_string(),
            }),
            range: None,
        });

        // Types
        cache.insert("String".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: "**String** - Text type\n\nRepresents a sequence of characters.\n\n```nova\nval name: String = \"Hello\"\n```".to_string(),
            }),
            range: None,
        });

        cache.insert("Int".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: "**Int** - 32-bit signed integer\n\nRange: -2,147,483,648 to 2,147,483,647\n\n```nova\nval count: Int = 42\n```".to_string(),
            }),
            range: None,
        });

        cache.insert("Float".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: "**Float** - 32-bit floating point\n\nIEEE 754 single precision\n\n```nova\nval pi: Float = 3.14\n```".to_string(),
            }),
            range: None,
        });

        cache.insert("Bool".to_string(), HoverContent {
            contents: HoverContents::Markup(MarkupContent {
                kind: MarkupKind::Markdown,
                value: "**Bool** - Boolean value\n\nEither `true` or `false`\n\n```nova\nval enabled: Bool = true\n```".to_string(),
            }),
            range: None,
        });

        Self { cache }
    }

    pub fn get_hover(&self, word: &str) -> Option<&HoverContent> {
        self.cache.get(word)
    }

    pub fn get_hover_at_position(&self, content: &str, position: Position) -> Option<HoverContent> {
        // Extract word at position
        let lines: Vec<&str> = content.lines().collect();
        if position.line as usize >= lines.len() {
            return None;
        }

        let line = lines[position.line as usize];
        let char_idx = position.character as usize;

        if char_idx >= line.len() {
            return None;
        }

        // Find word boundaries
        let mut start = char_idx;
        let mut end = char_idx;

        while start > 0 && is_identifier_char(line.chars().nth(start - 1).unwrap()) {
            start -= 1;
        }

        while end < line.len() && is_identifier_char(line.chars().nth(end).unwrap()) {
            end += 1;
        }

        if start < end {
            let word = &line[start..end];
            return self.get_hover(word).cloned();
        }

        None
    }

    pub fn add_custom_hover(&mut self, keyword: String, content: HoverContent) {
        self.cache.insert(keyword, content);
    }
}

fn is_identifier_char(ch: char) -> bool {
    ch.is_alphanumeric() || ch == '_'
}