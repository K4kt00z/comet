package dev.comet.client.module.modules.combat;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.InvUtil;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.Items;

public class AutoTotem extends Module {
    private final BoolSetting always = bool("Always", "Keep a totem in the offhand at all times.", true);
    private final NumberSetting health = number("Health", "Equip a totem below this much health when Always is off.", 10, 1, 36, 1)
            .visibleWhen(() -> !this.always.get());
    private final NumberSetting delay = number("Delay", "Ticks between swaps.", 1, 0, 20, 1);

    private int timer;

    public AutoTotem() { super("Auto Totem", "Moves totems of undying into your offhand.", Category.COMBAT); }

    @Override
    public void onTick() {
        if (timer-- > 0) return;
        if (mc.screen instanceof AbstractContainerScreen<?> && !(mc.screen instanceof InventoryScreen)) return;
        if (mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return;
        if (!always.get() && mc.player.getHealth() + mc.player.getAbsorptionAmount() > health.get()) return;

        int slot = InvUtil.find(Items.TOTEM_OF_UNDYING, false);
        if (slot == -1) return;
        InvUtil.swap(InvUtil.toMenuSlot(slot), 40);
        timer = delay.getInt();
    }

    @Override
    public String getInfo() {
        int count = 0;
        var inv = mc.player == null ? null : mc.player.getInventory();
        if (inv == null) return null;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) count += inv.getItem(i).getCount();
        }
        return String.valueOf(count);
    }
}
