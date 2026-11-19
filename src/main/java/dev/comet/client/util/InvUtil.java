package dev.comet.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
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

    /**
     * Vanilla mining progress per tick for {@code state} with {@code stack}, ignoring
     * enchantments and effects. {@code hardness} is {@code BlockState#getDestroySpeed}.
     */
    public static float breakProgress(ItemStack stack, BlockState state, float hardness) {
        if (hardness <= 0) return 1f;
        boolean correct = !state.requiresCorrectToolForDrops() || stack.isCorrectToolForDrops(state);
        return stack.getDestroySpeed(state) / hardness / (correct ? 30f : 100f);
    }

    /** Hotbar index of the item that mines {@code state} fastest. */
    public static int bestTool(BlockState state, float hardness) {
        var inv = mc().player.getInventory();
        int best = inv.selected;
        float bestProgress = breakProgress(inv.getItem(best), state, hardness);
        for (int i = 0; i < 9; i++) {
            float p = breakProgress(inv.getItem(i), state, hardness);
            if (p > bestProgress) { bestProgress = p; best = i; }
        }
        return best;
    }

    /** Parses a comma-separated list of item ids ({@code "dirt, minecraft:cobblestone"}), skipping unknown ones. */
    public static Set<Item> parseItems(String csv) {
        Set<Item> items = new HashSet<>();
        for (String id : csv.toLowerCase(Locale.ROOT).split(",")) {
            ResourceLocation key = ResourceLocation.tryParse(id.trim());
            if (key != null && !id.isBlank()) BuiltInRegistries.ITEM.getOptional(key).ifPresent(items::add);
        }
        return items;
    }

    // ---- open container menus ----------------------------------------------

    public static void click(AbstractContainerMenu menu, int slot, int button, ClickType type) {
        mc().gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, mc().player);
    }

    /** Shift-clicks a slot of an open menu. */
    public static void quickMove(AbstractContainerMenu menu, Slot slot) {
        click(menu, slot.index, 0, ClickType.QUICK_MOVE);
    }

    /** Is this menu slot part of the player's own inventory (rather than the container's)? */
    public static boolean isPlayerSlot(Slot slot) {
        return slot.container == mc().player.getInventory();
    }

    /** Number of items of the given types in the main inventory and hotbar. */
    public static int count(Set<Item> items) {
        var inv = mc().player.getInventory();
        int n = 0;
        for (int i = 0; i < 36; i++) if (items.contains(inv.getItem(i).getItem())) n += inv.getItem(i).getCount();
        return n;
    }

    /** Empty slots in the main inventory and hotbar. */
    public static int freeSlots() {
        var inv = mc().player.getInventory();
        int n = 0;
        for (int i = 0; i < 36; i++) if (inv.getItem(i).isEmpty()) n++;
        return n;
    }
}
