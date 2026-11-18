package dev.comet.client.module.modules.combat;

import dev.comet.client.CometClient;
import dev.comet.client.event.PacketEvent;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.ColorSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.RenderUtil;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Delays incoming movement packets for the attacked target so their hitbox
 * lingers at older positions within reach.
 */
public class Backtrack extends Module {
    private record TimedPacket(Packet<?> packet, long timeMs) {}

    private final NumberSetting delay = number("Max Delay", "Maximum time to hold target position packets (ms).", 200, 50, 500, 10);
    private final NumberSetting maxRange = number("Max Range", "Maximum distance to keep backtracking a target.", 6.0, 3.0, 10.0, 0.5);
    private final BoolSetting playersOnly = bool("Players Only", "Only backtrack players.", true);
    private final BoolSetting smartFlush = bool("Smart Flush", "Release packets when the target moves closer to you.", true);
    private final BoolSetting flushOnVelocity = bool("Flush On Velocity", "Release packets when you take knockback.", true);
    private final BoolSetting renderBox = bool("Render Box", "Draw a box at the target's real server-side position.", true);
    private final ColorSetting boxColor = color("Box Color", "Colour of the real position box.", 0xFFFF5050)
            .visibleWhen(renderBox::get);

    private final Deque<TimedPacket> queued = new ArrayDeque<>();
    private volatile int targetId = -1;
    private volatile Vec3 realPos;
    private volatile boolean flushRequested;

    public Backtrack() { super("Backtrack", "Delays target movement packets to extend reach.", Category.COMBAT); }

    @Override
    protected void onEnable() {
        synchronized (queued) { queued.clear(); }
        targetId = -1;
        realPos = null;
        flushRequested = false;
    }

    @Override
    protected void onDisable() {
        flushAll();
        targetId = -1;
        realPos = null;
        flushRequested = false;
    }

    @Override
    public void onTick() {
        if (flushRequested) {
            flushRequested = false;
            flushAll();
            return;
        }
        int id = targetId;
        Entity target = id != -1 ? mc.level.getEntity(id) : null;
        if (target == null || !isValidTarget(target) || mc.player.distanceTo(target) > maxRange.get()) {
            flushAll();
            targetId = -1;
            realPos = null;
            return;
        }

        Vec3 server = realPos;
        if (smartFlush.get() && server != null) {
            double realDistSq = mc.player.position().distanceToSqr(server);
            double clientDistSq = mc.player.position().distanceToSqr(target.position());
            if (realDistSq + 0.01 < clientDistSq) {
                flushAll();
                return;
            }
        }

        long now = System.currentTimeMillis();
        long maxAge = delay.getInt();
        synchronized (queued) {
            while (!queued.isEmpty() && now - queued.peekFirst().timeMs() >= maxAge) {
                replay(queued.removeFirst().packet());
            }
        }
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (event.getEntity() != mc.player) return;
        Entity hit = event.getTarget();
        if (!isValidTarget(hit)) return;
        if (targetId != hit.getId()) {
            flushAll();
            targetId = hit.getId();
            realPos = hit.position();
        }
    }

    @SubscribeEvent
    public void onReceive(PacketEvent.Receive event) {
        if (mc.player == null || mc.level == null) return;
        Packet<?> packet = event.getPacket();

        if (packet instanceof ClientboundPlayerPositionPacket) {
            flushRequested = true;
            return;
        }
        if (flushOnVelocity.get() && packet instanceof ClientboundSetEntityMotionPacket p && p.getId() == mc.player.getId()) {
            flushRequested = true;
            return;
        }

        int id = targetId;
        if (id == -1) return;

        if (packet instanceof ClientboundMoveEntityPacket move) {
            Entity e = move.getEntity(mc.level);
            if (e != null && e.getId() == id) {
                if (move.hasPosition()) {
                    Vec3 base = realPos != null ? realPos : e.position();
                    realPos = base.add(move.getXa() / 4096.0, move.getYa() / 4096.0, move.getZa() / 4096.0);
                }
                synchronized (queued) {
                    queued.addLast(new TimedPacket(move, System.currentTimeMillis()));
                }
                event.setCanceled(true);
            }
        } else if (packet instanceof ClientboundTeleportEntityPacket tp && tp.getId() == id) {
            realPos = new Vec3(tp.getX(), tp.getY(), tp.getZ());
            synchronized (queued) {
                queued.addLast(new TimedPacket(tp, System.currentTimeMillis()));
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        synchronized (queued) { queued.clear(); }
        targetId = -1;
        realPos = null;
        setEnabled(false);
    }

    @SubscribeEvent
    public void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || !renderBox.get()
                || mc.level == null || targetId == -1 || realPos == null) return;
        boolean hasQueued;
        synchronized (queued) { hasQueued = !queued.isEmpty(); }
        if (!hasQueued) return;

        Entity target = mc.level.getEntity(targetId);
        if (target == null) return;

        AABB box = target.getDimensions(target.getPose()).makeBoundingBox(realPos);
        RenderUtil.begin(event.getPoseStack());
        RenderUtil.boxOutline(box, boxColor.get());
        RenderUtil.end();
    }

    private boolean isValidTarget(Entity e) {
        if (!(e instanceof LivingEntity) || !e.isAlive() || e == mc.player) return false;
        if (playersOnly.get() && !(e instanceof Player)) return false;
        return !(e instanceof Player p) || !CometClient.get().friends().isFriend(p);
    }

    private void flushAll() {
        synchronized (queued) {
            if (mc.getConnection() == null || mc.level == null) {
                queued.clear();
                return;
            }
            while (!queued.isEmpty()) {
                replay(queued.removeFirst().packet());
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void replay(Packet<?> packet) {
        if (mc.getConnection() != null) {
            ((Packet<ClientGamePacketListener>) packet).handle(mc.getConnection());
        }
    }

    @Override public String getInfo() { return delay.getInt() + "ms"; }
}
