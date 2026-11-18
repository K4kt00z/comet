package dev.comet.client.module.modules.movement;

import com.mojang.authlib.GameProfile;
import dev.comet.client.event.PacketEvent;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.setting.StringSetting;
import dev.comet.client.util.ChatUtil;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Blink extends Module {
    public enum Mode { PACKET, TELEPORT }

    private static final int GHOST_ID = -0xC0E7;
    // ServerGamePacketListenerImpl resets the movement allowance when > 5 move packets arrive in one tick.
    private static final int FLUSH_PER_TICK = 4;

    private final EnumSetting<Mode> mode = mode("Mode", "Packet holds movement packets; Teleport moves to target coordinates.", Mode.PACKET);
    private final BoolSetting ghost = bool("Ghost", "Show a copy of yourself where the server thinks you are.", true)
            .visibleWhen(() -> mode.is(Mode.PACKET));
    private final BoolSetting throughWalls = bool("Through Walls", "Phase through solid blocks while blinking.", false)
            .visibleWhen(() -> mode.is(Mode.PACKET));
    private final NumberSetting phaseSpeed = number("Phase Speed", "Vertical speed while phasing through walls.", 0.4, 0.1, 2.0, 0.05)
            .visibleWhen(() -> mode.is(Mode.PACKET) && throughWalls.get());
    private final StringSetting target = string("Target", "Target coordinates (x y z, supports ~ relative).", "0 64 0")
            .visibleWhen(() -> mode.is(Mode.TELEPORT));

    private final List<Packet<?>> queued = new ArrayList<>();
    private final Flusher flusher = new Flusher();
    private boolean flushing;
    private boolean sending;
    private boolean phasing;
    private volatile boolean serverTeleported;
    private Ghost ghostEntity;

    public Blink() { super("Blink", "Holds back movement packets, then sends them all at once.", Category.MOVEMENT); }

    @Override
    protected void onEnable() {
        serverTeleported = false;
        if (mode.is(Mode.TELEPORT)) {
            flusher.stop();
            synchronized (queued) { queued.clear(); }
            return;
        }
        flusher.stop();
        if (ghost.get() && mc.player != null && mc.level != null) spawnGhost();
    }

    @Override
    protected void onDisable() {
        removeGhost();
        if (phasing && mc.player != null && !mc.player.isSpectator()) {
            mc.player.noPhysics = false;
        }
        phasing = false;
        serverTeleported = false;
        if (mode.is(Mode.TELEPORT) || mc.getConnection() == null) {
            flusher.stop();
            synchronized (queued) { queued.clear(); }
            return;
        }
        flushBatch(FLUSH_PER_TICK);
        boolean remaining;
        synchronized (queued) { remaining = !queued.isEmpty(); }
        if (remaining) flusher.start();
        else flusher.stop();
    }

    @Override
    public void onTick() {
        if (mode.is(Mode.TELEPORT)) {
            teleportToTarget();
            setEnabled(false);
            return;
        }
        if (throughWalls.get()) {
            mc.player.noPhysics = true;
            double y = 0;
            if (mc.options.keyJump.isDown()) y += phaseSpeed.get();
            if (mc.options.keyShift.isDown()) y -= phaseSpeed.get();
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().x, y, mc.player.getDeltaMovement().z);
            mc.player.fallDistance = 0;
            phasing = true;
        } else if (phasing) {
            if (!mc.player.isSpectator()) mc.player.noPhysics = false;
            phasing = false;
        }
        if (serverTeleported) {
            serverTeleported = false;
            synchronized (queued) { queued.clear(); }
            removeGhost();
            if (ghost.get()) spawnGhost();
        }
    }

    @SubscribeEvent
    public void onSend(PacketEvent.Send event) {
        if (sending || mode.is(Mode.TELEPORT)) return;
        if (event.getPacket() instanceof ServerboundMovePlayerPacket) {
            synchronized (queued) { queued.add(event.getPacket()); }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onReceive(PacketEvent.Receive event) {
        if (mode.is(Mode.PACKET) && event.getPacket() instanceof ClientboundPlayerPositionPacket) {
            serverTeleported = true;
        }
    }

    /** Queued packets belong to the old connection; never replay them on a new one. */
    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        flusher.stop();
        synchronized (queued) { queued.clear(); }
        ghostEntity = null;
        setEnabled(false);
    }

    private void teleportToTarget() {
        Vec3 dest = parseTarget();
        if (dest == null) {
            ChatUtil.error("Invalid target coordinates '%s'. Expected: x y z", target.get());
            return;
        }
        var entity = mc.player.getVehicle() != null ? mc.player.getVehicle() : mc.player;
        double dx = dest.x - entity.getX();
        double dy = dest.y - entity.getY();
        double dz = dest.z - entity.getZ();
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

        entity.setPos(dest.x, dest.y, dest.z);
        if (mc.getConnection() != null && entity == mc.player) {
            sending = true;
            try {
                // Up to 5 packets in one tick raises the server's per-tick distance allowance from 10 to ~22 blocks.
                if (!mc.isLocalServer() && dist > 10.0) {
                    for (int i = 1; i <= 4; i++) {
                        double t = i / 5.0;
                        mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(
                                dest.x - dx * (1.0 - t),
                                dest.y - dy * (1.0 - t),
                                dest.z - dz * (1.0 - t),
                                mc.player.onGround()
                        ));
                    }
                }
                mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(dest.x, dest.y, dest.z, mc.player.onGround()));
            } finally {
                sending = false;
            }
        }
        ChatUtil.info("Blinked to %.1f, %.1f, %.1f.", dest.x, dest.y, dest.z);
    }

    private Vec3 parseTarget() {
        String raw = target.get().trim();
        if (raw.isEmpty()) return null;
        String[] parts = raw.split("[,\\s]+");
        if (parts.length != 3) return null;
        try {
            double x = parseCoord(parts[0], mc.player.getX());
            double y = parseCoord(parts[1], mc.player.getY());
            double z = parseCoord(parts[2], mc.player.getZ());
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
            return new Vec3(x, y, z);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static double parseCoord(String token, double current) {
        if (token.startsWith("~")) {
            String rest = token.substring(1);
            return current + (rest.isEmpty() ? 0.0 : Double.parseDouble(rest));
        }
        return Double.parseDouble(token);
    }

    private void flushBatch(int max) {
        if (mc.getConnection() == null) {
            synchronized (queued) { queued.clear(); }
            return;
        }
        List<Packet<?>> batch = new ArrayList<>(max);
        synchronized (queued) {
            int count = Math.min(max, queued.size());
            for (int i = 0; i < count; i++) batch.add(queued.remove(0));
        }
        if (batch.isEmpty()) return;
        sending = true;
        try {
            for (Packet<?> p : batch) mc.getConnection().send(p);
        } finally {
            sending = false;
        }
    }

    private void spawnGhost() {
        var p = mc.player;
        Ghost g = new Ghost(mc.level, new GameProfile(UUID.randomUUID(), p.getGameProfile().getName()), p.getSkin());
        g.setId(GHOST_ID);
        g.copyPosition(p);
        g.setYHeadRot(p.getYHeadRot());
        g.yBodyRot = p.yBodyRot;
        g.setPose(p.getPose());
        for (EquipmentSlot slot : EquipmentSlot.values()) g.setItemSlot(slot, p.getItemBySlot(slot).copy());
        mc.level.addEntity(g);
        ghostEntity = g;
    }

    private void removeGhost() {
        if (ghostEntity != null && mc.level != null && ghostEntity.level() == mc.level) {
            mc.level.removeEntity(GHOST_ID, Entity.RemovalReason.DISCARDED);
        }
        ghostEntity = null;
    }

    /** True for the Blink ghost, so combat modules don't target it. */
    public static boolean isGhost(Entity e) { return e instanceof Ghost; }

    @Override
    public String getInfo() {
        if (mode.is(Mode.TELEPORT)) return "TP";
        synchronized (queued) { return String.valueOf(queued.size()); }
    }

    /** Drains queued movement packets across ticks after Blink disables so the server does not reject the burst. */
    private class Flusher {
        void start() {
            if (!flushing) {
                flushing = true;
                NeoForge.EVENT_BUS.register(this);
            }
        }

        void stop() {
            if (flushing) {
                flushing = false;
                NeoForge.EVENT_BUS.unregister(this);
            }
        }

        @SubscribeEvent
        public void onTick(ClientTickEvent.Pre event) {
            if (mc.getConnection() == null || mc.player == null) {
                synchronized (queued) { queued.clear(); }
                stop();
                return;
            }
            flushBatch(FLUSH_PER_TICK);
            synchronized (queued) {
                if (queued.isEmpty()) stop();
            }
        }

        @SubscribeEvent
        public void onSend(PacketEvent.Send event) {
            if (sending) return;
            if (event.getPacket() instanceof ServerboundMovePlayerPacket) {
                synchronized (queued) { queued.add(event.getPacket()); }
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            synchronized (queued) { queued.clear(); }
            stop();
        }
    }

    /** Client-only stand-in for the player at their last server-side position. */
    private static class Ghost extends RemotePlayer {
        private final PlayerSkin skin;

        Ghost(ClientLevel level, GameProfile profile, PlayerSkin skin) {
            super(level, profile);
            this.skin = skin;
            noPhysics = true;
        }

        @Override public PlayerSkin getSkin() { return skin; }
        @Override public boolean isPickable() { return false; }
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }
        @Override public void aiStep() {} // stay frozen in place
    }
}
