package dev.comet.client.module.modules.misc;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.NumberSetting;

public class AntiAfk extends Module {
    private final NumberSetting interval = number("Interval", "Seconds between actions.", 15, 2, 120, 1);
    private final BoolSetting jump = bool("Jump", "Jump.", true);
    private final BoolSetting spin = bool("Spin", "Turn around.", true);
    private final BoolSetting swing = bool("Swing", "Swing your hand.", false);

    private int ticks;

    public AntiAfk() { super("Anti AFK", "Performs small actions so you are not kicked for being idle.", Category.MISC); }

    @Override
    public void onTick() {
        if (++ticks < interval.get() * 20) return;
        ticks = 0;
        if (jump.get() && mc.player.onGround()) mc.player.jumpFromGround();
        if (spin.get()) mc.player.setYRot(mc.player.getYRot() + 90 + (float) (Math.random() * 90));
        if (swing.get()) mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }
}
