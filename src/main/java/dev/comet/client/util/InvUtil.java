package dev.comet.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;

/**
 * Inventory helpers. "Inventory index" means {@code Inventory#items} index (0-8 hotbar, 9-35 main);
 * "menu slot" means the slot id in the player's {@code InventoryMenu}.
 */
public final class InvUtil {
    private InvUtil() {}

    public static final int OFFHAND_SLOT = 45;

    private static Minecraft mc() { return Minecraft.getInstance(); }

    public static int toMenuSlot(int invIndex) {
        return invIndex < 9 ? 36 + invIndex : invIndex;
    }

    /** Armor menu slot for an equipment slot index (0 = feet ... 3 = head). */
    public static int armorMenuSlot(int armorIndex) {
        return 8 - armorIndex;
    }

    public static int find(Predicate<ItemStack> filter, boolean hotbarOnly) {
        var inv = mc().player.getInventory();
        int end = hotbarOnly ? 9 : 36;
        for (int i = 0; i < end; i++) if (filter.test(inv.getItem(i))) return i;
        return -1;
    }

    public static int find(Item item, boolean hotbarOnly) {
        return find(s -> s.is(item), hotbarOnly);
    }

    public static void click(int menuSlot, int button, ClickType type) {
        var p = mc().player;
        mc().gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, menuSlot, button, type, p);
    }

    /** Swaps a menu slot with a hotbar index (number-key swap). Button 40 swaps with the offhand. */
    public static void swap(int menuSlot, int hotbarIndex) {
        click(menuSlot, hotbarIndex, ClickType.SWAP);
    }

    public static void move(int fromMenuSlot, int toMenuSlot) {
        click(fromMenuSlot, 0, ClickType.PICKUP);
        click(toMenuSlot, 0, ClickType.PICKUP);
        if (!mc().player.containerMenu.getCarried().isEmpty()) click(fromMenuSlot, 0, ClickType.PICKUP);
    }

    public static void selectHotbar(int index) {
        if (index < 0 || index > 8) return;
        mc().player.getInventory().selected = index;
    }
}
