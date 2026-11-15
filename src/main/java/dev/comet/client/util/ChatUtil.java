package dev.comet.client.util;

import dev.comet.client.CometClient;
import dev.comet.client.module.Module;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class ChatUtil {
    private ChatUtil() {}

    private static MutableComponent prefix() {
        return Component.literal("[").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal(CometClient.NAME).withStyle(s -> s.withColor(0x9B6BFF)))
                .append(Component.literal("] ").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static void send(Component message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            CometClient.LOG.info(message.getString());
            return;
        }
        mc.execute(() -> mc.gui.getChat().addMessage(prefix().append(message)));
    }

    public static void info(String message, Object... args) {
        send(Component.literal(String.format(message, args)).withStyle(ChatFormatting.GRAY));
    }

    public static void error(String message, Object... args) {
        send(Component.literal(String.format(message, args)).withStyle(ChatFormatting.RED));
    }

    public static void toggleMessage(Module module) {
        send(Component.literal(module.getName() + " ").withStyle(ChatFormatting.WHITE)
                .append(module.isEnabled()
                        ? Component.literal("enabled").withStyle(ChatFormatting.GREEN)
                        : Component.literal("disabled").withStyle(ChatFormatting.RED)));
    }
}
