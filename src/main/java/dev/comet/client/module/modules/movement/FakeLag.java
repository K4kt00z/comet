package dev.comet.client.module.modules.movement;

import dev.comet.client.CometClient;
import dev.comet.client.event.PacketEvent;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.ColorSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.RenderUtil;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Buffers outgoing packets for a configurable delay to simulate latency,
 * flushing automatically on attack, velocity, or when the delay expires.
 */
public class FakeLag extends Module {
    public enum Mode { DYNAMIC, CONSTANT }

    private record TimedPacket(Packet<?> packet, long timeMs) {}

    private final EnumSetting<Mode> mode = mode("Mode", "Dynamic only lags near targets; Constant always buffers.", Mode.DYNAMIC);
    private final NumberSetting delay = number("Delay", "Maximum time to buffer outgoing packets (ms).", 250, 50, 1000, 10);
    private final BoolSetting onlyInCombat = bool("Only In Combat", "Only buffer packets when a player is nearby.", true)
            .visibleWhen(() -> mode.is(Mode.DYNAMIC));
    private final NumberSetting combatRange = number("Combat Range", "Distance to check for nearby players.", 6.0, 2.0, 12.0, 0.5)
            .visibleWhen(() -> mode.is(Mode.DYNAMIC) && onlyInCombat.get());
    private final BoolSetting flushOnAttack = bool("Flush On Attack", "Flush buffered packets before attacking.", true);
    private final BoolSetting flushOnVelocity = bool("Flush On Velocity", "Flush buffered packets when taking knockback.", true);
    private final BoolSetting renderBox = bool("Render Box", "Draw a box at your last server-side position.", true);
    private final ColorSetting boxColor = color("Box Color", "Colour of the server position box.", 0xFF9B6BFF)
            .visibleWhen(renderBox::get);

    private final Deque<TimedPacket> queued = new ArrayDeque<>();
    private boolean sending;
    private volatile boolean flushRequested;
    private Vec3 serverPos;

    public FakeLag() { super("Fake Lag", "Buffers outgoing packets to simulate latency.", Category.MOVEMENT); }

    @Override
    protected void onEnable() {
        synchronized (queued) { queued.clear(); }
        sending = false;
        flushRequested = false;
        serverPos = mc.player != null ? mc.player.position() : null;
    }

    @Override
    protected void onDisable() {
        flushAll();
        flushRequested = false;
        serverPos = null;
    }

    @Override
    public void onTick() {
        if (flushRequested) {
            flushRequested = false;
            flushAll();
            return;
        }
        if (mode.is(Mode.DYNAMIC) && onlyInCombat.get() && !hasNearbyTarget()) {
            flushAll();
            return;
        }
        long now = System.currentTimeMillis();
        long maxAge = delay.getInt();
        synchronized (queued) {
            TimedPacket oldest = queued.peekFirst();
            if (oldest != null && now - oldest.timeMs() >= maxAge) {
                flushAllLocked();
            }
        }
    }

    @SubscribeEvent
    public void onSend(PacketEvent.Send event) {
        Packet<?> packet = event.getPacket();
        if (sending) {
            trackServerPos(packet);
            return;
        }
        if (mc.player == null || mc.level == null) return;
        if (packet instanceof ServerboundKeepAlivePacket) return;

        if (flushOnAttack.get() && packet instanceof ServerboundInteractPacket) {
            flushAll();
            return;
        }
        if (mode.is(Mode.DYNAMIC) && onlyInCombat.get() && !hasNearbyTarget()) {
            trackServerPos(packet);
            return;
        }

        synchronized (queued) {
            queued.addLast(new TimedPacket(packet, System.currentTimeMillis()));
        }
        event.setCanceled(true);
    }

    @SubscribeEvent
    public void onReceive(PacketEvent.Receive event) {
        Packet<?> packet = event.getPacket();
        if (packet instanceof ClientboundPlayerPositionPacket) {
            flushRequested = true;
        } else if (flushOnVelocity.get() && packet instanceof ClientboundSetEntityMotionPacket p
                && mc.player != null && p.getId() == mc.player.getId()) {
            flushRequested = true;
        }
    }

    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        synchronized (queued) { queued.clear(); }
        serverPos = null;
        setEnabled(false);
    }

    @SubscribeEvent
    public void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || !renderBox.get()
                || mc.player == null || serverPos == null) return;
        boolean hasQueued;
        synchronized (queued) { hasQueued = !queued.isEmpty(); }
        if (!hasQueued) return;

        AABB box = mc.player.getDimensions(mc.player.getPose()).makeBoundingBox(serverPos);
        RenderUtil.begin(event.getPoseStack());
        RenderUtil.boxOutline(box, boxColor.get());
        RenderUtil.end();
    }

    private boolean hasNearbyTarget() {
        if (mc.player == null || mc.level == null) return false;
        double maxDistSq = combatRange.get() * combatRange.get();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof Player p) || p == mc.player || !p.isAlive()) continue;
            if (CometClient.get().friends().isFriend(p)) continue;
            if (mc.player.distanceToSqr(p) <= maxDistSq) return true;
        }
        return false;
    }

    private void trackServerPos(Packet<?> packet) {
        if (packet instanceof ServerboundMovePlayerPacket move && move.hasPosition()) {
            Vec3 base = serverPos != null ? serverPos : (mc.player != null ? mc.player.position() : Vec3.ZERO);
            serverPos = new Vec3(move.getX(base.x), move.getY(base.y), move.getZ(base.z));
        }
    }

    private void flushAll() {
        synchronized (queued) { flushAllLocked(); }
    }

    private void flushAllLocked() {
        if (queued.isEmpty()) return;
        if (mc.getConnection() == null) {
            queued.clear();
            return;
        }
        sending = true;
        try {
            while (!queued.isEmpty()) {
                Packet<?> p = queued.removeFirst().packet();
                trackServerPos(p);
                mc.getConnection().send(p);
            }
        } finally {
            sending = false;
        }
    }

    @Override public String getInfo() { return delay.getInt() + "ms"; }
}
