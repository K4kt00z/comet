package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies potion effects on the client only. Effects the server really gave you are
 * never overridden or removed; only instances this module added are cleaned up.
 */
public class PotionSpoof extends Module {
    private static final int DURATION = 600;
    private static final int REFRESH_BELOW = 300;
    private static final List<Holder<MobEffect>> VISUAL_DEBUFFS = List.of(
            MobEffects.BLINDNESS, MobEffects.DARKNESS, MobEffects.CONFUSION);

    private final NumberSetting haste = number("Haste", "Haste level, 0 to disable.", 2, 0, 5, 1);
    private final NumberSetting speed = number("Speed", "Speed level, 0 to disable.", 0, 0, 5, 1);
    private final NumberSetting jumpBoost = number("Jump Boost", "Jump Boost level, 0 to disable.", 0, 0, 5, 1);
    private final NumberSetting nightVision = number("Night Vision", "Night Vision, 0 to disable.", 0, 0, 1, 1);
    private final NumberSetting slowFalling = number("Slow Falling", "Slow Falling, 0 to disable.", 0, 0, 1, 1);
    private final NumberSetting dolphinsGrace = number("Dolphins Grace", "Dolphin's Grace, 0 to disable.", 0, 0, 1, 1);
    private final NumberSetting waterBreathing = number("Water Breathing", "Water Breathing, 0 to disable.", 0, 0, 1, 1);
    private final NumberSetting conduitPower = number("Conduit Power", "Conduit Power, 0 to disable.", 0, 0, 1, 1);
    private final BoolSetting clearDebuffs = bool("Clear Visual Debuffs", "Hide Blindness, Darkness and Nausea on your screen.", false);

    private final Map<NumberSetting, Holder<MobEffect>> effects = new LinkedHashMap<>();
    /** Instances this module added, so they can be told apart from real effects. */
    private final Map<Holder<MobEffect>, MobEffectInstance> applied = new HashMap<>();
    private LocalPlayer trackedPlayer;

    public PotionSpoof() {
        super("Potion Spoof", "Gives you potion effects on your client only.", Category.PLAYER);
        effects.put(haste, MobEffects.DIG_SPEED);
        effects.put(speed, MobEffects.MOVEMENT_SPEED);
        effects.put(jumpBoost, MobEffects.JUMP);
        effects.put(nightVision, MobEffects.NIGHT_VISION);
        effects.put(slowFalling, MobEffects.SLOW_FALLING);
        effects.put(dolphinsGrace, MobEffects.DOLPHINS_GRACE);
        effects.put(waterBreathing, MobEffects.WATER_BREATHING);
        effects.put(conduitPower, MobEffects.CONDUIT_POWER);
    }

    @Override
    protected void onDisable() {
        if (mc.player != null && mc.player == trackedPlayer) {
            applied.forEach((effect, ours) -> {
                if (mc.player.getEffect(effect) == ours) mc.player.removeEffect(effect);
            });
        }
        applied.clear();
        trackedPlayer = null;
    }

    @Override
    public void onTick() {
        LocalPlayer p = mc.player;
        if (p != trackedPlayer) { // new world or respawn: old instances belong to another player object
            applied.clear();
            trackedPlayer = p;
        }

        effects.forEach((setting, effect) -> {
            int level = setting.getInt();
            MobEffectInstance current = p.getEffect(effect);
            MobEffectInstance ours = applied.get(effect);

            if (level == 0) {
                if (ours != null && current == ours) p.removeEffect(effect);
                applied.remove(effect);
                return;
            }
            if (current != null && current != ours) { // a real effect: leave it alone
                applied.remove(effect);
                return;
            }
            if (current == null || current.getAmplifier() != level - 1 || current.getDuration() < REFRESH_BELOW) {
                MobEffectInstance instance = new MobEffectInstance(effect, DURATION, level - 1, false, false, false);
                p.forceAddEffect(instance, null);
                applied.put(effect, instance);
            }
        });

        if (clearDebuffs.get()) {
            for (Holder<MobEffect> debuff : VISUAL_DEBUFFS) {
                if (p.hasEffect(debuff)) p.removeEffect(debuff);
            }
        }
    }

    @Override public String getInfo() { return String.valueOf(applied.size()); }
}
