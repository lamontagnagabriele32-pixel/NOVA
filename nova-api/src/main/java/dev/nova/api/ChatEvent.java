package dev.nova.api;

/** Chat events. */
public class ChatEvent extends Event {
    private final NovaPlayer player;
    private final String message;
    private String modifiedMessage;

    public ChatEvent(String name, NovaPlayer player, String message) {
        super(name);
        this.player = player;
        this.message = message;
        this.modifiedMessage = message;
    }

    public NovaPlayer player() { return player; }
    public String message() { return message; }
    public String modifiedMessage() { return modifiedMessage; }
    public void setModifiedMessage(String msg) { this.modifiedMessage = msg; }

    @Override
    public Object get(String key) {
        return switch (key) {
            case "player" -> player;
            case "message" -> message;
            case "modifiedMessage" -> modifiedMessage;
            default -> null;
        };
    }
}