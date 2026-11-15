package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;

public class ChestStealer extends Module {
    private final NumberSetting delay = number("Delay", "Ticks between taking stacks.", 1, 0, 10, 1);
    private final BoolSetting autoClose = bool("Auto Close", "Close the container once it is empty.", true);

    private int timer;

    public ChestStealer() { super("Chest Stealer", "Takes all items out of opened chests.", Category.PLAYER); }

    @Override
    public void onTick() {
        if (!(mc.screen instanceof ContainerScreen || mc.screen instanceof ShulkerBoxScreen)) return;
        if (timer-- > 0) return;
        AbstractContainerMenu menu = mc.player.containerMenu;
        int containerSlots = menu.slots.size() - 36;
        for (int i = 0; i < containerSlots; i++) {
            if (menu.getSlot(i).hasItem()) {
                mc.gameMode.handleInventoryMouseClick(menu.containerId, i, 0, ClickType.QUICK_MOVE, mc.player);
                timer = delay.getInt();
                if (timer > 0) return;
            }
        }
        boolean empty = true;
        for (int i = 0; i < containerSlots; i++) if (menu.getSlot(i).hasItem()) { empty = false; break; }
        if (empty && autoClose.get()) mc.player.closeContainer();
    }
}
