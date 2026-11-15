package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.event.PacketEvent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.FishingRodItem;
import net.neoforged.bus.api.SubscribeEvent;

public class AutoFish extends Module {
    private int recastIn = -1;
    private int reelIn = -1;

    public AutoFish() { super("Auto Fish", "Reels in and recasts your fishing rod automatically.", Category.PLAYER); }

    @SubscribeEvent
    public void onPacket(PacketEvent.Receive event) {
        if (!(event.getPacket() instanceof ClientboundSoundPacket sound)) return;
        if (!sound.getSound().value().equals(SoundEvents.FISHING_BOBBER_SPLASH)) return;
        var hook = mc.player == null ? null : mc.player.fishing;
        if (hook == null || hook.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) > 4) return;
        reelIn = 2; // handled on the client thread in onTick
    }

    @Override
    public void onTick() {
        if (!(mc.player.getMainHandItem().getItem() instanceof FishingRodItem)) return;
        if (reelIn > 0 && --reelIn == 0) {
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            recastIn = 15;
        }
        if (recastIn > 0 && --recastIn == 0 && mc.player.fishing == null) {
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        }
    }
}
