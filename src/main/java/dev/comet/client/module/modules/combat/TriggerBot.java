package dev.comet.client.module.modules.combat;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public class TriggerBot extends Module {
    private final BoolSetting players = bool("Players", "Attack players.", true);
    private final BoolSetting hostiles = bool("Hostiles", "Attack hostile mobs.", true);
    private final BoolSetting passives = bool("Passives", "Attack animals.", false);

    public TriggerBot() { super("Trigger Bot", "Attacks the entity under your crosshair when your weapon is charged.", Category.COMBAT); }

    @Override
    public void onTick() {
        if (mc.screen != null || mc.player.getAttackStrengthScale(0.5f) < 1f) return;
        HitResult hit = mc.hitResult;
        if (hit == null || hit.getType() != HitResult.Type.ENTITY) return;
        var entity = ((EntityHitResult) hit).getEntity();
        if (!TargetUtil.isValid(entity, players.get(), hostiles.get(), passives.get(), 8)) return;
        mc.gameMode.attack(mc.player, entity);
        mc.player.swing(InteractionHand.MAIN_HAND);
    }
}
