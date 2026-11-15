package dev.comet.client.module.modules.combat;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.EnumSetting;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent;

public class Criticals extends Module {
    public enum Mode { PACKET, JUMP, MINI_JUMP }

    private final EnumSetting<Mode> mode = mode("Mode", "How criticals are performed.", Mode.PACKET);

    public Criticals() { super("Criticals", "Makes your melee hits critical hits.", Category.COMBAT); }

    @SubscribeEvent
    public void onAttackKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack() && mc.hitResult instanceof EntityHitResult) doCritical();
    }

    /** Called right before an attack packet is sent. */
    public void doCritical() {
        var p = mc.player;
        if (p == null || !p.onGround() || p.isInWater() || p.isInLava() || p.onClimbable()) return;
        switch (mode.get()) {
            case PACKET -> {
                double x = p.getX(), y = p.getY(), z = p.getZ();
                mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(x, y + 0.0625, z, false));
                mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(x, y, z, false));
            }
            case JUMP -> p.jumpFromGround();
            case MINI_JUMP -> p.setDeltaMovement(p.getDeltaMovement().x, 0.1, p.getDeltaMovement().z);
        }
    }

    @Override public String getInfo() { return mode.displayValue(); }
}
