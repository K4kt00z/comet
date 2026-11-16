package dev.comet.client.module.modules.movement;

import com.mojang.authlib.GameProfile;
import dev.comet.client.event.PacketEvent;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Blink extends Module {
    private static final int GHOST_ID = -0xC0E7;

    private final BoolSetting ghost = bool("Ghost", "Show a copy of yourself where the server thinks you are.", true);

    private final List<Packet<?>> queued = new ArrayList<>();
    private boolean flushing;
    private Ghost ghostEntity;

    public Blink() { super("Blink", "Holds back movement packets, then sends them all at once.", Category.MOVEMENT); }

    @Override
    protected void onEnable() {
        if (ghost.get() && mc.player != null && mc.level != null) spawnGhost();
    }

    @Override
    protected void onDisable() {
        removeGhost();
        if (mc.getConnection() == null) { queued.clear(); return; }
        flushing = true;
        synchronized (queued) {
            for (Packet<?> p : queued) mc.getConnection().send(p);
            queued.clear();
        }
        flushing = false;
    }

    @SubscribeEvent
    public void onSend(PacketEvent.Send event) {
        if (flushing) return;
        if (event.getPacket() instanceof ServerboundMovePlayerPacket) {
            synchronized (queued) { queued.add(event.getPacket()); }
            event.setCanceled(true);
        }
    }

    /** Queued packets belong to the old connection; never replay them on a new one. */
    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        synchronized (queued) { queued.clear(); }
        ghostEntity = null;
        setEnabled(false);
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

    @Override public String getInfo() { return String.valueOf(queued.size()); }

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
