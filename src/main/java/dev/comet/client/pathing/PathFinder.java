package dev.comet.client.pathing;

import dev.comet.client.util.InvUtil;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.*;

/**
 * Incremental weighted A* over the block grid, measured in ticks of travel time.
 * <p>
 * The search runs in slices ({@link #step}) so it can be spread across client ticks
 * without freezing the game. Moves: walking (8 directions), stepping/jumping up one
 * block, dropping down, swimming, climbing ladders and vines, and optionally breaking
 * blocks that are in the way or digging straight down, and placing blocks to bridge
 * gaps or pillar straight up. When the goal is out of reach
 * (unloaded chunks or the node limit), the node closest to the goal is returned as a
 * partial path so the caller can walk there and search again.
 */
public final class PathFinder {
    public enum State { SEARCHING, FOUND, PARTIAL, FAILED }

    /**
     * @param walkCost  ticks to cross one block on flat ground
     * @param maxFall   highest drop allowed onto solid ground
     * @param maxNodes  nodes to explore before settling for a partial path
     */
    public record Options(double walkCost, boolean breakBlocks, boolean placeBlocks, int maxFall, boolean swim, int maxNodes) {}

    private record Entry(PathNode node, double f) {}

    private static final double SQRT2 = Math.sqrt(2);
    private static final double INF = Double.POSITIVE_INFINITY;
    /** Greedier than plain A*: slightly longer paths, far fewer nodes explored. */
    private static final double HEURISTIC_WEIGHT = 1.3;
    private static final double JUMP_COST = 3;
    private static final double FALL_COST = 1;
    private static final double CLIMB_COST = 5;
    /** Penalty per placed block, so bridging is only used when it saves real time (blocks are finite). */
    private static final double PLACE_COST = 20;
    /** Sneaking while bridging is about a third of walking speed. */
    private static final double SNEAK_FACTOR = 3.3;
    /** Overhead per broken block for aiming and the block-break cooldown. */
    private static final double BREAK_OVERHEAD = 6;
    /** How far down to scan for a landing spot (water landings ignore maxFall). */
    private static final int MAX_FALL_SCAN = 64;
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private final Level level;
    private final Player player;
    private final Goal goal;
    private final Options options;
    private final Long2ObjectOpenHashMap<PathNode> nodes = new Long2ObjectOpenHashMap<>();
    private final PriorityQueue<Entry> open = new PriorityQueue<>(Comparator.comparingDouble(Entry::f));
    private final Map<BlockState, Double> breakTicks = new HashMap<>();
    private final BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();
    private final PathNode start;

    private PathNode best;
    private PathNode end;
    private int explored;
    private State state = State.SEARCHING;

    public PathFinder(Level level, Player player, BlockPos from, Goal goal, Options options) {
        this.level = level;
        this.player = player;
        this.goal = goal;
        this.options = options;
        this.start = node(from.getX(), from.getY(), from.getZ());
        start.g = 0;
        start.h = heuristic(start.x, start.y, start.z);
        best = start;
        open.add(new Entry(start, start.h));
    }

    /** Explores up to {@code budget} nodes and returns the resulting state. */
    public State step(int budget) {
        if (state != State.SEARCHING) return state;
        for (int i = 0; i < budget; i++) {
            Entry e = open.poll();
            if (e == null) return finish();
            PathNode n = e.node();
            if (n.closed || e.f() != n.g + n.h) continue; // stale queue entry
            n.closed = true;
            if (goal.isReached(n.x, n.y, n.z)) {
                end = n;
                return state = State.FOUND;
            }
            if (n.h < best.h || (n.h == best.h && n.g < best.g)) best = n;
            if (++explored >= options.maxNodes()) return finish();
            expand(n);
        }
        return state;
    }

    private State finish() {
        if (best == start) return state = State.FAILED;
        end = best;
        return state = State.PARTIAL;
    }

    /** The path from start to end (inclusive), or an empty list while searching or after failing. */
    public List<PathNode> path() {
        if (end == null) return List.of();
        List<PathNode> list = new ArrayList<>();
        for (PathNode n = end; n != null; n = n.parent) list.add(n);
        Collections.reverse(list);
        return list;
    }

    public State state() { return state; }
    public int explored() { return explored; }

    // ---- moves ------------------------------------------------------------

