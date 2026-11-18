package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.ChatUtil;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Shift-click a trade in a villager's menu to repeat it until the villager is out of
 * stock, you can't pay any more, or your inventory is full. Each round re-selects the
 * trade exactly like the vanilla button (refilling the payment slots from your
 * inventory) and then shift-clicks the result slot, which trades as many times as the
 * payment slots allow.
 */
public class AutoTrade extends Module {
    private static final int RESULT_SLOT = 2;

    private final NumberSetting delay = number("Delay", "Ticks between actions.", 1, 0, 10, 1);

    private int trade = -1;
    private int timer;
    private int trades;
    /** Uses of the offer before the last take, to notice when nothing was traded. */
    private int usesBeforeTake = -1;

    public AutoTrade() { super("Auto Trade", "Shift-click a villager trade to repeat it as many times as possible.", Category.PLAYER); }

    @Override
    protected void onDisable() { stop(null); }

    @Override
    public void onTick() {
        if (trade < 0) return;
        if (!(mc.screen instanceof MerchantScreen) || !(mc.player.containerMenu instanceof MerchantMenu menu)) {
            stop(null);
            return;
        }
        if (timer-- > 0) return;
        timer = delay.getInt();

        if (trade >= menu.getOffers().size()) { stop(null); return; }
        MerchantOffer offer = menu.getOffers().get(trade);

        // The previous take traded nothing: the result had nowhere to go.
        if (usesBeforeTake >= 0 && offer.getUses() == usesBeforeTake) { stop("your inventory is full"); return; }
        usesBeforeTake = -1;

        if (offer.isOutOfStock()) { stop("the villager is out of stock"); return; }

        if (menu.getSlot(RESULT_SLOT).hasItem()) {
            usesBeforeTake = offer.getUses();
            mc.gameMode.handleInventoryMouseClick(menu.containerId, RESULT_SLOT, 0, ClickType.QUICK_MOVE, mc.player);
            trades += offer.getUses() - usesBeforeTake;
            return;
        }

        // Result is empty: refill the payment slots the same way the trade button does.
        menu.setSelectionHint(trade);
        menu.tryMoveItems(trade);
        mc.getConnection().send(new ServerboundSelectTradePacket(trade));
        if (!menu.getSlot(RESULT_SLOT).hasItem()) stop("you don't have enough items");
    }

    @SubscribeEvent
    public void onClick(ScreenEvent.MouseButtonPressed.Post event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_LEFT || !Screen.hasShiftDown()) return;
        if (!(event.getScreen() instanceof MerchantScreen screen)) return;
        // The only buttons on the merchant screen are the trade offers; vanilla has
        // already selected the clicked one by the time this Post event fires.
        var clicked = screen.getChildAt(event.getMouseX(), event.getMouseY()).orElse(null);
        if (!(clicked instanceof Button)) return;
        trade = screen.shopItem;
        trades = 0;
        timer = 0;
        usesBeforeTake = -1;
    }

    private void stop(String reason) {
        if (trade >= 0 && reason != null) ChatUtil.info("Auto Trade stopped after %d trade%s: %s.", trades, trades == 1 ? "" : "s", reason);
        trade = -1;
        usesBeforeTake = -1;
    }

    @Override public String getInfo() { return trade >= 0 ? String.valueOf(trades) : null; }
}
