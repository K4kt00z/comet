package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.util.InvUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public class AutoTool extends Module {
    private final BoolSetting switchBack = bool("Switch Back", "Return to your previous slot when you stop mining.", true);
    private final BoolSetting antiBreak = bool("Anti Break", "Avoid tools that are about to break.", true);

    private int previous = -1;

    public AutoTool() { super("Auto Tool", "Switches to the best tool when you mine a block.", Category.PLAYER); }

    @SubscribeEvent
    public void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() != mc.player) return;
        BlockState state = mc.level.getBlockState(event.getPos());
        int best = -1;
        float bestSpeed = mc.player.getInventory().getItem(mc.player.getInventory().selected).getDestroySpeed(state);
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (antiBreak.get() && s.isDamageableItem() && s.getMaxDamage() - s.getDamageValue() < 5) continue;
            float speed = s.getDestroySpeed(state);
            if (speed > bestSpeed) { bestSpeed = speed; best = i; }
        }
        if (best != -1 && best != mc.player.getInventory().selected) {
            if (previous == -1) previous = mc.player.getInventory().selected;
            InvUtil.selectHotbar(best);
        }
    }

    @Override
    public void onTick() {
        if (switchBack.get() && previous != -1 && !mc.options.keyAttack.isDown()) {
            InvUtil.selectHotbar(previous);
            previous = -1;
        }
    }
}
