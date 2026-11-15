package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

public class AirJump extends Module {
    public AirJump() { super("Air Jump", "Lets you jump while in the air.", Category.MOVEMENT); }

    @SubscribeEvent
    public void onKey(InputEvent.Key event) {
        if (mc.player == null || mc.screen != null || event.getAction() != GLFW.GLFW_PRESS) return;
        if (mc.options.keyJump.matches(event.getKey(), event.getScanCode()) && !mc.player.onGround()) {
            mc.player.jumpFromGround();
        }
    }
}
