package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import net.minecraft.world.level.material.FluidState;

public class Jesus extends Module {
    public Jesus() { super("Jesus", "Lets you walk on water and lava.", Category.MOVEMENT); }

    @Override
    public void onTick() {
        var p = mc.player;
        if (p.isShiftKeyDown()) return;
        FluidState below = mc.level.getFluidState(p.blockPosition().below());
        if (p.isInWater() || p.isInLava()) {
            // float up to the surface
            p.setDeltaMovement(p.getDeltaMovement().x, 0.11, p.getDeltaMovement().z);
        } else if (!below.isEmpty() && p.getDeltaMovement().y < 0) {
            double surface = p.blockPosition().below().getY() + below.getHeight(mc.level, p.blockPosition().below());
            if (p.getY() - surface < 0.1) {
                p.setDeltaMovement(p.getDeltaMovement().x, 0, p.getDeltaMovement().z);
                p.setOnGround(true);
                p.fallDistance = 0;
            }
        }
    }
}
