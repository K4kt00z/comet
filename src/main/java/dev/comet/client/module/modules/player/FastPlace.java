package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;

public class FastPlace extends Module {
    private final NumberSetting delay = number("Delay", "Ticks between using items (vanilla is 4).", 0, 0, 4, 1);

    public FastPlace() { super("Fast Place", "Removes the delay between placing blocks and using items.", Category.PLAYER); }

    @Override
    public void onTick() {
        if (mc.rightClickDelay > delay.getInt()) mc.rightClickDelay = delay.getInt();
    }
}
