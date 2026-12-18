package dev.nova.api;

/** Player-related events. */
public class PlayerEvent extends Event {
    private final NovaPlayer player;

    public PlayerEvent(String name, NovaPlayer player) {
        super(name);
        this.player = player;
    }

    public NovaPlayer player() { return player; }

    @Override
    public Object get(String key) {
        return switch (key) {
            case "player" -> player;
            case "name" -> player.name();
            case "health" -> player.health();
            default -> null;
        };
    }
}