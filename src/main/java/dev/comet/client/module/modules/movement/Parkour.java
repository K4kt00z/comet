package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;

public class Parkour extends Module {
    public Parkour() { super("Parkour", "Jumps automatically at the edge of blocks.", Category.MOVEMENT); }

    @Override
    public void onTick() {
        var p = mc.player;
        if (!p.onGround() || p.isShiftKeyDown() || mc.options.keyJump.isDown()) return;
        var next = p.getBoundingBox().move(0, -0.5, 0).inflate(-0.001, 0, -0.001);
        if (mc.level.noCollision(p, next)) p.jumpFromGround();
    }
}
