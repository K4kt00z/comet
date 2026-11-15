package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.util.PlayerUtil;

public class Sprint extends Module {
    private final BoolSetting omni = bool("Omni", "Sprint in every direction, not just forwards.", false);

    public Sprint() { super("Sprint", "Sprints automatically.", Category.MOVEMENT); }

    @Override
    public void onTick() {
        var p = mc.player;
        if (p.getFoodData().getFoodLevel() <= 6 && !p.getAbilities().mayfly) return;
        if (p.horizontalCollision || p.isShiftKeyDown() || p.isUsingItem()) return;
        boolean moving = omni.get() ? PlayerUtil.isMoving() : p.input.forwardImpulse > 0;
        if (moving) p.setSprinting(true);
    }

    @Override
    protected void onDisable() { if (mc.player != null) mc.player.setSprinting(false); }
}
