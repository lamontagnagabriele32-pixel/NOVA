package dev.nova.api;

/** Block-related events. */
public class BlockEvent extends Event {
    private final BlockPos pos;
    private final String blockId;

    public BlockEvent(String name, BlockPos pos, String blockId) {
        super(name);
        this.pos = pos;
        this.blockId = blockId;
    }

    public BlockPos pos() { return pos; }
    public String blockId() { return blockId; }

    @Override
    public Object get(String key) {
        return switch (key) {
            case "pos" -> pos;
            case "blockId" -> blockId;
            case "x" -> pos.x();
            case "y" -> pos.y();
            case "z" -> pos.z();
            default -> null;
        };
    }
}