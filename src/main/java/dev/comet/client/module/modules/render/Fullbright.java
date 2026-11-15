package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.EnumSetting;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public class Fullbright extends Module {
    public enum Mode { GAMMA, NIGHT_VISION }

    private final EnumSetting<Mode> mode = mode("Mode", "How brightness is increased.", Mode.GAMMA);
    private double oldGamma = 1.0;

    public Fullbright() { super("Fullbright", "Lets you see in the dark.", Category.RENDER); }

    @Override
    protected void onEnable() { oldGamma = mc.options.gamma().get(); }

    @Override
    public void onTick() {
        if (mode.is(Mode.GAMMA)) {
            mc.options.gamma().value = 16.0;
        } else {
            mc.options.gamma().value = oldGamma;
            mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 420, 0, false, false));
        }
    }

    @Override
    protected void onDisable() {
        mc.options.gamma().value = Math.min(oldGamma, 1.0);
        if (mc.player != null && mode.is(Mode.NIGHT_VISION)) mc.player.removeEffect(MobEffects.NIGHT_VISION);
    }
}
