package dev.comet.client.module.modules.world;

import com.mojang.blaze3d.platform.InputConstants;
import dev.comet.client.command.CommandManager;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.pathing.BlockScanner;
import dev.comet.client.pathing.Goal;
import dev.comet.client.pathing.PathFinder;
import dev.comet.client.pathing.PathNode;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.ColorSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.setting.StringSetting;
import dev.comet.client.util.ChatUtil;
import dev.comet.client.util.InvUtil;
import dev.comet.client.util.PlayerUtil;
import dev.comet.client.util.RenderUtil;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Automatic travel in the style of Baritone: {@link PathFinder} plans a route to a
 * {@link Goal} and this module walks it by driving the movement keys. Goals are set
 * with the {@code .goto} command; enabling the module without one does nothing.
 */
public class Pathfinder extends Module {
    /** Ticks per block when walking / sprinting on flat ground. */
    private static final double WALK_TICKS = 4.633, SPRINT_TICKS = 3.564;
    private static final int STUCK_TICKS = 80;
    private static final double FOLLOW_RADIUS = 2.5;
    /** Nearest ore blocks handed to each search; more makes the heuristic slower. */
    private static final int MINE_TARGETS = 32;
    /** Ticks to wait after mining a block so its drop can be picked up. */
    private static final int PICKUP_TICKS = 10;

    private final BoolSetting sprint = bool("Sprint", "Sprint along the path.", true);
    private final BoolSetting breakBlocks = bool("Break Blocks", "Mine through blocks that are in the way.", false);
    private final BoolSetting bestTool = bool("Best Tool", "Switch to the fastest hotbar tool while mining.", true)
            .visibleWhen(() -> this.breakBlocks.get());
    private final BoolSetting placeBlocks = bool("Place Blocks", "Place blocks to bridge gaps and pillar up.", false);
    private final StringSetting blocks = string("Blocks", "Comma-separated item ids that may be placed.",
            "dirt,cobblestone,cobbled_deepslate,netherrack,stone,andesite,diorite,granite,tuff,blackstone")
            .visibleWhen(() -> this.placeBlocks.get());
    private final BoolSetting swim = bool("Swim", "Allow paths through water.", true);
    private final NumberSetting maxFall = number("Max Fall", "Highest drop onto solid ground; water landings ignore it.", 3, 1, 20, 1);
    private final NumberSetting nodesPerTick = number("Nodes Per Tick", "Search speed; higher finds paths sooner but costs FPS.", 4000, 500, 20000, 500);
    private final NumberSetting maxNodes = number("Max Nodes", "Search size before settling for a partial path.", 100000, 10000, 500000, 10000);
    private final BoolSetting render = bool("Render", "Draw the planned path.", true);
    private final ColorSetting pathColor = color("Path Color", "Colour of the path and goal.", 0xFF9B6BFF)
            .visibleWhen(() -> this.render.get());
    private final ColorSetting breakColor = color("Break Color", "Colour of blocks that will be mined.", 0xFFFF5555)
            .visibleWhen(() -> this.render.get() && this.breakBlocks.get());
    private final ColorSetting placeColor = color("Place Color", "Colour of blocks that will be placed.", 0xFF55FF7F)
            .visibleWhen(() -> this.render.get() && this.placeBlocks.get());

    private Goal goal;
    private Entity followTarget;
    private PathFinder finder;
    private Level pathLevel;
    private List<PathNode> path = List.of();
    private boolean partial;
    /** Index of the node the player is standing in. */
    private int index;
    private int stuckTicks;
    private int retryDelay;
    private int previousSlot = -1;
    /** Blocks being mined with .mine, or null when not mining. */
    private Set<Block> mineBlocks;
    private String mineName;
    private int mineCount, mined;
    /** Ore positions the search couldn't reach; skipped until mining restarts. */
    private final Set<Long> unreachable = new HashSet<>();
    /** Set by {@link #travel}: no chat output, and no breaking or placing blocks. */
    private boolean quiet;
    /** Whether any path was found since the goal was set. */
    private boolean madeProgress;

    public Pathfinder() { super("Pathfinder", "Walks to a destination set with .goto, like Baritone.", Category.WORLD); }

    // ---- API used by .goto and .mine ------------------------------------------

    public void goTo(Goal goal) {
        followTarget = null;
        mineBlocks = null;
        quiet = false;
        start(goal);
    }

