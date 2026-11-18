package dev.comet.client.module.modules.misc;

import dev.comet.client.event.PacketEvent;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.StringSetting;
import dev.comet.client.util.ChatUtil;
import net.minecraft.network.protocol.Packet;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.Locale;

/**
 * Cancels selected incoming and outgoing network packets before they are sent
 * or handled by the client.
 */
public class AntiPacket extends Module {
    public enum Mode { BLACKLIST, WHITELIST }

    private final BoolSetting incoming = bool("Incoming", "Cancel matching packets received from the server.", true);
    private final BoolSetting outgoing = bool("Outgoing", "Cancel matching packets sent to the server.", true);
    private final EnumSetting<Mode> mode = mode("Mode", "Blacklist cancels listed packets; Whitelist cancels everything else.", Mode.BLACKLIST);
    private final StringSetting packets = string("Packets", "Comma-separated packet names (e.g. MovePlayer, KeepAlive).", "");
    private final BoolSetting logCancelled = bool("Log Cancelled", "Print a chat message when a packet is cancelled.", false);

    private int cancelledCount;

    public AntiPacket() { super("Anti Packet", "Cancels selected incoming and outgoing packets.", Category.MISC); }

    @Override
    protected void onEnable() {
        cancelledCount = 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onSend(PacketEvent.Send event) {
        if (!outgoing.get()) return;
        handle(event, false);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onReceive(PacketEvent.Receive event) {
        if (!incoming.get()) return;
        handle(event, true);
    }

    private void handle(PacketEvent event, boolean in) {
        String name = packetName(event.getPacket());
        boolean listed = matchesList(name, packets.get());
        boolean shouldCancel = mode.is(Mode.BLACKLIST) ? listed : !listed;
        if (!shouldCancel) return;

        event.setCanceled(true);
        cancelledCount++;
        if (logCancelled.get()) {
            ChatUtil.info("Cancelled %s %s", in ? "IN" : "OUT", name);
        }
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
        int innerDot = lower.indexOf('.');
        String outer = innerDot >= 0 ? lower.substring(0, innerDot) : lower;
        String stripped = stripAffixes(lower);
        String strippedOuter = stripAffixes(outer);

        for (String token : rawList.split(",")) {
            String t = token.trim().toLowerCase(Locale.ROOT);
            if (t.isEmpty()) continue;
            if (lower.equals(t) || outer.equals(t) || stripped.equals(t) || strippedOuter.equals(t)) {
                return true;
            }
        }
        return false;
    }

    private static String stripAffixes(String name) {
        String s = name;
        if (s.startsWith("serverbound")) s = s.substring("serverbound".length());
        else if (s.startsWith("clientbound")) s = s.substring("clientbound".length());
        int dot = s.indexOf('.');
        String head = dot >= 0 ? s.substring(0, dot) : s;
        String tail = dot >= 0 ? s.substring(dot) : "";
        if (head.endsWith("packet")) head = head.substring(0, head.length() - "packet".length());
        return head + tail;
    }

    @Override public String getInfo() { return cancelledCount > 0 ? String.valueOf(cancelledCount) : null; }
}
