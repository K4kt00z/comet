package dev.comet.client.module.modules.combat;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Predicts incoming projectiles and imminent explosions and teleports the player to
 * the nearest free spot that is out of their way.
 * <p>
 * Projectiles are simulated forward a few ticks (drag, gravity, fireball
 * acceleration, stopping at blocks) and the resulting path is tested against the
 * player's hitbox. Explosions come from primed TNT, primed TNT minecarts and
 * swelling creepers; their danger zone is the vanilla damage radius (twice the
 * explosion power).
 */
public class AutoDodge extends Module {
    /** Something that can hurt the player at a given hitbox. */
    private interface Threat {
        boolean hits(AABB box);

        /** Distance from the danger source, used to rank spots when nothing is fully safe. */
        default double distance(AABB box) { return Double.MAX_VALUE; }
    }

    private record ProjectilePath(List<Vec3> points, double radius) implements Threat {
        @Override
        public boolean hits(AABB box) {
            AABB grown = box.inflate(radius);
            for (int i = 0; i + 1 < points.size(); i++) {
                Vec3 from = points.get(i), to = points.get(i + 1);
                if (grown.contains(from) || grown.clip(from, to).isPresent()) return true;
            }
            return false;
        }
    }

    private record Blast(Vec3 center, double radius) implements Threat {
        @Override public boolean hits(AABB box) { return distance(box) < radius; }
        @Override public double distance(AABB box) { return box.getCenter().distanceTo(center); }
    }

    private static final int DIRECTIONS = 16;

    private final BoolSetting projectiles = bool("Projectiles", "Dodge arrows, tridents, fireballs and thrown items.", true);
    private final NumberSetting lookahead = number("Lookahead", "How many ticks ahead projectile paths are predicted.", 8, 1, 30, 1)
            .visibleWhen(this.projectiles::get);
    private final NumberSetting margin = number("Margin", "Extra space kept between you and a projectile path.", 0.3, 0, 1.5, 0.05)
            .visibleWhen(this.projectiles::get);
    private final BoolSetting explosions = bool("Explosions", "Dodge primed TNT, TNT minecarts and swelling creepers.", true);
    private final NumberSetting fuse = number("Fuse", "Dodge TNT once its fuse is at or below this many ticks.", 15, 1, 80, 1)
            .visibleWhen(this.explosions::get);
    private final NumberSetting distance = number("Distance", "Maximum distance of a single teleport.", 5, 1, 9, 0.5);
    private final BoolSetting vertical = bool("Vertical", "Also try spots one block above and below.", true);
    private final BoolSetting requireGround = bool("Require Ground", "Only teleport onto spots with a block underneath.", true);
    private final BoolSetting throughWalls = bool("Through Walls", "Allow teleporting to spots behind blocks.", false);
    private final NumberSetting cooldown = number("Cooldown", "Ticks to wait between two dodges.", 2, 0, 20, 1);

    private int wait;
    private int dodges;

    public AutoDodge() { super("Auto Dodge", "Teleports you out of the way of projectiles and explosions.", Category.COMBAT); }

    @Override
    protected void onEnable() {
        wait = 0;
        dodges = 0;
    }

    @Override
    public void onTick() {
        if (wait > 0) { wait--; return; }
        if (mc.player.isPassenger() || mc.player.isSpectator() || !mc.player.isAlive()) return;

        List<Threat> threats = collectThreats();
        AABB box = mc.player.getBoundingBox();
        if (threats.stream().noneMatch(t -> t.hits(box))) return;

        Vec3 offset = findSafeOffset(box, threats);
        if (offset == null) return;
        mc.player.setPos(mc.player.position().add(offset));
        wait = cooldown.getInt();
        dodges++;
    }

