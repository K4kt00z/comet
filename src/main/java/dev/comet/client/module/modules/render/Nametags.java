package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.CometClient;
import dev.comet.client.setting.BoolSetting;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;

public class Nametags extends Module {
    private final BoolSetting health = bool("Health", "Show health.", true);
    private final BoolSetting ping = bool("Ping", "Show player latency.", true);
    private final BoolSetting distance = bool("Distance", "Show distance.", false);
    private final BoolSetting mobs = bool("Mobs", "Show nametags for all living entities.", false);

    public Nametags() { super("Nametags", "Shows better nametags with health and ping.", Category.RENDER); }

    @SubscribeEvent
    public void onNametag(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living) || living == mc.player) return;
        if (!(living instanceof Player) && !mobs.get()) return;
        event.setCanRender(TriState.TRUE);

        MutableComponent text = Component.empty();
        if (living instanceof Player p && CometClient.get().friends().isFriend(p)) {
            text.append(Component.literal(p.getGameProfile().getName()).withStyle(ChatFormatting.AQUA));
        } else {
            text.append(living.getDisplayName().copy());
        }
        if (health.get()) {
            float hp = living.getHealth() + living.getAbsorptionAmount();
            ChatFormatting c = hp > 15 ? ChatFormatting.GREEN : hp > 8 ? ChatFormatting.YELLOW : ChatFormatting.RED;
            text.append(Component.literal(" " + Math.round(hp)).withStyle(c));
        }
        if (ping.get() && living instanceof Player p && mc.getConnection() != null) {
            var info = mc.getConnection().getPlayerInfo(p.getUUID());
            if (info != null) text.append(Component.literal(" " + info.getLatency() + "ms").withStyle(ChatFormatting.GRAY));
        }
        if (distance.get()) {
            text.append(Component.literal(String.format(" %.1fm", mc.player.distanceTo(living))).withStyle(ChatFormatting.DARK_GRAY));
        }
        event.setContent(text);
    }
}
