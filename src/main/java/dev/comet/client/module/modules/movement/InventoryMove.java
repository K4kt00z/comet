package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;

public class InventoryMove extends Module {
    public InventoryMove() { super("Inventory Move", "Lets you move while a GUI is open.", Category.MOVEMENT); }

    @Override
    public void onTick() {
        var s = mc.screen;
        if (s == null || s instanceof ChatScreen || s instanceof AbstractSignEditScreen || s instanceof AnvilScreen
                || s instanceof BookEditScreen || s instanceof dev.comet.client.gui.ClickGuiScreen cg && cg.isTyping()) return;
        if (s instanceof CreativeModeInventoryScreen c && c.isInventoryOpen() == false) return;
        long window = mc.getWindow().getWindow();
        for (KeyMapping k : new KeyMapping[]{mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft,
                mc.options.keyRight, mc.options.keyJump, mc.options.keySprint}) {
            k.setDown(InputConstants.isKeyDown(window, k.getKey().getValue()));
        }
    }
}
