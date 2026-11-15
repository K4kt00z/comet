package dev.comet.client.module.modules.combat;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.InvUtil;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

public class AutoArmor extends Module {
    private final NumberSetting delay = number("Delay", "Ticks between equipping pieces.", 2, 0, 20, 1);
    private final BoolSetting keepElytra = bool("Keep Elytra", "Don't replace an equipped elytra with a chestplate.", true);
    private final BoolSetting ignoreBinding = bool("Avoid Binding", "Never equip armor with Curse of Binding.", true);

    private int timer;

    public AutoArmor() { super("Auto Armor", "Equips the best armor in your inventory.", Category.COMBAT); }

    private float score(ItemStack stack, EquipmentSlot slot) {
        if (stack.isEmpty()) return -1;
        if (stack.getItem() instanceof ElytraItem) return slot == EquipmentSlot.CHEST && keepElytra.get() ? 1000 : -1;
        if (!(stack.getItem() instanceof ArmorItem armor) || armor.getEquipmentSlot() != slot) return -1;
        if (ignoreBinding.get() && mc.level != null) {
            var binding = mc.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getHolderOrThrow(Enchantments.BINDING_CURSE);
            if (EnchantmentHelper.getItemEnchantmentLevel(binding, stack) > 0) return -1;
        }
        float s = armor.getDefense() * 10 + armor.getToughness() * 4;
        if (mc.level != null) {
            var prot = mc.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getHolderOrThrow(Enchantments.PROTECTION);
            s += EnchantmentHelper.getItemEnchantmentLevel(prot, stack) * 3;
        }
        return s;
    }

    @Override
    public void onTick() {
        if (timer-- > 0) return;
        if (mc.screen instanceof AbstractContainerScreen<?> && !(mc.screen instanceof InventoryScreen)) return;
        var inv = mc.player.getInventory();
        EquipmentSlot[] slots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
        for (int a = 0; a < 4; a++) {
            EquipmentSlot slot = slots[a];
            ItemStack current = mc.player.getItemBySlot(slot);
            float best = score(current, slot);
            int bestIdx = -1;
            for (int i = 0; i < 36; i++) {
                float s = score(inv.getItem(i), slot);
                if (s > best) { best = s; bestIdx = i; }
            }
            if (bestIdx != -1) {
                // Shift-clicking leaves the old piece in place, so pick up/put down manually.
                InvUtil.move(InvUtil.toMenuSlot(bestIdx), InvUtil.armorMenuSlot(a));
                timer = delay.getInt();
                return;
            }
        }
    }
}
