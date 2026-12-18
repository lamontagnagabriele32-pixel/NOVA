//! Villager Designer for NOVA Studio

use std::sync::Arc;
use parking_lot::RwLock;
use eframe::egui;
use egui::Ui;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VillagerDesignerState {
    pub villager: VillagerConfig,
    pub dirty: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VillagerConfig {
    pub id: String,
    pub name: String,
    pub display_name: String,
    pub profession: String,
    pub profession_level: i32,
    pub trades: Vec<VillagerTrade>,
    pub experience: i32,
    pub gossip: Vec<VillagerGossip>,
    pub inventory: Vec<VillagerInventoryItem>,
    pub variant: String,
    pub biome_variant: String,
    pub can_restock: bool,
    pub restocks_today: i32,
    pub willing: bool,
    pub desires: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VillagerTrade {
    pub buy: TradeItem,
    pub buy_b: Option<TradeItem>,
    pub sell: TradeItem,
    pub uses: i32,
    pub max_uses: i32,
    pub xp: i32,
    pub price_multiplier: f32,
    pub special_price: i32,
    pub demand: i32,
    pub reward_exp: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TradeItem {
    pub item: String,
    pub count: i32,
    pub nbt: Option<String>,
    pub tag: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VillagerGossip {
    pub target: String,
    pub gossip_type: String,
    pub value: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VillagerInventoryItem {
    pub slot: i32,
    pub item: String,
    pub count: i32,
}

impl Default for VillagerDesignerState {
    fn default() -> Self {
        Self {
            villager: VillagerConfig::default(),
            dirty: false,
        }
    }
}

impl Default for VillagerConfig {
    fn default() -> Self {
        Self {
            id: String::new(),
            name: String::new(),
            display_name: String::new(),
            profession: "minecraft:farmer".to_string(),
            profession_level: 1,
            trades: Vec::new(),
            experience: 0,
            gossip: Vec::new(),
            inventory: Vec::new(),
            variant: "minecraft:plains".to_string(),
            biome_variant: "minecraft:plains".to_string(),
            can_restock: true,
            restocks_today: 0,
            willing: false,
            desires: Vec::new(),
        }
    }
}

impl Default for VillagerTrade {
    fn default() -> Self {
        Self {
            buy: TradeItem::default(),
            buy_b: None,
            sell: TradeItem::default(),
            uses: 0,
            max_uses: 12,
            xp: 0,
            price_multiplier: 0.05,
            special_price: 0,
            demand: 0,
            reward_exp: true,
        }
    }
}

impl Default for TradeItem {
    fn default() -> Self {
        Self { item: String::new(), count: 1, nbt: None, tag: None }
    }
}

pub struct VillagerDesigner {
    state: Arc<RwLock<VillagerDesignerState>>,
}

impl VillagerDesigner {
    pub fn new() -> Self {
        Self {
            state: Arc::new(RwLock::new(VillagerDesignerState::default())),
        }
    }

    pub fn show(&mut self, ui: &mut Ui) {
        egui::ScrollArea::vertical().show(ui, |ui| {
            ui.heading("Villager Designer");
            ui.separator();

            self.show_basic_properties(ui);
            ui.add_space(16.0);

            self.show_trades(ui);
            ui.add_space(16.0);

            self.show_inventory(ui);
        });
    }

    fn show_basic_properties(&mut self, ui: &mut Ui) {
        ui.heading("Basic Properties");
        ui.separator();

        let mut state = self.state.write();

        ui.horizontal(|ui| {
            ui.label("Villager ID:");
            ui.text_edit_singleline(&mut state.villager.id);
        });

        ui.horizontal(|ui| {
            ui.label("Name:");
            ui.text_edit_singleline(&mut state.villager.name);
        });

        ui.horizontal(|ui| {
            ui.label("Display Name:");
            ui.text_edit_singleline(&mut state.villager.display_name);
        });

        ui.horizontal(|ui| {
            ui.label("Profession:");
            ui.text_edit_singleline(&mut state.villager.profession);
        });

        ui.horizontal(|ui| {
            ui.label("Profession Level:");
            ui.add(egui::DragValue::new(&mut state.villager.profession_level).range(1..=5));
        });

        ui.horizontal(|ui| {
            ui.label("Variant:");
            ui.text_edit_singleline(&mut state.villager.variant);
        });

        ui.horizontal(|ui| {
            ui.label("Biome Variant:");
            ui.text_edit_singleline(&mut state.villager.biome_variant);
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.villager.can_restock, "Can Restock");
            ui.label("Restocks Today:");
            ui.add(egui::DragValue::new(&mut state.villager.restocks_today).range(0..=10));
        });

        ui.horizontal(|ui| {
            ui.checkbox(&mut state.villager.willing, "Willing to Breed");
        });

        state.dirty = true;
    }

    fn show_trades(&mut self, ui: &mut Ui) {
        ui.heading("Trades");
        ui.separator();

        // Handle "Add Trade" button
        {
            let mut state = self.state.write();
            if ui.button("Add Trade").clicked() {
                state.villager.trades.push(VillagerTrade::default());
            }
        }

        ui.add_space(8.0);

        // Get number of trades
        let trade_count = {
            let state = self.state.read();
            state.villager.trades.len()
        };

        // Now render each trade - need to borrow mutably for each one
        let mut remove_idx = None;
        for idx in 0..trade_count {
            let mut state = self.state.write();
            if idx < state.villager.trades.len() {
                let trade = &mut state.villager.trades[idx];
                Self::render_trade_ui(ui, idx, trade, &mut remove_idx);
            }
        }

        // Handle removal
        if let Some(idx) = remove_idx {
            let mut state = self.state.write();
            state.villager.trades.remove(idx);
        }

        // Mark dirty
        {
            let mut state = self.state.write();
            state.dirty = true;
        }
    }

    fn render_trade_ui(ui: &mut Ui, idx: usize, trade: &mut VillagerTrade, remove_idx: &mut Option<usize>) {
        ui.group(|ui| {
            ui.horizontal(|ui| {
                ui.label(format!("Trade {}", idx + 1));
                if ui.button("✕").clicked() {
                    *remove_idx = Some(idx);
                }
            });

            ui.horizontal(|ui| {
                ui.label("Buy Item:");
                ui.text_edit_singleline(&mut trade.buy.item);
                ui.label("Count:");
                ui.add(egui::DragValue::new(&mut trade.buy.count).range(1..=64));
            });

            let mut remove_buy_b = false;
            if trade.buy_b.is_none() && ui.button("Add Second Buy Item").clicked() {
                trade.buy_b = Some(TradeItem::default());
            }

            if let Some(buy_b) = &mut trade.buy_b {
                ui.horizontal(|ui| {
                    ui.label("Buy B Item:");
                    ui.text_edit_singleline(&mut buy_b.item);
                    ui.label("Count:");
                    ui.add(egui::DragValue::new(&mut buy_b.count).range(1..=64));
                    if ui.button("Remove").clicked() {
                        remove_buy_b = true;
                    }
                });
            }
            if remove_buy_b {
                trade.buy_b = None;
            }

            ui.horizontal(|ui| {
                ui.label("Sell Item:");
                ui.text_edit_singleline(&mut trade.sell.item);
                ui.label("Count:");
                ui.add(egui::DragValue::new(&mut trade.sell.count).range(1..=64));
            });

            ui.horizontal(|ui| {
                ui.label("Uses:");
                ui.add(egui::DragValue::new(&mut trade.uses).range(0..=1000));
                ui.label("Max Uses:");
                ui.add(egui::DragValue::new(&mut trade.max_uses).range(1..=1000));
            });

            ui.horizontal(|ui| {
                ui.label("XP:");
                ui.add(egui::DragValue::new(&mut trade.xp).range(0..=100));
                ui.label("Price Multiplier:");
                ui.add(egui::DragValue::new(&mut trade.price_multiplier).speed(0.01).range(0.0..=1.0));
                ui.label("Special Price:");
                ui.add(egui::DragValue::new(&mut trade.special_price).range(0..=100));
                ui.label("Demand:");
                ui.add(egui::DragValue::new(&mut trade.demand).range(-100..=100));
            });

            ui.horizontal(|ui| {
                ui.checkbox(&mut trade.reward_exp, "Reward XP");
            });
        });
        ui.add_space(8.0);
    }

    fn show_inventory(&mut self, ui: &mut Ui) {
        ui.heading("Inventory");
        ui.separator();

        // Handle "Add Inventory Item" button
        {
            let mut state = self.state.write();
            if ui.button("Add Inventory Item").clicked() {
                let next_slot = state.villager.inventory.len() as i32;
                state.villager.inventory.push(VillagerInventoryItem {
                    slot: next_slot,
                    item: String::new(),
                    count: 1,
                });
            }
        }

        ui.add_space(8.0);

        // Get inventory count
        let inv_count = {
            let state = self.state.read();
            state.villager.inventory.len()
        };

        // Render each inventory item
        let mut remove_idx = None;
        for idx in 0..inv_count {
            let mut state = self.state.write();
            if idx < state.villager.inventory.len() {
                let inv_item = &mut state.villager.inventory[idx];
                ui.group(|ui| {
                    ui.horizontal(|ui| {
                        ui.label(format!("Slot {}:", idx));
                        if ui.button("✕").clicked() {
                            remove_idx = Some(idx);
                        }
                    });

                    ui.horizontal(|ui| {
                        ui.label("Slot:");
                        ui.add(egui::DragValue::new(&mut inv_item.slot).range(0..=53));
                        ui.label("Item:");
                        ui.text_edit_singleline(&mut inv_item.item);
                        ui.label("Count:");
                        ui.add(egui::DragValue::new(&mut inv_item.count).range(1..=64));
                    });
                });
                ui.add_space(8.0);
            }
        }

        // Handle removal
        if let Some(idx) = remove_idx {
            let mut state = self.state.write();
            state.villager.inventory.remove(idx);
        }

        // Mark dirty
        {
            let mut state = self.state.write();
            state.dirty = true;
        }
    }

    pub fn generate_nova(&self) -> String {
        let state = self.state.read();
        let v = &state.villager;

        let mut result = format!(
            r#"villager {} {{
    display_name = "{}"
    profession = "{}"
    profession_level = {}
    variant = "{}"
    biome_variant = "{}"
    can_restock = {}
    willing = {}
"#,
            v.id, v.display_name, v.profession, v.profession_level,
            v.variant, v.biome_variant, v.can_restock, v.willing
        );

        if !v.trades.is_empty() {
            result.push_str("    trades = [\n");
            for trade in &v.trades {
                result.push_str(&format!(
                    "        {{ buy = {{ item = \"{}\", count = {} }}, sell = {{ item = \"{}\", count = {} }}, max_uses = {}, xp = {}, price_multiplier = {}, demand = {} }},\n",
                    trade.buy.item, trade.buy.count, trade.sell.item, trade.sell.count,
                    trade.max_uses, trade.xp, trade.price_multiplier, trade.demand
                ));
            }
            result.push_str("    ]\n");
        }

        if !v.inventory.is_empty() {
            result.push_str("    inventory = [\n");
            for inv in &v.inventory {
                result.push_str(&format!("        {{ slot = {}, item = \"{}\", count = {} }},\n", inv.slot, inv.item, inv.count));
            }
            result.push_str("    ]\n");
        }

        result.push_str("}\n");
        result
    }
}

impl Default for VillagerDesigner {
    fn default() -> Self {
        Self::new()
    }
}