    /**
     * Walks to {@code goal} on behalf of another module: nothing is printed except
     * failures, and blocks are never broken or placed whatever the settings say, so
     * errands around a base can't damage it. Poll {@link #isEnabled()} to see when the
     * trip is over.
     */
    public void travel(Goal goal) {
        followTarget = null;
        mineBlocks = null;
        quiet = true;
        start(goal);
    }

    public void follow(Entity target) {
        followTarget = target;
        mineBlocks = null;
        quiet = false;
        start(new Goal.Near(target.blockPosition(), FOLLOW_RADIUS));
    }

    /**
     * Mines the nearest blocks of the given types in the loaded chunks, one after another.
     *
     * @param count blocks to mine before stopping, or 0 to keep going until none are left
     * @return false if none are loaded nearby
     */
    public boolean startMining(Set<Block> blocks, String name, int count) {
        unreachable.clear();
        Goal.Mine goal = mineGoal(blocks);
        if (goal == null) return false;
        followTarget = null;
        quiet = false;
        mineBlocks = blocks;
        mineName = name;
        mineCount = count;
        mined = 0;
        start(goal);
        return true;
    }

    public Goal getGoal() { return goal; }

    private void start(Goal goal) {
        this.goal = goal;
        madeProgress = false;
        resetPath();
        setEnabled(true);
    }

    // ---- lifecycle ----------------------------------------------------------

    @Override
    protected void onDisable() {
        goal = null;
        followTarget = null;
        mineBlocks = null;
        resetPath();
        if (mc.player == null) return;
        releaseKeys();
        restoreSlot();
        if (mc.gameMode != null && mc.gameMode.isDestroying()) mc.gameMode.stopDestroyBlock();
    }

    @Override
    public void onTick() {
        if (goal == null) {
            ChatUtil.error("No destination. Use %sgoto <x> <y> <z> first.", CommandManager.getPrefix());
            setEnabled(false);
            return;
        }
        if (mc.player.isDeadOrDying()) {
            setEnabled(false);
            return;
        }
        if (mc.level != pathLevel) resetPath();
        if (followTarget != null && !updateFollow()) return;

        if (finder != null) search();
        else if (path.isEmpty()) plan();
        else walk();
    }

    // ---- planning -----------------------------------------------------------

    private void plan() {
        releaseKeys();
        restoreSlot();
        if (retryDelay > 0) {
            retryDelay--;
            return;
        }
        LocalPlayer p = mc.player;
        if (!p.onGround() && !p.isInWater() && !p.onClimbable()) return; // wait to land
        if (mineBlocks != null) {
            // Rescan every time: blocks may have been mined, and new chunks may have loaded.
            Goal.Mine next = mineGoal(mineBlocks);
            if (next == null) {
                ChatUtil.info("No more %s found nearby. Mined %d.", mineName, mined);
                setEnabled(false);
                return;
            }
            goal = next;
        }
        BlockPos from = feet();
        if (goal.isReached(from.getX(), from.getY(), from.getZ())) {
            arrived();
            return;
        }
        boolean canPlace = !quiet && placeBlocks.get() && findBlock() != -1;
        var options = new PathFinder.Options(sprint.get() ? SPRINT_TICKS : WALK_TICKS, (breakBlocks.get() && !quiet) || mineBlocks != null, canPlace,
                maxFall.getInt(), swim.get(), maxNodes.getInt());
        finder = new PathFinder(mc.level, p, from, goal, options);
        pathLevel = mc.level;
        search();
    }

    private void search() {
        releaseKeys();
        PathFinder.State state = finder.step(nodesPerTick.getInt());
        if (state == PathFinder.State.SEARCHING) return;
        if (state == PathFinder.State.FAILED) {
            finder = null;
            if (followTarget != null) {
                retryDelay = 20; // the target may become reachable
            } else if (goal instanceof Goal.Mine mine) {
                for (BlockPos pos : mine.targets()) unreachable.add(pos.asLong()); // try the next batch
            } else {
                if (madeProgress) ChatUtil.info("Can't get any closer to %s.", goal);
                else ChatUtil.error("No path to %s.", goal);
                setEnabled(false);
            }
            return;
        }
        partial = state == PathFinder.State.PARTIAL;
        path = finder.path();
        finder = null;
        madeProgress = true;
        index = 0;
        stuckTicks = 0;
    }

