package dev.comet.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class PlayerUtil {
    private PlayerUtil() {}

    private static Minecraft mc() { return Minecraft.getInstance(); }

    public static boolean isMoving() {
        var input = mc().player.input;
        return input.forwardImpulse != 0 || input.leftImpulse != 0;
    }

    /** Returns [yaw, pitch] needed to look at the given point from the player's eyes. */
    public static float[] rotationsTo(Vec3 target) {
        Vec3 eyes = mc().player.getEyePosition();
        double dx = target.x - eyes.x, dy = target.y - eyes.y, dz = target.z - eyes.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
        return new float[]{Mth.wrapDegrees(yaw), Mth.clamp(pitch, -90f, 90f)};
    }

    public static float[] rotationsTo(Entity entity) {
        return rotationsTo(entity.getBoundingBox().getCenter());
    }

    /** Movement direction (radians) taking strafe keys into account. */
    public static double moveDirection() {
        var p = mc().player;
        float yaw = p.getYRot();
        float forward = p.input.forwardImpulse;
        float strafe = p.input.leftImpulse;
        if (forward < 0) yaw += 180;
        float mult = forward < 0 ? -0.5f : forward > 0 ? 0.5f : 1f;
        if (strafe > 0) yaw -= 90 * mult;
        if (strafe < 0) yaw += 90 * mult;
        return Math.toRadians(yaw);
    }

    /** Sets horizontal velocity to {@code speed} blocks/tick in the input direction. */
    public static void setHorizontalSpeed(double speed) {
        var p = mc().player;
        if (!isMoving()) {
            p.setDeltaMovement(0, p.getDeltaMovement().y, 0);
            return;
        }
        double dir = moveDirection();
        p.setDeltaMovement(-Math.sin(dir) * speed, p.getDeltaMovement().y, Math.cos(dir) * speed);
    }

    public static BlockPos below() {
        var p = mc().player;
        return BlockPos.containing(p.getX(), p.getY() - 0.5, p.getZ());
    }
}