    private void expand(PathNode n) {
        int x = n.x, y = n.y, z = n.z;

        for (int[] d : DIRECTIONS) {
            int nx = x + d[0], nz = z + d[1];
            if (!loaded(nx, nz)) continue;
            boolean diagonal = d[0] != 0 && d[1] != 0;
            // Diagonals need both corners open, otherwise the hitbox snags on them.
            if (diagonal && !(passable(nx, y, z) && passable(nx, y + 1, z) && passable(x, y, nz) && passable(x, y + 1, nz))) {
                continue;
            }
            double walk = options.walkCost() * (diagonal ? SQRT2 : 1);

            // Walk across, breaking what's in the way, or walk off an edge.
            List<BlockPos> breaks = new ArrayList<>(2);
            double clearCost = clear(nx, y, nz, breaks, diagonal) + clear(nx, y + 1, nz, breaks, diagonal);
            if (clearCost < INF) {
                if (supported(nx, y, nz)) {
                    add(n, nx, y, nz, walk * terrain(nx, y, nz) + clearCost, breaks);
                } else {
                    if (breaks.isEmpty()) fall(n, nx, y, nz, walk);
                    // Bridge: place a floor block against the one we're standing on.
                    if (!diagonal && options.placeBlocks() && floorWillExist(n) && replaceable(nx, y - 1, nz)) {
                        add(n, nx, y, nz, options.walkCost() * SNEAK_FACTOR + PLACE_COST + clearCost, breaks,
                                List.of(new BlockPos(nx, y - 1, nz)));
                    }
                }
            }

            // Jump up onto the block in front.
            if (!diagonal && solidFloor(nx, y, nz)) {
                breaks = new ArrayList<>(3);
                clearCost = clear(x, y + 2, z, breaks, false) + clear(nx, y + 1, nz, breaks, false) + clear(nx, y + 2, nz, breaks, false);
                if (clearCost < INF) add(n, nx, y + 1, nz, walk + JUMP_COST + clearCost, breaks);
            }
        }

        // Ladders, vines and water allow straight vertical movement.
        if ((climbable(x, y, z) || water(x, y, z)) && passable(x, y + 1, z) && passable(x, y + 2, z) && supported(x, y + 1, z)) {
            add(n, x, y + 1, z, water(x, y, z) ? options.walkCost() * 2 : CLIMB_COST, List.of());
        }
        if ((climbable(x, y - 1, z) || water(x, y - 1, z)) && passable(x, y - 1, z) && supported(x, y - 1, z)) {
            add(n, x, y - 1, z, water(x, y - 1, z) ? options.walkCost() * 2 : CLIMB_COST, List.of());
        }

        // Pillar: jump and place a block under ourselves.
        if (options.placeBlocks() && !water(x, y, z) && !climbable(x, y, z) && floorWillExist(n)) {
            List<BlockPos> breaks = new ArrayList<>(1);
            double clearCost = clear(x, y + 2, z, breaks, false);
            if (clearCost < INF) {
                add(n, x, y + 1, z, JUMP_COST + PLACE_COST + clearCost, breaks, List.of(new BlockPos(x, y, z)));
            }
        }

        // Dig straight down.
        if (options.breakBlocks() && !water(x, y, z) && !passable(x, y - 1, z) && solidFloor(x, y - 2, z)) {
            double cost = breakCost(x, y - 1, z);
            if (cost < INF) add(n, x, y - 1, z, cost + BREAK_OVERHEAD + FALL_COST, List.of(new BlockPos(x, y - 1, z)));
        }
    }

    /** Drops down the column at (x, z) from height y until something catches the player. */
    private void fall(PathNode from, int x, int y, int z, double walk) {
        for (int d = 1; d <= MAX_FALL_SCAN; d++) {
            int yy = y - d;
            if (yy < level.getMinBuildHeight() || !passable(x, yy, z)) return;
            boolean water = water(x, yy, z);
            if (water || supported(x, yy, z)) {
                if (water || d <= options.maxFall()) add(from, x, yy, z, walk + d * FALL_COST, List.of());
                return;
            }
        }
    }

    private void add(PathNode parent, int x, int y, int z, double cost, List<BlockPos> breaks) {
        add(parent, x, y, z, cost, breaks, List.of());
    }

