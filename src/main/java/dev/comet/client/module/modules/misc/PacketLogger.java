package dev.comet.client.module.modules.misc;

import dev.comet.client.CometClient;
import dev.comet.client.event.PacketEvent;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.StringSetting;
import dev.comet.client.util.ChatUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;

/**
 * Logs incoming and outgoing Minecraft network packets to chat or the client log
 * for inspecting traffic and building {@link AntiPacket} filters.
 */
public class PacketLogger extends Module {
    public enum Output { CHAT, CONSOLE, BOTH }
    public enum FilterMode { NONE, WHITELIST, BLACKLIST }

    private final BoolSetting incoming = bool("Incoming", "Log packets received from the server.", true);
    private final BoolSetting outgoing = bool("Outgoing", "Log packets sent to the server.", true);
    private final EnumSetting<Output> output = mode("Output", "Where to write logged packets.", Output.CHAT);
    private final BoolSetting details = bool("Details", "Include packet field values.", false);
    private final BoolSetting ignoreCancelled = bool("Ignore Cancelled", "Skip packets cancelled by other modules.", true);
    private final EnumSetting<FilterMode> filterMode = mode("Filter", "How the packet filter list is applied.", FilterMode.NONE);
    private final StringSetting packets = string("Packets", "Comma-separated packet names to match.", "")
            .visibleWhen(() -> !filterMode.is(FilterMode.NONE));

    public PacketLogger() { super("Packet Logger", "Logs incoming and outgoing network packets.", Category.MISC); }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onSend(PacketEvent.Send event) {
        if (!outgoing.get()) return;
        log(false, event.getPacket(), event.isCanceled());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onReceive(PacketEvent.Receive event) {
        if (!incoming.get()) return;
        log(true, event.getPacket(), event.isCanceled());
    }

    private void log(boolean in, Packet<?> packet, boolean canceled) {
        if (canceled && ignoreCancelled.get()) return;
        String name = packetName(packet);
        if (!passesFilter(name)) return;

        String extra = details.get() ? formatDetails(packet) : "";
        if (output.is(Output.CONSOLE) || output.is(Output.BOTH)) {
            CometClient.LOG.info("[PacketLogger] [{}] {}{}{}",
                    in ? "IN" : "OUT",
                    name,
                    canceled ? " [CANCELLED]" : "",
                    extra.isEmpty() ? "" : " " + extra);
        }
        if (output.is(Output.CHAT) || (output.is(Output.BOTH) && mc.player != null)) {
            MutableComponent msg = Component.literal(in ? "[IN] " : "[OUT] ")
                    .withStyle(in ? ChatFormatting.AQUA : ChatFormatting.GREEN)
                    .append(Component.literal(name).withStyle(ChatFormatting.WHITE));
            if (canceled) {
                msg.append(Component.literal(" [CANCELLED]").withStyle(ChatFormatting.RED));
            }
            if (!extra.isEmpty()) {
                msg.append(Component.literal(" " + extra).withStyle(ChatFormatting.GRAY));
            }
            ChatUtil.send(msg);
        }
    }

    private boolean passesFilter(String name) {
        if (filterMode.is(FilterMode.NONE)) return true;
        boolean matched = matchesList(name, packets.get());
        return filterMode.is(FilterMode.WHITELIST) ? matched : !matched;
    }

    /** Formats {@code Outer$Inner} as {@code Outer.Inner} without the package prefix. */
    private static String packetName(Packet<?> packet) {
        String full = packet.getClass().getName();
        int dot = full.lastIndexOf('.');
        String simple = dot >= 0 ? full.substring(dot + 1) : full;
        return simple.replace('$', '.');
    }

    private static boolean matchesList(String packetName, String rawList) {
        if (rawList == null || rawList.isBlank()) return false;
        String lower = packetName.toLowerCase(Locale.ROOT);
        for (String token : rawList.split(",")) {
            String t = token.trim().toLowerCase(Locale.ROOT);
            if (!t.isEmpty() && lower.contains(t)) return true;
        }
        return false;
    }

    private static String formatDetails(Packet<?> packet) {
        StringBuilder sb = new StringBuilder("(");
        boolean first = true;
        for (Class<?> c = packet.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                if (!f.trySetAccessible()) continue;
                Object val;
                try {
                    val = f.get(packet);
                } catch (IllegalAccessException e) {
                    continue;
                }
                if (!first) sb.append(", ");
                first = false;
                sb.append(f.getName()).append('=').append(formatValue(val));
                if (sb.length() >= 180) {
                    sb.append("...)");
                    return sb.toString();
                }
            }
        }
        return first ? "" : sb.append(')').toString();
    }

    private static String formatValue(Object val) {
        if (val == null) return "null";
        if (val instanceof Component comp) return '"' + truncate(comp.getString(), 32) + '"';
        if (val instanceof String s) return '"' + truncate(s, 32) + '"';
        if (val instanceof Object[] arr) return "[" + arr.length + "]";
        if (val instanceof Collection<?> col) return "[" + col.size() + "]";
        if (val instanceof Map<?, ?> map) return "{" + map.size() + "}";
        return truncate(String.valueOf(val), 48);
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    @Override public String getInfo() { return output.displayValue(); }
}
