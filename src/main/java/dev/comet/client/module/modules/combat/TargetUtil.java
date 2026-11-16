package dev.comet.client.module.modules.combat;

import dev.comet.client.CometClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import java.util.Comparator;
import java.util.stream.StreamSupport;

/** Shared target selection for combat modules. */
public final class TargetUtil {
    private TargetUtil() {}

    public enum Priority { DISTANCE, HEALTH, ANGLE }

    public static boolean isValid(Entity e, boolean players, boolean hostiles, boolean passives, double range) {
        Minecraft mc = Minecraft.getInstance();
        if (!(e instanceof LivingEntity living) || e == mc.player || !e.isAlive() || living.getHealth() <= 0) return false;
        if (dev.comet.client.module.modules.movement.Blink.isGhost(e)) return false;
        if (mc.player.distanceTo(e) > range) return false;
        if (e instanceof Player p) {
            if (!players || p.isSpectator() || p.isCreative()) return false;
            return !CometClient.get().friends().isFriend(p);
        }
        if (e instanceof Enemy) return hostiles;
        if (e instanceof Animal || e instanceof net.minecraft.world.entity.npc.AbstractVillager
                || e instanceof net.minecraft.world.entity.animal.AbstractGolem) return passives;
        return false;
    }

    public static LivingEntity find(boolean players, boolean hostiles, boolean passives, double range, Priority priority) {
        Minecraft mc = Minecraft.getInstance();
        Comparator<Entity> cmp = switch (priority) {
            case DISTANCE -> Comparator.comparingDouble(e -> mc.player.distanceToSqr(e));
            case HEALTH -> Comparator.comparingDouble(e -> ((LivingEntity) e).getHealth());
            case ANGLE -> Comparator.comparingDouble(e -> {
                float[] r = dev.comet.client.util.PlayerUtil.rotationsTo(e);
                return Math.abs(net.minecraft.util.Mth.wrapDegrees(r[0] - mc.player.getYRot()));
            });
        };
        return (LivingEntity) StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
                .filter(e -> isValid(e, players, hostiles, passives, range))
                .min(cmp).orElse(null);
    }
}
