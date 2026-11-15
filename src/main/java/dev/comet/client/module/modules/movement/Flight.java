package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.PlayerUtil;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

public class Flight extends Module {
    public enum Mode { VELOCITY, ABILITIES }

    private final EnumSetting<Mode> mode = mode("Mode", "How you fly.", Mode.VELOCITY);
    private final NumberSetting speed = number("Speed", "Horizontal flying speed.", 1.0, 0.1, 10, 0.1);
    private final NumberSetting vSpeed = number("Vertical Speed", "Up/down speed.", 0.6, 0.1, 5, 0.1)
            .visibleWhen(() -> this.mode.is(Mode.VELOCITY));
    private final BoolSetting antiKick = bool("Anti Kick", "Periodically moves you down to avoid the vanilla fly kick.", true);

    private int ticks;

    public Flight() { super("Flight", "Lets you fly in survival.", Category.MOVEMENT); }

    @Override
    protected void onDisable() {
        if (mc.player == null) return;
        if (mode.is(Mode.ABILITIES) && !mc.player.isCreative() && !mc.player.isSpectator()) {
            mc.player.getAbilities().flying = false;
            mc.player.getAbilities().mayfly = false;
        }
        mc.player.getAbilities().setFlyingSpeed(0.05f);
    }

    @Override
    public void onTick() {
        var p = mc.player;
        ticks++;
        if (mode.is(Mode.ABILITIES)) {
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.getAbilities().setFlyingSpeed(speed.getFloat() / 10f);
        } else {
            double y = 0;
            if (mc.options.keyJump.isDown()) y += vSpeed.get();
            if (mc.options.keyShift.isDown()) y -= vSpeed.get();
            p.setDeltaMovement(p.getDeltaMovement().x, y, p.getDeltaMovement().z);
            PlayerUtil.setHorizontalSpeed(speed.get());
            p.fallDistance = 0;
        }

        if (antiKick.get() && ticks % 40 == 0 && !p.onGround()) {
            mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(p.getX(), p.getY() - 0.04, p.getZ(), false));
        }
    }

    @Override public String getInfo() { return mode.displayValue(); }
}
