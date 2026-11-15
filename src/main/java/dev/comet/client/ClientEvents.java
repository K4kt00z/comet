package dev.comet.client;

import dev.comet.client.command.CommandManager;
import dev.comet.client.gui.ClickGuiScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientChatEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

/** Global (always-on) client listeners: ticking, keybinds and chat commands. */
public class ClientEvents {
    private int autosaveTimer;

    @SubscribeEvent
    public void onTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        CometClient.get().modules().tick();

        // Periodically persist the config so a crash doesn't lose changes.
        if (++autosaveTimer >= 20 * 60) {
            autosaveTimer = 0;
            CometClient.get().config().save();
        }
    }

    @SubscribeEvent
    public void onKey(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getAction() != GLFW.GLFW_PRESS) return;
        if (mc.screen != null || mc.player == null) return;
        if (event.getKey() == GLFW.GLFW_KEY_UNKNOWN) return;

        // Pressing the prefix key opens chat pre-filled with the prefix, like vanilla '/'.
        String prefix = CommandManager.getPrefix();
        if (prefix.length() == 1 && event.getKey() == GLFW.GLFW_KEY_PERIOD && prefix.equals(".")) {
            // Defer to the next tick, like vanilla's '/', so the same keystroke's
            // char event doesn't get typed into the new chat box as well.
            mc.tell(() -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen(prefix)));
            return;
        }
        CometClient.get().modules().onKey(event.getKey());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onChat(ClientChatEvent event) {
        String msg = event.getMessage();
        if (msg.startsWith(CommandManager.getPrefix())) {
            event.setCanceled(true);
            Minecraft.getInstance().gui.getChat().addRecentChat(msg);
            CometClient.get().commands().dispatch(msg.substring(CommandManager.getPrefix().length()));
        }
    }

    public static void openClickGui() {
        Minecraft.getInstance().setScreen(new ClickGuiScreen());
    }
}
