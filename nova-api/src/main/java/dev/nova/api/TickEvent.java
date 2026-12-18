package dev.nova.api;

/** Tick events. */
public class TickEvent extends Event {
    private final long tickTime;
    private final int phase; // 0 = start, 1 = end

    public TickEvent(String name, long tickTime, int phase) {
        super(name);
        this.tickTime = tickTime;
        this.phase = phase;
    }

    public long tickTime() { return tickTime; }
    public int phase() { return phase; }

    @Override
    public Object get(String key) {
        return switch (key) {
            case "tickTime" -> tickTime;
            case "phase" -> phase;
            default -> null;
        };
    }
}