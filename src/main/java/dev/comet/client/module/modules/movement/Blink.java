package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.event.PacketEvent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

public class Blink extends Module {
    private final List<Packet<?>> queued = new ArrayList<>();
    private boolean flushing;

    public Blink() { super("Blink", "Holds back movement packets, then sends them all at once.", Category.MOVEMENT); }

    @SubscribeEvent
    public void onSend(PacketEvent.Send event) {
        if (flushing) return;
        if (event.getPacket() instanceof ServerboundMovePlayerPacket) {
            synchronized (queued) { queued.add(event.getPacket()); }
            event.setCanceled(true);
        }
    }

    @Override
    protected void onDisable() {
        if (mc.getConnection() == null) { queued.clear(); return; }
        flushing = true;
        synchronized (queued) {
            for (Packet<?> p : queued) mc.getConnection().send(p);
            queued.clear();
        }
        flushing = false;
    }

    @Override public String getInfo() { return String.valueOf(queued.size()); }
}
