package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import net.minecraft.client.gui.screens.DeathScreen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

public class AutoRespawn extends Module {
    public AutoRespawn() { super("Auto Respawn", "Respawns you immediately after death.", Category.PLAYER); }

    @SubscribeEvent
    public void onScreen(ScreenEvent.Opening event) {
        if (event.getNewScreen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
            event.setCanceled(true);
        }
    }
}
