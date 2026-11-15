package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;

public class AutoWalk extends Module {
    public AutoWalk() { super("Auto Walk", "Holds the forward key for you.", Category.MOVEMENT); }

    @Override
    public void onTick() { mc.options.keyUp.setDown(true); }

    @Override
    protected void onDisable() { mc.options.keyUp.setDown(false); }
}
