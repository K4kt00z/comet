package dev.comet.client.pathing;

import net.minecraft.core.BlockPos;

import java.util.List;

/** One step of a path: the block the player's feet should be in. */
public final class PathNode {
    public final int x, y, z;
    /** Cost from the start, in ticks. */
    double g = Double.MAX_VALUE;
    /** Heuristic cost to the goal, in ticks. */
    double h;
    PathNode parent;
    boolean closed;
    /** Blocks that must be broken before stepping from the parent into this node. */
    List<BlockPos> toBreak = List.of();
    /** Blocks that must be placed (after breaking) before stepping into this node. */
    List<BlockPos> toPlace = List.of();

    PathNode(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public List<BlockPos> toBreak() { return toBreak; }

    public List<BlockPos> toPlace() { return toPlace; }

    public BlockPos pos() { return new BlockPos(x, y, z); }

    public boolean is(BlockPos p) { return p.getX() == x && p.getY() == y && p.getZ() == z; }

    static long key(int x, int y, int z) { return BlockPos.asLong(x, y, z); }
}
