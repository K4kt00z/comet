package dev.comet.client.util;

import dev.comet.client.CometClient;
import dev.comet.client.module.modules.world.Pathfinder;
import dev.comet.client.pathing.Goal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Walks to and opens containers (block or entity) for errand modules such as Auto
 * Smelt. Call {@link #open} every tick until it returns the menu; walking is done with
 * {@link Pathfinder#travel}, which never changes the world. When a target can't be
 * reached or won't open, {@link #error()} explains why and open returns null.
 */
public final class ContainerAccess {
    /** Ticks to wait for a container to open before trying again. */
    private static final int OPEN_TIMEOUT = 40;
    /** Ticks after a container opens before its contents are trusted (they arrive in a separate packet). */
    private static final int SYNC_TICKS = 5;
    private static final int MAX_ATTEMPTS = 3;
    private static final double BLOCK_REACH = 4.0, ENTITY_REACH = 2.5;

    private final Minecraft mc = Minecraft.getInstance();
    private Object target;
    private int openTicks, travelAttempts, openAttempts;
    private String error;

    /** Why the last target was given up on, or null. Cleared when a new target is opened. */
    public String error() { return error; }

    /** The container block at {@code pos}: a chest, barrel, furnace... */
    public AbstractContainerMenu open(BlockPos pos) {
        if (!(mc.level.getBlockEntity(pos) instanceof Container)) {
            return giveUp("The container at " + pos.toShortString() + " is gone.");
        }
        Vec3 center = Vec3.atCenterOf(pos);
        return open(pos, center, BLOCK_REACH, () -> new Goal.Near(pos, 2), () -> {
            LocalPlayer p = mc.player;
            Vec3 toEyes = p.getEyePosition().subtract(center);
            Direction face = Direction.getNearest(toEyes.x, toEyes.y, toEyes.z);
            Vec3 hit = center.add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
            mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, pos, false));
        });
    }

    /** An entity with a menu, such as a villager. Merchant menus count as open once their offers arrive. */
    public AbstractContainerMenu open(Entity entity) {
        if (entity.isRemoved()) return giveUp(entity.getName().getString() + " is gone.");
        return open(entity, entity.getBoundingBox().getCenter(), ENTITY_REACH,
                () -> new Goal.Near(entity.blockPosition(), 2),
                () -> mc.gameMode.interact(mc.player, entity, InteractionHand.MAIN_HAND));
    }

    private AbstractContainerMenu open(Object key, Vec3 center, double reach, java.util.function.Supplier<Goal> goal, Runnable use) {
        LocalPlayer p = mc.player;
        if (key.equals(target)) {
            if (p.containerMenu != p.inventoryMenu) {
                boolean synced = ++openTicks > SYNC_TICKS
                        && !(p.containerMenu instanceof MerchantMenu m && m.getOffers().isEmpty());
                return synced ? p.containerMenu : null;
            }
            if (++openTicks <= OPEN_TIMEOUT) return null;
            target = null; // it didn't open: walk up and try again
            if (++openAttempts >= MAX_ATTEMPTS) return giveUp("Couldn't open " + describe(key) + ".");
        }
        if (target == null) error = null;
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();

        if (p.getEyePosition().distanceTo(center) > reach) {
            if (++travelAttempts > MAX_ATTEMPTS) return giveUp("Can't reach " + describe(key) + ".");
            CometClient.get().modules().get(Pathfinder.class).travel(goal.get());
            return null;
        }
        travelAttempts = 0;

        float[] rot = PlayerUtil.rotationsTo(center);
        p.setYRot(rot[0]);
        p.setXRot(rot[1]);
        use.run();
        p.swing(InteractionHand.MAIN_HAND);
        target = key;
        openTicks = 0;
        return null;
    }

    /** Closes whatever is open and forgets the current target. */
    public void close() {
        if (mc.player != null && mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        target = null;
        openAttempts = 0;
    }

    /** Forgets all progress, including errors and failed attempts. */
    public void reset() {
        close();
        travelAttempts = 0;
        error = null;
    }

    private AbstractContainerMenu giveUp(String reason) {
        error = reason;
        target = null;
        travelAttempts = openAttempts = 0;
        return null;
    }

    private static String describe(Object key) {
        return key instanceof BlockPos pos ? pos.toShortString() : ((Entity) key).getName().getString();
    }
}
