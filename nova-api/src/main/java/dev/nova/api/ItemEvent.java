package dev.nova.api;

/** Item-related events. */
public class ItemEvent extends Event {
    private final String itemId;
    private final NovaPlayer player;

    public ItemEvent(String name, String itemId, NovaPlayer player) {
        super(name);
        this.itemId = itemId;
        this.player = player;
    }

    public String itemId() { return itemId; }
    public NovaPlayer player() { return player; }

    @Override
    public Object get(String key) {
        return switch (key) {
            case "itemId" -> itemId;
            case "player" -> player;
            case "name" -> player != null ? player.name() : null;
            default -> null;
        };
    }
}