    /** Keeps the goal on the followed entity; returns false if following ended. */
    private boolean updateFollow() {
        if (followTarget.isRemoved() || followTarget.level() != mc.level) {
            ChatUtil.info("Lost track of %s.", followTarget.getName().getString());
            setEnabled(false);
            return false;
        }
        BlockPos pos = followTarget.blockPosition();
        if (goal instanceof Goal.Near near && near.pos().distSqr(pos) > 4) {
            goal = new Goal.Near(pos, FOLLOW_RADIUS);
            if (finder != null || !isMining()) resetPath();
        }
        return true;
    }

    private void arrived() {
        releaseKeys();
        resetPath();
        if (followTarget != null) return; // keep following
        if (mineBlocks != null) {
            mined++;
            if (mineCount > 0 && mined >= mineCount) {
                ChatUtil.info("Mined %d %s.", mined, mineName);
                setEnabled(false);
            } else {
                retryDelay = PICKUP_TICKS;
            }
            return;
        }
        if (!quiet) ChatUtil.info("Arrived at %s.", goal);
        setEnabled(false);
    }

    private void resetPath() {
        finder = null;
        path = List.of();
        index = 0;
        stuckTicks = 0;
        retryDelay = 0;
    }

    /** A goal for the nearest reachable blocks of these types, or null if none are loaded. */
    private Goal.Mine mineGoal(Set<Block> blocks) {
        int radius = mc.options.getEffectiveRenderDistance();
        List<BlockPos> targets = BlockScanner.find(mc.level, blocks, mc.player.blockPosition(), radius, MINE_TARGETS + unreachable.size());
        targets.removeIf(pos -> unreachable.contains(pos.asLong()));
        if (targets.isEmpty()) return null;
        return new Goal.Mine(targets.size() > MINE_TARGETS ? targets.subList(0, MINE_TARGETS) : targets);
    }

    @Override
    protected boolean showToggleMessages() { return !quiet; }

    // ---- walking ------------------------------------------------------------

    private void walk() {
        LocalPlayer p = mc.player;
        BlockPos feet = feet();

        // Advance to the furthest upcoming node we're in (we can skip ahead when moving fast),
        // but never past a block that still has to be placed: mid-pillar we're already inside
        // the next node before its block exists.
        int limit = Math.min(path.size() - 1, index + 4);
        for (int j = index + 1; j <= limit; j++) {
            if (placementPending(path.get(j))) {
                limit = j - 1;
                break;
            }
        }
        for (int j = limit; j > index; j--) {
            if (path.get(j).is(feet)) {
                index = j;
                stuckTicks = 0;
                break;
            }
        }
        if (index >= path.size() - 1) {
            if (!partial && goal.isReached(feet.getX(), feet.getY(), feet.getZ())) arrived();
            else resetPath(); // end of a partial path: plan the next leg
            return;
        }

        PathNode current = path.get(index), target = path.get(index + 1);
        boolean settled = p.onGround() || p.isInWater() || p.onClimbable();
        if (settled && Math.min(distanceTo(current), distanceTo(target)) > 2.5 || ++stuckTicks > STUCK_TICKS) {
            resetPath(); // knocked off the path or stuck: replan
            return;
        }

        if (mine(target) || place(target, current)) {
            stuckTicks = 0;
            return;
        }
        restoreSlot();

        double dx = target.x + 0.5 - p.getX(), dz = target.z + 0.5 - p.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        boolean vertical = target.x == current.x && target.z == current.z;
        boolean up = target.y > feet.getY();
        if (horizontal > 0.05) p.setYRot((float) Math.toDegrees(Math.atan2(dz, dx)) - 90f);

        boolean forward = !vertical || horizontal > 0.25;
        boolean jump;
        if (p.isInWater()) jump = target.y >= current.y;
        else if (p.onClimbable()) jump = up;
        else jump = up && p.onGround() && (p.horizontalCollision || horizontal < 1.0);

        mc.options.keyUp.setDown(forward);
        mc.options.keyJump.setDown(jump);
        // Sneak onto freshly bridged blocks so momentum can't carry us off the edge.
        boolean bridging = !vertical && (!target.toPlace().isEmpty()
                || index + 2 < path.size() && !path.get(index + 2).toPlace().isEmpty());
        mc.options.keyShift.setDown(bridging && !target.toPlace().isEmpty());
        mc.options.keySprint.setDown(sprint.get() && forward && !p.isInWater() && !bridging && straightAhead());
    }

