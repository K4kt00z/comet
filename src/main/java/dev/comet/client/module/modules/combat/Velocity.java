package dev.comet.client.module.modules.combat;

import dev.comet.client.event.PacketEvent;
import dev.comet.client.mixin.ClientboundExplodePacketAccessor;
import dev.comet.client.mixin.ClientboundSetEntityMotionPacketAccessor;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.neoforged.bus.api.SubscribeEvent;

public class Velocity extends Module {
    private final NumberSetting horizontal = number("Horizontal", "Percentage of horizontal knockback to take.", 0, 0, 100, 1);
    private final NumberSetting vertical = number("Vertical", "Percentage of vertical knockback to take.", 0, 0, 100, 1);

    public Velocity() { super("Velocity", "Reduces or removes knockback.", Category.COMBAT); }

    @SubscribeEvent
    public void onPacket(PacketEvent.Receive event) {
        if (mc.player == null) return;
        double h = horizontal.get() / 100.0, v = vertical.get() / 100.0;
        if (event.getPacket() instanceof ClientboundSetEntityMotionPacket p && p.getId() == mc.player.getId()) {
            if (h == 0 && v == 0) { event.setCanceled(true); return; }
            var acc = (ClientboundSetEntityMotionPacketAccessor) p;
            acc.comet$setXa((int) (p.getXa() * 8000 * h));
            acc.comet$setYa((int) (p.getYa() * 8000 * v));
            acc.comet$setZa((int) (p.getZa() * 8000 * h));
        } else if (event.getPacket() instanceof ClientboundExplodePacket p) {
            var acc = (ClientboundExplodePacketAccessor) p;
            acc.comet$setKnockbackX((float) (p.getKnockbackX() * h));
            acc.comet$setKnockbackY((float) (p.getKnockbackY() * v));
            acc.comet$setKnockbackZ((float) (p.getKnockbackZ() * h));
        }
    }

    @Override public String getInfo() { return horizontal.getInt() + "% " + vertical.getInt() + "%"; }
}
