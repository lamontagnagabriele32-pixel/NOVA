//! Hover handler for NOVA LSP

use tower_lsp::lsp_types::*;
use tower_lsp::Client;
use tower_lsp::jsonrpc::Result as LspResult;
use nova_studio_core::SharedState;

pub struct HoverHandler;

impl HoverHandler {
    pub fn new() -> Self {
        Self
    }

    pub async fn handle(&self, _client: &Client, params: &HoverParams, _state: &SharedState) -> LspResult<Option<Hover>> {
        let uri = &params.text_document_position_params.text_document.uri;
        let position = params.text_document_position_params.position;

        // In real implementation, would fetch document content and provide hover info
        // based on the token at the position

        // For now, provide basic NOVA keyword hover documentation
        let hover_content = self.get_hover_for_position(uri, position).await;

        Ok(hover_content)
    }

    async fn get_hover_for_position(&self, _uri: &Url, _position: Position) -> Option<Hover> {
        // This would need document content to provide accurate hover
        // For now return None - real implementation would:
        // 1. Get document text from DocumentManager
        // 2. Find word at position
        // 3. Look up documentation for that word

        None
    }

    /// Get hover documentation for a NOVA keyword/type
    pub fn get_keyword_documentation(keyword: &str) -> Option<String> {
        let docs = match keyword {
            "mod" => "Declares a NOVA mod. Contains all mod definitions including items, blocks, entities, etc.",
            "fn" => "Declares a function. Functions can be event handlers, command executors, or utility functions.",
            "on" => "Event handler declaration. Handles game events like block_break, entity_death, player_join, etc.",
            "command" => "Declares a command. Commands can be executed by players in-game.",
            "item" => "Declares a custom item. Supports properties like material, enchantments, attributes, food, etc.",
            "block" => "Declares a custom block. Supports properties like material, hardness, resistance, models, etc.",
            "entity" => "Declares a custom entity. Supports properties like type, health, AI goals, attributes, etc.",
            "biome" => "Declares a custom biome. Supports temperature, precipitation, features, mob spawns, etc.",
            "dimension" => "Declares a custom dimension. Defines world generation, sky, fog, etc.",
            "recipe" => "Declares a crafting recipe. Supports shaped, shapeless, smelting, smithing, etc.",
            "loot_table" => "Declares a loot table. Defines drops for blocks, entities, fishing, chests, etc.",
            "advancement" => "Declares an advancement. Defines criteria, rewards, and display info.",
            "structure" => "Declares a structure. Defines template pools, processors, and placement.",
            "tag" => "Declares a tag. Tags group blocks, items, entities, biomes, etc.",
            "function" => "Declares a function. Functions are lists of commands that run in sequence.",
            "predicate" => "Declares a predicate. Predicates are conditions used in loot tables and advancements.",
            "damage_type" => "Declares a damage type. Defines damage properties like scaling, exhaustion, etc.",
            "enchantment" => "Declares an enchantment. Defines effects, compatibility, and treasure status.",
            "potion" => "Declares a potion. Defines effects, duration, and brewing recipes.",
            "villager" => "Declares a villager profession. Defines trades, workstation, and appearance.",
            "particle" => "Declares a custom particle. Defines texture, color, and behavior.",
            "sound" => "Declares a custom sound event. Defines sound file, pitch, volume, etc.",
            "attribute" => "Declares an attribute modifier. Used on items and entities.",
            _ => return None,
        };

        Some(docs.to_string())
    }
}