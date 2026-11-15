package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.PlayerUtil;

public class Speed extends Module {
    public enum Mode { STRAFE, VANILLA }

    private final EnumSetting<Mode> mode = mode("Mode", "Speed technique.", Mode.STRAFE);
    private final NumberSetting speed = number("Speed", "Movement speed in blocks per tick.", 0.32, 0.1, 3, 0.01);
    private final NumberSetting jumpHeight = number("Jump Height", "Hop height in strafe mode.", 0.40, 0.1, 1, 0.01)
            .visibleWhen(() -> this.mode.is(Mode.STRAFE));

    public Speed() { super("Speed", "Makes you move faster.", Category.MOVEMENT); }

    @Override
    public void onTick() {
        var p = mc.player;
        if (p.isInWater() || p.isInLava() || p.isFallFlying() || p.getAbilities().flying || p.isShiftKeyDown()) return;
        if (!PlayerUtil.isMoving()) return;
        if (mode.is(Mode.STRAFE) && p.onGround()) {
            p.setDeltaMovement(p.getDeltaMovement().x, jumpHeight.get(), p.getDeltaMovement().z);
        }
        PlayerUtil.setHorizontalSpeed(speed.get());
    }

    @Override public String getInfo() { return mode.displayValue(); }
}
