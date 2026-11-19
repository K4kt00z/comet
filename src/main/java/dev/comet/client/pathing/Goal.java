package dev.comet.client.pathing;

import net.minecraft.core.BlockPos;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A destination for the {@link PathFinder}. Coordinates are the block the player's
 * feet occupy.
 */
public interface Goal {
    boolean isReached(int x, int y, int z);

    /** Estimated remaining cost, in blocks. */
    double heuristic(int x, int y, int z);

    /** Block to highlight when rendering, or null. */
    BlockPos display();

    /** Horizontal octile distance: diagonal steps cost sqrt(2), straight steps 1. */
    static double octile(int dx, int dz) {
        dx = Math.abs(dx);
        dz = Math.abs(dz);
        int diag = Math.min(dx, dz);
        return (Math.max(dx, dz) - diag) + diag * Math.sqrt(2);
    }

    /** Stand exactly on a block position. */
    record Exact(BlockPos pos) implements Goal {
        @Override
        public boolean isReached(int x, int y, int z) {
            return x == pos.getX() && y == pos.getY() && z == pos.getZ();
        }

        @Override
        public double heuristic(int x, int y, int z) {
            return octile(pos.getX() - x, pos.getZ() - z) + Math.abs(pos.getY() - y);
        }

        @Override public BlockPos display() { return pos; }
        @Override public String toString() { return pos.getX() + " " + pos.getY() + " " + pos.getZ(); }
    }

    /** Reach an X/Z column at any height. */
    record Column(int x, int z) implements Goal {
        @Override
        public boolean isReached(int px, int py, int pz) { return px == x && pz == z; }

        @Override
        public double heuristic(int px, int py, int pz) { return octile(x - px, z - pz); }

        @Override public BlockPos display() { return null; }
        @Override public String toString() { return x + " " + z; }
    }

    /** Get within {@code radius} blocks of a position (used for following). */
    record Near(BlockPos pos, double radius) implements Goal {
        @Override
        public boolean isReached(int x, int y, int z) {
            return pos.distSqr(new BlockPos(x, y, z)) <= radius * radius;
        }

        @Override
        public double heuristic(int x, int y, int z) {
            double d = octile(pos.getX() - x, pos.getZ() - z) + Math.abs(pos.getY() - y);
            return Math.max(0, d - radius);
        }

        @Override public BlockPos display() { return pos; }
        @Override public String toString() { return "near " + pos.toShortString(); }
    }

    /**
     * Mine any one of several blocks: reached when the player's feet or head occupy one of
     * them, which means the path had to break it to get there.
     */
    final class Mine implements Goal {
        private final List<BlockPos> targets;
        private final Set<Long> keys = new HashSet<>();

        public Mine(List<BlockPos> targets) {
            this.targets = List.copyOf(targets);
            for (BlockPos p : targets) keys.add(p.asLong());
        }

        public List<BlockPos> targets() { return targets; }

        @Override
        public boolean isReached(int x, int y, int z) {
            return keys.contains(BlockPos.asLong(x, y, z)) || keys.contains(BlockPos.asLong(x, y + 1, z));
        }

        @Override
        public double heuristic(int x, int y, int z) {
            double best = Double.MAX_VALUE;
            for (BlockPos p : targets) {
                double d = octile(p.getX() - x, p.getZ() - z) + Math.max(0, Math.abs(p.getY() - y) - 1);
                if (d < best) best = d;
            }
            return best;
        }

        @Override public BlockPos display() { return targets.isEmpty() ? null : targets.get(0); }
        @Override public String toString() { return targets.size() + " targets"; }
    }
}
