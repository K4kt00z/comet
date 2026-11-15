package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;

public class FastBreak extends Module {
    private final BoolSetting noDelay = bool("No Delay", "Removes the 5 tick delay between breaking blocks.", true);

    public FastBreak() { super("Fast Break", "Breaks blocks faster.", Category.PLAYER); }

    @Override
    public void onTick() {
        if (noDelay.get()) mc.gameMode.destroyDelay = 0;
    }
}
