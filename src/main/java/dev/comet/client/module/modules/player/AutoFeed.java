package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.InvUtil;
import dev.comet.client.util.PlayerUtil;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Automatically feeds nearby animals with matching food from your hands or hotbar.
 */
public class AutoFeed extends Module {
    public enum Rotation { NONE, PACKET, CLIENT }

    private final NumberSetting range = number("Range", "Maximum distance to feed animals.", 4.5, 1.0, 6.0, 0.5);
    private final NumberSetting delay = number("Delay", "Ticks between feeding actions.", 4, 1, 20, 1);
    private final EnumSetting<Rotation> rotate = mode("Rotate", "Face the animal before feeding.", Rotation.PACKET);
    private final BoolSetting autoSwitch = bool("Auto Switch", "Switch to matching food in your hotbar.", true);
    private final BoolSetting babies = bool("Feed Babies", "Also feed baby animals to help them grow.", false);

    private final Map<Integer, Long> fedCooldown = new HashMap<>();
    private int ticks;
    private int previousSlot = -1;

    public AutoFeed() { super("Auto Feed", "Automatically feeds nearby animals.", Category.PLAYER); }

    @Override
    protected void onEnable() {
        fedCooldown.clear();
        ticks = 0;
        previousSlot = -1;
    }

    @Override
    protected void onDisable() {
        if (mc.player != null && previousSlot != -1) {
            InvUtil.selectHotbar(previousSlot);
        }
        previousSlot = -1;
        fedCooldown.clear();
    }

    @Override
    public void onTick() {
        if (mc.screen != null || mc.gameMode == null || mc.getConnection() == null) return;
        if (ticks > 0) {
            ticks--;
            return;
        }

        long now = mc.level.getGameTime();
        fedCooldown.entrySet().removeIf(e -> e.getValue() <= now);

        double maxDistSq = range.get() * range.get();
        Animal best = null;
        InteractionHand bestHand = null;
        int bestSlot = -1;
        double bestDistSq = maxDistSq;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Animal animal) || !animal.isAlive()) continue;
            if (animal.isBaby() && !babies.get()) continue;
            if (!animal.isBaby() && animal.getAge() != 0) continue;
            if (fedCooldown.containsKey(animal.getId())) continue;

            double dSq = mc.player.distanceToSqr(animal);
            if (dSq > bestDistSq) continue;

            InteractionHand hand = matchingHand(animal);
            int slot = -1;
            if (hand == null && autoSwitch.get()) {
                slot = InvUtil.find(stack -> !stack.isEmpty() && animal.isFood(stack), true);
                if (slot != -1) hand = InteractionHand.MAIN_HAND;
            }
            if (hand == null) continue;

            best = animal;
            bestHand = hand;
            bestSlot = slot;
            bestDistSq = dSq;
        }

        if (best == null) {
            if (previousSlot != -1) {
                InvUtil.selectHotbar(previousSlot);
                previousSlot = -1;
            }
            return;
        }

        if (bestSlot != -1 && mc.player.getInventory().selected != bestSlot) {
            if (previousSlot == -1) previousSlot = mc.player.getInventory().selected;
            InvUtil.selectHotbar(bestSlot);
        }

        float[] rot = PlayerUtil.rotationsTo(best);
        switch (rotate.get()) {
            case PACKET -> mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(rot[0], rot[1], mc.player.onGround()));
            case CLIENT -> {
                mc.player.setYRot(rot[0]);
                mc.player.setXRot(rot[1]);
            }
            default -> {}
        }

        mc.gameMode.interact(mc.player, best, bestHand);
        mc.player.swing(bestHand);
        fedCooldown.put(best.getId(), now + (best.isBaby() ? 20L : 600L));
        ticks = delay.getInt();
    }

    private InteractionHand matchingHand(Animal animal) {
        ItemStack main = mc.player.getMainHandItem();
        if (!main.isEmpty() && animal.isFood(main)) return InteractionHand.MAIN_HAND;
        ItemStack off = mc.player.getOffhandItem();
        if (!off.isEmpty() && animal.isFood(off)) return InteractionHand.OFF_HAND;
        return null;
    }
}
