package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.world.phys.Vec3;

public class ElytraBoost extends Module {
    private final NumberSetting speed = number("Speed", "Acceleration per tick while holding forward.", 0.05, 0.01, 0.5, 0.01);
    private final NumberSetting max = number("Max Speed", "Speed cap in blocks per tick.", 2.0, 0.5, 5, 0.1);

    public ElytraBoost() { super("Elytra Boost", "Accelerates you while gliding with an elytra.", Category.MOVEMENT); }

    @Override
    public void onTick() {
        var p = mc.player;
        if (!p.isFallFlying() || !mc.options.keyUp.isDown()) return;
        Vec3 look = p.getLookAngle();
        Vec3 v = p.getDeltaMovement().add(look.scale(speed.get()));
        if (v.length() > max.get()) v = v.normalize().scale(max.get());
        p.setDeltaMovement(v);
    }
}
