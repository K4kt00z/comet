package dev.comet.client.module.modules.misc;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

public class AutoReconnect extends Module {
    private final NumberSetting delay = number("Delay", "Seconds to wait before reconnecting.", 5, 1, 60, 1);

    private ServerData lastServer;
    private int countdown = -1;
    private Button button;

    public AutoReconnect() { super("Auto Reconnect", "Reconnects to the server after you get disconnected.", Category.MISC); }

    @SubscribeEvent
    public void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        lastServer = mc.getCurrentServer();
    }

    @SubscribeEvent
    public void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof DisconnectedScreen screen)) return;
        if (lastServer == null) return;
        countdown = delay.getInt() * 20;
        button = Button.builder(Component.literal("Reconnecting..."), b -> reconnect())
                .bounds(screen.width / 2 - 100, screen.height - 30, 200, 20).build();
        event.addListener(button);
    }

    // Module.onTick only runs in game, so tick the countdown from the global client tick here.
    @SubscribeEvent
    public void onTick(ClientTickEvent.Post event) {
        if (!(mc.screen instanceof DisconnectedScreen)) { countdown = -1; return; }
        if (countdown < 0) return;
        if (button != null) button.setMessage(Component.literal("Reconnecting in " + (countdown / 20 + 1) + "s"));
        if (--countdown == 0) reconnect();
    }

    private void reconnect() {
        countdown = -1;
        if (lastServer == null) return;
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(lastServer.ip), lastServer, false, null);
    }
}
