package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;

public class Spider extends Module {
    private final NumberSetting speed = number("Speed", "Climbing speed.", 0.2, 0.05, 1, 0.05);

    public Spider() { super("Spider", "Lets you climb walls.", Category.MOVEMENT); }

    @Override
    public void onTick() {
        var p = mc.player;
        if (p.horizontalCollision && !p.isShiftKeyDown()) {
            p.setDeltaMovement(p.getDeltaMovement().x, speed.get(), p.getDeltaMovement().z);
            p.fallDistance = 0;
        }
    }
}
