package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.event.PacketEvent;
import dev.comet.client.mixin.ServerboundMovePlayerPacketAccessor;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.neoforged.bus.api.SubscribeEvent;

public class NoFall extends Module {
    public NoFall() { super("No Fall", "Prevents fall damage by telling the server you are on the ground.", Category.MOVEMENT); }

    @SubscribeEvent
    public void onSend(PacketEvent.Send event) {
        if (mc.player == null || mc.player.isFallFlying() || mc.player.isCreative()) return;
        if (event.getPacket() instanceof ServerboundMovePlayerPacket packet && mc.player.fallDistance > 2.5f) {
            ((ServerboundMovePlayerPacketAccessor) packet).comet$setOnGround(true);
        }
    }
}