    private void add(PathNode parent, int x, int y, int z, double cost, List<BlockPos> breaks, List<BlockPos> places) {
        if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) return;
        PathNode n = node(x, y, z);
        if (n.closed) return;
        double g = parent.g + cost;
        if (g >= n.g) return;
        if (n.g == Double.MAX_VALUE) n.h = heuristic(x, y, z);
        n.g = g;
        n.parent = parent;
        n.toBreak = breaks.isEmpty() ? List.of() : List.copyOf(breaks);
        n.toPlace = places;
        open.add(new Entry(n, g + n.h));
    }

    private PathNode node(int x, int y, int z) {
        long key = PathNode.key(x, y, z);
        PathNode n = nodes.get(key);
        if (n == null) {
            n = new PathNode(x, y, z);
            nodes.put(key, n);
        }
        return n;
    }

    private double heuristic(int x, int y, int z) {
        return goal.heuristic(x, y, z) * options.walkCost() * HEURISTIC_WEIGHT;
    }

    // ---- block checks -----------------------------------------------------

    private boolean loaded(int x, int z) {
        return level.getChunkSource().hasChunk(x >> 4, z >> 4);
    }

    private BlockState state(int x, int y, int z) {
        return level.getBlockState(mut.set(x, y, z));
    }

    /** Blocks that hurt, trap or slow the player badly. */
    private static boolean dangerous(BlockState s) {
        return s.is(BlockTags.FIRE) || s.getFluidState().is(FluidTags.LAVA) || s.is(Blocks.MAGMA_BLOCK)
                || s.is(Blocks.CACTUS) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.POWDER_SNOW)
                || s.is(Blocks.COBWEB) || s.is(Blocks.WITHER_ROSE) || s.is(BlockTags.CAMPFIRES);
    }

    /** Can the player's feet or head occupy this block? */
    private boolean passable(int x, int y, int z) {
        BlockState s = state(x, y, z);
        if (s.isAir()) return true;
        if (dangerous(s)) return false;
        FluidState f = s.getFluidState();
        if (!f.isEmpty() && (!options.swim() || !f.is(FluidTags.WATER))) return false;
        VoxelShape shape = s.getCollisionShape(level, mut);
        // Carpets, snow layers and the like are low enough to step over.
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.2;
    }

    /** Is this block safe and flat enough to stand on top of? */
    private boolean solidFloor(int x, int y, int z) {
        BlockState s = state(x, y, z);
        if (dangerous(s)) return false;
        VoxelShape shape = s.getCollisionShape(level, mut);
        if (shape.isEmpty()) return false;
        double top = shape.max(Direction.Axis.Y);
        return top > 0.2 && top <= 1.0; // fences and walls are too tall to walk onto
    }

    private boolean water(int x, int y, int z) {
        return options.swim() && state(x, y, z).getFluidState().is(FluidTags.WATER);
    }

    private boolean climbable(int x, int y, int z) {
        return state(x, y, z).is(BlockTags.CLIMBABLE) && passable(x, y, z);
    }

    /** Would the player stay at this position instead of falling? */
    private boolean supported(int x, int y, int z) {
        return solidFloor(x, y - 1, z) || water(x, y, z) || climbable(x, y, z);
    }

    /** Can a block be placed here? (air, plants, water, snow layers...) */
    private boolean replaceable(int x, int y, int z) {
        BlockState s = state(x, y, z);
        return s.canBeReplaced() && !s.getFluidState().is(FluidTags.LAVA) && !dangerous(s);
    }

    /**
     * Will the block under this node be solid by the time the player stands there? True
     * for real floors and for floors this path places (bridges and pillars), so placed
     * blocks can support the next placement.
     */
    private boolean floorWillExist(PathNode n) {
        if (solidFloor(n.x, n.y - 1, n.z)) return true;
        for (BlockPos p : n.toPlace) if (p.getX() == n.x && p.getY() == n.y - 1 && p.getZ() == n.z) return true;
        return false;
    }

    /** Movement cost multiplier for the destination block. */
    private double terrain(int x, int y, int z) {
        return water(x, y, z) ? 2 : 1;
    }

    /** Cost to make the block passable: 0 if it already is, a break cost, or INF. */
    private double clear(int x, int y, int z, List<BlockPos> breaks, boolean noBreaking) {
        if (passable(x, y, z)) return 0;
        if (!options.breakBlocks() || noBreaking) return INF;
        double cost = breakCost(x, y, z);
        if (cost == INF) return INF;
        breaks.add(new BlockPos(x, y, z));
        return cost + BREAK_OVERHEAD;
    }

    private double breakCost(int x, int y, int z) {
        BlockState s = state(x, y, z);
        if (!s.getFluidState().isEmpty() || dangerous(s)) return INF;
        float hardness = s.getDestroySpeed(level, mut);
        if (hardness < 0) return INF;
        // Never open a hole that lets fluid in or drops sand/gravel on us.
        BlockState above = state(x, y + 1, z);
        if (above.getBlock() instanceof FallingBlock || !above.getFluidState().isEmpty()) return INF;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (!state(x + dir.getStepX(), y, z + dir.getStepZ()).getFluidState().isEmpty()) return INF;
        }
        Double cached = breakTicks.get(s);
        if (cached != null) return cached;
        var inv = player.getInventory();
        float progress = InvUtil.breakProgress(inv.getItem(InvUtil.bestTool(s, hardness)), s, hardness);
        double ticks = progress <= 0 ? INF : Math.ceil(1 / progress);
        breakTicks.put(s, ticks);
        return ticks;
    }
}
