package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.CometClient;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.ColorSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.RenderUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public class ESP extends Module {
    public enum Mode { BOX, FILLED, GLOW }

    private final EnumSetting<Mode> mode = mode("Mode", "How entities are highlighted.", Mode.BOX);
    private final BoolSetting players = bool("Players", "Highlight players.", true);
    private final BoolSetting hostiles = bool("Hostiles", "Highlight hostile mobs.", true);
    private final BoolSetting passives = bool("Passives", "Highlight passive mobs.", false);
    private final BoolSetting items = bool("Items", "Highlight dropped items.", false);
    private final NumberSetting range = number("Range", "Maximum distance.", 128, 16, 512, 16);
    private final ColorSetting playerColor = color("Player Color", "Colour for players.", 0xFFFF4040);
    private final ColorSetting friendColor = color("Friend Color", "Colour for friends.", 0xFF40FFFF);
    private final ColorSetting hostileColor = color("Hostile Color", "Colour for hostile mobs.", 0xFFFF9020);
    private final ColorSetting passiveColor = color("Passive Color", "Colour for passive mobs.", 0xFF40FF40);
    private final ColorSetting itemColor = color("Item Color", "Colour for items.", 0xFFFFFF40);

    public ESP() { super("ESP", "Highlights entities through walls.", Category.RENDER); }

    public boolean shouldShow(Entity e) {
        if (e == mc.player || e == mc.getCameraEntity() || mc.player == null) return false;
        if (mc.player.distanceTo(e) > range.get()) return false;
        if (e instanceof Player) return players.get();
        if (e instanceof ItemEntity) return items.get();
        if (e instanceof Enemy) return hostiles.get();
        if (e instanceof net.minecraft.world.entity.LivingEntity) return passives.get();
        return false;
    }

    public int colorFor(Entity e) {
        if (e instanceof Player p) return CometClient.get().friends().isFriend(p) ? friendColor.get() : playerColor.get();
        if (e instanceof ItemEntity) return itemColor.get();
        if (e instanceof Enemy) return hostileColor.get();
        return passiveColor.get();
    }

    /** Used by the Minecraft mixin for glow mode. */
    public boolean shouldGlow(Entity e) {
        return isEnabled() && mode.is(Mode.GLOW) && shouldShow(e);
    }

    @SubscribeEvent
    public void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || mode.is(Mode.GLOW) || mc.level == null) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        boolean filled = mode.is(Mode.FILLED);
        if (filled) RenderUtil.beginFilled(event.getPoseStack());
        else RenderUtil.begin(event.getPoseStack());
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!shouldShow(e)) continue;
            Vec3 lerp = e.getPosition(pt).subtract(e.position());
            AABB box = e.getBoundingBox().move(lerp);
            int c = colorFor(e);
            if (filled) RenderUtil.boxFilled(box, RenderUtil.withAlpha(c, 70));
            else RenderUtil.boxOutline(box, c);
        }
        if (filled) RenderUtil.endFilled();
        else RenderUtil.end();
    }

    @Override public String getInfo() { return mode.displayValue(); }
}