    /** True if the move after the current one keeps the same direction, so sprinting won't overshoot a turn. */
    private boolean straightAhead() {
        if (index + 2 >= path.size()) return false;
        PathNode a = path.get(index), b = path.get(index + 1), c = path.get(index + 2);
        return b.x - a.x == c.x - b.x && b.z - a.z == c.z - b.z;
    }

    /** Mines the next block standing between us and {@code target}; false when the way is clear. */
    private boolean mine(PathNode target) {
        for (BlockPos pos : target.toBreak()) {
            BlockState state = mc.level.getBlockState(pos);
            if (state.isAir() || state.getCollisionShape(mc.level, pos).isEmpty()) continue;
            releaseKeys();
            LocalPlayer p = mc.player;
            if (bestTool.get()) {
                if (previousSlot == -1) previousSlot = p.getInventory().selected;
                InvUtil.selectHotbar(InvUtil.bestTool(state, state.getDestroySpeed(mc.level, pos)));
            }
            Vec3 center = Vec3.atCenterOf(pos);
            float[] rot = PlayerUtil.rotationsTo(center);
            p.setYRot(rot[0]);
            p.setXRot(rot[1]);
            Vec3 toEyes = p.getEyePosition().subtract(center);
            mc.gameMode.continueDestroyBlock(pos, Direction.getNearest(toEyes.x, toEyes.y, toEyes.z));
            p.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        return false;
    }

    /**
     * Places the next block {@code target} needs. For a pillar the block is where we stand,
     * so we jump first and place once our feet have cleared it. False when nothing is left to place.
     */
    private boolean place(PathNode target, PathNode current) {
        for (BlockPos pos : target.toPlace()) {
            if (!mc.level.getBlockState(pos).canBeReplaced()) continue;
            LocalPlayer p = mc.player;
            releaseKeys();
            mc.options.keyShift.setDown(true); // never open a chest or table we place against

            if (p.getBoundingBox().intersects(new AABB(pos))) {
                // Pillar: centre over the block, then jump to make room for it.
                double dx = current.x + 0.5 - p.getX(), dz = current.z + 0.5 - p.getZ();
                if (dx * dx + dz * dz > 0.04) {
                    p.setYRot((float) Math.toDegrees(Math.atan2(dz, dx)) - 90f);
                    mc.options.keyUp.setDown(true);
                }
                mc.options.keyJump.setDown(true);
                return true;
            }
            if (!p.isShiftKeyDown()) return true; // wait a tick for the sneak to apply

            int slot = blockInHotbar();
            if (slot == -1) {
                ChatUtil.error("Out of blocks to place, finding another way.");
                resetPath();
                return true;
            }
            Direction side = placeSide(pos);
            if (side == null) {
                resetPath(); // the support block is gone
                return true;
            }
            if (previousSlot == -1) previousSlot = p.getInventory().selected;
            InvUtil.selectHotbar(slot);

            BlockPos against = pos.relative(side);
            Direction face = side.getOpposite();
            Vec3 hit = Vec3.atCenterOf(against).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
            float[] rot = PlayerUtil.rotationsTo(hit);
            p.setYRot(rot[0]);
            p.setXRot(rot[1]);
            if (mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, against, false)).consumesAction()) {
                p.swing(InteractionHand.MAIN_HAND);
            }
            return true;
        }
        return false;
    }

    /** Direction from {@code pos} to the closest solid neighbour a block can be placed against, or null. */
    private static Direction placeSide(BlockPos pos) {
        Vec3 eyes = mc.player.getEyePosition();
        Direction best = null;
        double bestDist = Double.MAX_VALUE;
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            BlockState s = mc.level.getBlockState(n);
            if (s.canBeReplaced() || s.getCollisionShape(mc.level, n).isEmpty()) continue;
            double dist = eyes.distanceToSqr(Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(d.getNormal()).scale(0.5)));
            if (dist < bestDist) {
                bestDist = dist;
                best = d;
            }
        }
        return best;
    }

    private static boolean placementPending(PathNode n) {
        for (BlockPos pos : n.toPlace()) if (mc.level.getBlockState(pos).canBeReplaced()) return true;
        return false;
    }

    /** Inventory index (0-35) of a placeable block from the {@code Blocks} list, or -1. */
    private int findBlock() {
        Set<Item> allowed = InvUtil.parseItems(blocks.get());
        return InvUtil.find(s -> s.getItem() instanceof BlockItem && allowed.contains(s.getItem()), false);
    }

    /** Hotbar index holding a placeable block, moving one up from the main inventory if needed; -1 if none. */
    private int blockInHotbar() {
        int index = findBlock();
        if (index < 9) return index;
        var inv = mc.player.getInventory();
        int target = 8;
        for (int i = 0; i < 9; i++) {
            if (inv.getItem(i).isEmpty()) {
                target = i;
                break;
            }
        }
        InvUtil.swap(InvUtil.toMenuSlot(index), target);
        return target;
    }

    private boolean isMining() {
        if (path.isEmpty() || index + 1 >= path.size()) return false;
        for (BlockPos pos : path.get(index + 1).toBreak()) if (!mc.level.getBlockState(pos).isAir()) return true;
        return false;
    }

    // ---- helpers ------------------------------------------------------------

    /** The block the player's feet are in, rounded so slabs and swimming map onto path nodes. */
    private static BlockPos feet() {
        LocalPlayer p = mc.player;
        return BlockPos.containing(p.getX(), p.getY() + (p.isInWater() ? 0.1 : 0.5), p.getZ());
    }

    private static double distanceTo(PathNode n) {
        return mc.player.position().distanceTo(new Vec3(n.x + 0.5, n.y, n.z + 0.5));
    }

    private void restoreSlot() {
        if (previousSlot == -1) return;
        InvUtil.selectHotbar(previousSlot);
        previousSlot = -1;
    }

    /** Hands the movement keys back to the keyboard. */
    private static void releaseKeys() {
        for (KeyMapping key : new KeyMapping[]{mc.options.keyUp, mc.options.keyJump, mc.options.keySprint, mc.options.keyShift}) {
            InputConstants.Key k = key.getKey();
            key.setDown(k.getType() == InputConstants.Type.KEYSYM && k.getValue() != -1
                    && InputConstants.isKeyDown(mc.getWindow().getWindow(), k.getValue()));
        }
    }

    // ---- rendering ----------------------------------------------------------

    @SubscribeEvent
    public void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || !render.get() || mc.player == null) return;
        List<PathNode> nodes = path;
        BlockPos goalPos = goal != null ? goal.display() : null;
        if (nodes.isEmpty() && goalPos == null) return;

        RenderUtil.begin(event.getPoseStack());
        for (int i = Math.max(1, index); i < nodes.size(); i++) {
            PathNode a = nodes.get(i - 1), b = nodes.get(i);
            RenderUtil.line(new Vec3(a.x + 0.5, a.y + 0.1, a.z + 0.5), new Vec3(b.x + 0.5, b.y + 0.1, b.z + 0.5), pathColor.get());
            for (BlockPos pos : b.toBreak()) {
                if (!mc.level.getBlockState(pos).isAir()) RenderUtil.boxOutline(new AABB(pos), breakColor.get());
            }
            for (BlockPos pos : b.toPlace()) {
                if (mc.level.getBlockState(pos).canBeReplaced()) RenderUtil.boxOutline(new AABB(pos), placeColor.get());
            }
        }
        if (goal instanceof Goal.Mine mine) {
            for (BlockPos pos : mine.targets()) RenderUtil.boxOutline(new AABB(pos), pathColor.get());
        } else if (goalPos != null) {
            RenderUtil.boxOutline(new AABB(goalPos), pathColor.get());
        }
        RenderUtil.end();
    }

    @Override
    public String getInfo() {
        if (mineBlocks != null) return mineCount > 0 ? "Mining " + mined + "/" + mineCount : "Mining " + mined;
        if (finder != null) return "Searching";
        if (goal == null || mc.player == null) return null;
        BlockPos target = goal.display();
        if (target == null && goal instanceof Goal.Column c) target = new BlockPos(c.x(), mc.player.getBlockY(), c.z());
        return target == null ? null : String.format("%.0fm", Math.sqrt(mc.player.blockPosition().distSqr(target)));
    }
}
