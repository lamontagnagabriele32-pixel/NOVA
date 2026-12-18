package dev.nova.api;

/** Screen/GUI events. */
public class ScreenEvent extends Event {
    private final String screenClass;
    private final Object screenInstance;

    public ScreenEvent(String name, String screenClass, Object screenInstance) {
        super(name);
        this.screenClass = screenClass;
        this.screenInstance = screenInstance;
    }

    public String screenClass() { return screenClass; }
    public Object screenInstance() { return screenInstance; }

    @Override
    public Object get(String key) {
        return switch (key) {
            case "screenClass" -> screenClass;
            case "screenInstance" -> screenInstance;
            default -> null;
        };
    }
}