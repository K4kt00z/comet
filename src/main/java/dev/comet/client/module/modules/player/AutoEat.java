package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.InvUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AutoEat extends Module {
    private final NumberSetting hunger = number("Hunger", "Eat when your food level is at or below this.", 14, 1, 19, 1);

    private boolean eating;
    private int previous = -1;

    public AutoEat() { super("Auto Eat", "Eats food from your hotbar when you are hungry.", Category.PLAYER); }

    private static boolean isGoodFood(ItemStack s) {
        if (!s.has(DataComponents.FOOD)) return false;
        return !s.is(Items.ROTTEN_FLESH) && !s.is(Items.SPIDER_EYE) && !s.is(Items.POISONOUS_POTATO)
                && !s.is(Items.PUFFERFISH) && !s.is(Items.CHORUS_FRUIT) && !s.is(Items.SUSPICIOUS_STEW);
    }

    @Override
    public void onTick() {
        var p = mc.player;
        if (eating) {
            if (!isGoodFood(p.getMainHandItem()) || p.getFoodData().getFoodLevel() >= 20) { stop(); return; }
            mc.options.keyUse.setDown(true);
            if (!p.isUsingItem()) mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
            return;
        }
        if (p.getFoodData().getFoodLevel() > hunger.getInt() || mc.screen != null) return;
        int slot = InvUtil.find(AutoEat::isGoodFood, true);
        if (slot == -1) return;
        previous = p.getInventory().selected;
        InvUtil.selectHotbar(slot);
        eating = true;
    }

    private void stop() {
        mc.options.keyUse.setDown(false);
        if (previous != -1) InvUtil.selectHotbar(previous);
        previous = -1;
        eating = false;
    }

    @Override
    protected void onDisable() { if (eating) stop(); }
}
