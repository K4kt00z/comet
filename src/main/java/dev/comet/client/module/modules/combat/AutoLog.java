package dev.comet.client.module.modules.combat;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

public class AutoLog extends Module {
    private final NumberSetting health = number("Health", "Disconnect at or below this health.", 6, 1, 20, 1);
    private final BoolSetting onPlayer = bool("Player Nearby", "Disconnect when a non-friend player comes into render distance.", false);
    private final BoolSetting toggleOff = bool("Toggle Off", "Disable after disconnecting so you can rejoin.", true);

    public AutoLog() { super("Auto Log", "Disconnects you when you are in danger.", Category.COMBAT); }

    @Override
    public void onTick() {
        String reason = null;
        if (mc.player.getHealth() <= health.get()) reason = "Health was " + (int) mc.player.getHealth();
        if (reason == null && onPlayer.get()) {
            for (Player p : mc.level.players()) {
                if (p != mc.player && !dev.comet.client.CometClient.get().friends().isFriend(p)) {
                    reason = p.getGameProfile().getName() + " came into render distance";
                    break;
                }
            }
        }
        if (reason == null) return;
        if (toggleOff.get()) setEnabled(false);
        mc.getConnection().getConnection().disconnect(Component.literal("[Comet] Auto Log: " + reason));
    }
}
