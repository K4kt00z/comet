package dev.comet.client.module.modules.world;

import com.mojang.blaze3d.platform.InputConstants;
import dev.comet.client.command.CommandManager;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.pathing.Goal;
import dev.comet.client.pathing.PathFinder;
import dev.comet.client.pathing.PathNode;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.ColorSetting;
import dev.comet.client.setting.NumberSetting;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;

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

    private final BoolSetting sprint = bool("Sprint", "Sprint along the path.", true);
    private final BoolSetting breakBlocks = bool("Break Blocks", "Mine through blocks that are in the way.", false);
    private final BoolSetting bestTool = bool("Best Tool", "Switch to the fastest hotbar tool while mining.", true)
            .visibleWhen(() -> this.breakBlocks.get());
    private final BoolSetting swim = bool("Swim", "Allow paths through water.", true);
    private final NumberSetting maxFall = number("Max Fall", "Highest drop onto solid ground; water landings ignore it.", 3, 1, 20, 1);
    private final NumberSetting nodesPerTick = number("Nodes Per Tick", "Search speed; higher finds paths sooner but costs FPS.", 4000, 500, 20000, 500);
    private final NumberSetting maxNodes = number("Max Nodes", "Search size before settling for a partial path.", 100000, 10000, 500000, 10000);
    private final BoolSetting render = bool("Render", "Draw the planned path.", true);
    private final ColorSetting pathColor = color("Path Color", "Colour of the path and goal.", 0xFF9B6BFF)
            .visibleWhen(() -> this.render.get());
    private final ColorSetting breakColor = color("Break Color", "Colour of blocks that will be mined.", 0xFFFF5555)
            .visibleWhen(() -> this.render.get() && this.breakBlocks.get());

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
    /** Whether any path was found since the goal was set. */
    private boolean madeProgress;

    public Pathfinder() { super("Pathfinder", "Walks to a destination set with .goto, like Baritone.", Category.WORLD); }

    // ---- API used by .goto --------------------------------------------------

    public void goTo(Goal goal) {
        followTarget = null;
        start(goal);
    }

    public void follow(Entity target) {
        followTarget = target;
        start(new Goal.Near(target.blockPosition(), FOLLOW_RADIUS));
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
        BlockPos from = feet();
        if (goal.isReached(from.getX(), from.getY(), from.getZ())) {
            arrived();
            return;
        }
        var options = new PathFinder.Options(sprint.get() ? SPRINT_TICKS : WALK_TICKS, breakBlocks.get(),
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
        ChatUtil.info("Arrived at %s.", goal);
        setEnabled(false);
    }

    private void resetPath() {
        finder = null;
        path = List.of();
        index = 0;
        stuckTicks = 0;
        retryDelay = 0;
    }

    // ---- walking ------------------------------------------------------------

    private void walk() {
        LocalPlayer p = mc.player;
        BlockPos feet = feet();

        // Advance to the furthest upcoming node we're in (we can skip ahead when moving fast).
        for (int j = Math.min(path.size() - 1, index + 4); j > index; j--) {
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

        if (mine(target)) {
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
        mc.options.keySprint.setDown(sprint.get() && forward && !p.isInWater() && straightAhead());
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
        for (KeyMapping key : new KeyMapping[]{mc.options.keyUp, mc.options.keyJump, mc.options.keySprint}) {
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
        }
        if (goalPos != null) RenderUtil.boxOutline(new AABB(goalPos), pathColor.get());
        RenderUtil.end();
    }

    @Override
    public String getInfo() {
        if (finder != null) return "Searching";
        if (goal == null || mc.player == null) return null;
        BlockPos target = goal.display();
        if (target == null && goal instanceof Goal.Column c) target = new BlockPos(c.x(), mc.player.getBlockY(), c.z());
        return target == null ? null : String.format("%.0fm", Math.sqrt(mc.player.blockPosition().distSqr(target)));
    }
}
