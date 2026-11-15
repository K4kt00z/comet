package dev.comet.client.module.modules.world;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;

public class Timer extends Module {
    public static Timer INSTANCE;

    private final NumberSetting speed = number("Speed", "Game speed multiplier.", 1.5, 0.1, 10, 0.05);

    public Timer() {
        super("Timer", "Changes the client tick speed.", Category.WORLD);
        INSTANCE = this;
    }

    public float getMultiplier() { return speed.getFloat(); }

    @Override public String getInfo() { return speed.displayValue(); }
}
