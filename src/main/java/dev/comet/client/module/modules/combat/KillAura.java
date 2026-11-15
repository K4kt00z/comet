package dev.comet.client.module.modules.combat;

import dev.comet.client.CometClient;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.PlayerUtil;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.SwordItem;

public class KillAura extends Module {
    public enum Rotation { NONE, PACKET, CLIENT }

    private final NumberSetting range = number("Range", "Attack range in blocks.", 4.0, 1, 6, 0.1);
    private final BoolSetting players = bool("Players", "Attack players.", true);
    private final BoolSetting hostiles = bool("Hostiles", "Attack hostile mobs.", true);
    private final BoolSetting passives = bool("Passives", "Attack animals and villagers.", false);
    private final EnumSetting<TargetUtil.Priority> priority = mode("Priority", "How to choose a target.", TargetUtil.Priority.DISTANCE);
    private final EnumSetting<Rotation> rotate = mode("Rotate", "Face the target before attacking.", Rotation.PACKET);
    private final BoolSetting cooldown = bool("Smart Delay", "Wait for the attack cooldown to recharge.", true);
    private final NumberSetting cps = number("CPS", "Attacks per second when Smart Delay is off.", 10, 1, 20, 1)
            .visibleWhen(() -> !this.cooldown.get());
    private final BoolSetting weaponOnly = bool("Weapon Only", "Only attack while holding a sword or axe.", false);
    private final BoolSetting throughWalls = bool("Through Walls", "Attack targets you cannot see.", false);

    private LivingEntity target;
    private int ticks;

    public KillAura() { super("Kill Aura", "Automatically attacks entities around you.", Category.COMBAT); }

    @Override
    protected void onDisable() { target = null; }

    @Override
    public void onTick() {
        ticks++;
        target = TargetUtil.find(players.get(), hostiles.get(), passives.get(), range.get(), priority.get());
        if (target == null) return;
        if (!throughWalls.get() && !mc.player.hasLineOfSight(target)) return;
        if (weaponOnly.get() && !(mc.player.getMainHandItem().getItem() instanceof SwordItem
                || mc.player.getMainHandItem().getItem() instanceof AxeItem)) return;
        if (mc.player.isUsingItem()) return;

        if (cooldown.get()) {
            if (mc.player.getAttackStrengthScale(0.5f) < 1f) return;
        } else if (ticks < 20 / cps.get()) return;

        float[] rot = PlayerUtil.rotationsTo(target);
        switch (rotate.get()) {
            case PACKET -> mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(rot[0], rot[1], mc.player.onGround()));
            case CLIENT -> { mc.player.setYRot(rot[0]); mc.player.setXRot(rot[1]); }
            default -> {}
        }

        Criticals crits = CometClient.get().modules().get(Criticals.class);
        if (crits.isEnabled()) crits.doCritical();
        mc.gameMode.attack(mc.player, target);
        mc.player.swing(InteractionHand.MAIN_HAND);
        ticks = 0;
    }

    public LivingEntity getTarget() { return target; }

    @Override
    public String getInfo() { return target == null ? null : target.getName().getString(); }
}
