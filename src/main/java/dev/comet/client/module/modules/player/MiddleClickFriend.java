package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.CometClient;
import dev.comet.client.util.ChatUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent;

public class MiddleClickFriend extends Module {
    public MiddleClickFriend() { super("Middle Click Friend", "Middle click a player to add or remove them as a friend.", Category.PLAYER); }

    @SubscribeEvent
    public void onPick(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isPickBlock()) return;
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player p) {
            String name = p.getGameProfile().getName();
            var friends = CometClient.get().friends();
            if (friends.isFriend(name)) { friends.remove(name); ChatUtil.info("Removed %s from friends.", name); }
            else { friends.add(name); ChatUtil.info("Added %s to friends.", name); }
            event.setCanceled(true);
        }
    }

    @Override protected boolean showToggleMessages() { return false; }
}
