package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;

public class SafeWalk extends Module {
    public static SafeWalk INSTANCE;

    public SafeWalk() {
        super("Safe Walk", "Stops you from walking off edges, like sneaking.", Category.MOVEMENT);
        INSTANCE = this;
    }
}