    private List<Threat> collectThreats() {
        List<Threat> threats = new ArrayList<>();
        double range = 64;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == null || e.isRemoved() || mc.player.distanceToSqr(e) > range * range) continue;
            if (projectiles.get() && e instanceof Projectile p && p.getOwner() != mc.player) {
                ProjectilePath path = predict(p);
                if (path != null) threats.add(path);
            } else if (explosions.get()) {
                Blast blast = blastOf(e);
                if (blast != null) threats.add(blast);
            }
        }
        return threats;
    }

    /** Simulates a projectile's flight for {@link #lookahead} ticks, stopping at the first block hit. */
    private ProjectilePath predict(Projectile p) {
        Vec3 vel = p.getDeltaMovement();
        if (vel.lengthSqr() < 0.01) return null; // stuck in a block or resting

        List<Vec3> points = new ArrayList<>();
        Vec3 pos = p.position().add(0, p.getBbHeight() / 2, 0);
        points.add(pos);
        for (int i = 0; i < lookahead.getInt(); i++) {
            Vec3 next = pos.add(vel);
            HitResult hit = mc.level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() != HitResult.Type.MISS) {
                points.add(hit.getLocation());
                break;
            }
            points.add(next);
            pos = next;
            if (p instanceof AbstractHurtingProjectile f) {
                vel = vel.add(vel.normalize().scale(f.accelerationPower)).scale(0.95);
            } else {
                vel = vel.scale(0.99).subtract(0, p.getGravity(), 0);
            }
        }
        return new ProjectilePath(points, p.getBbWidth() / 2 + margin.get());
    }

    /** Returns the danger zone of an explosive entity that is about to go off, or null. */
    private Blast blastOf(Entity e) {
        // Vanilla explosions deal damage up to twice their power away.
        if (e instanceof PrimedTnt tnt && tnt.getFuse() <= fuse.getInt()) {
            return new Blast(e.position(), 8);
        }
        if (e instanceof MinecartTNT cart && cart.isPrimed() && cart.getFuse() <= fuse.getInt()) {
            return new Blast(e.position(), 8);
        }
        if (e instanceof Creeper c && c.getSwellDir() > 0) {
            return new Blast(e.position(), c.isPowered() ? 12 : 6);
        }
        return null;
    }

    /**
     * Searches rings of increasing radius around the player for a free spot that no
     * threat reaches. If explosions make every reachable spot unsafe, the spot that
     * is furthest from the blasts (and clear of projectiles) is used instead.
     */
    private Vec3 findSafeOffset(AABB box, List<Threat> threats) {
        double[] heights = vertical.get() ? new double[]{0, 1, -1} : new double[]{0};
        double max = distance.get();
        Vec3 fallback = null;
        double fallbackScore = minBlastDistance(box, threats) + 1; // must gain at least a block

        for (double r = 0.5; r <= max + 1e-6; r += 0.5) {
            for (int i = 0; i < DIRECTIONS; i++) {
                double angle = Math.PI * 2 * i / DIRECTIONS;
                for (double dy : heights) {
                    Vec3 offset = new Vec3(Math.cos(angle) * r, dy, Math.sin(angle) * r);
                    AABB moved = box.move(offset);
                    if (!canStand(box, moved)) continue;

                    boolean projectileSafe = true, blastSafe = true;
                    for (Threat t : threats) {
                        if (!t.hits(moved)) continue;
                        if (t instanceof Blast) blastSafe = false;
                        else { projectileSafe = false; break; }
                    }
                    if (!projectileSafe) continue;
                    if (blastSafe) return offset;

                    double score = minBlastDistance(moved, threats);
                    if (score > fallbackScore) {
                        fallbackScore = score;
                        fallback = offset;
                    }
                }
            }
        }
        return fallback;
    }

    private boolean canStand(AABB from, AABB to) {
        if (!mc.level.noCollision(mc.player, to)) return false;
        if (requireGround.get()) {
            AABB below = new AABB(to.minX, to.minY - 0.5, to.minZ, to.maxX, to.minY, to.maxZ);
            if (mc.level.noCollision(mc.player, below)) return false;
        }
        if (!throughWalls.get()) {
            Vec3 a = from.getCenter(), b = to.getCenter();
            HitResult hit = mc.level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() != HitResult.Type.MISS) return false;
        }
        return true;
    }

    private static double minBlastDistance(AABB box, List<Threat> threats) {
        double min = Double.MAX_VALUE;
        for (Threat t : threats) if (t instanceof Blast) min = Math.min(min, t.distance(box));
        return min;
    }

    @Override public String getInfo() { return String.valueOf(dodges); }
}
