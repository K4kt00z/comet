package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.ColorSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.util.RenderUtil;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayDeque;
import java.util.Deque;

public class Breadcrumbs extends Module {
    private final NumberSetting length = number("Length", "Number of points to keep.", 500, 50, 5000, 50);
    private final ColorSetting color = color("Color", "Trail colour.", 0xFF9B6BFF);

    private final Deque<Vec3> points = new ArrayDeque<>();

    public Breadcrumbs() { super("Breadcrumbs", "Leaves a trail behind you.", Category.RENDER); }

    @Override
    protected void onEnable() { points.clear(); }

    @Override
    public void onTick() {
        Vec3 pos = mc.player.position().add(0, 0.1, 0);
        if (points.isEmpty() || points.peekLast().distanceToSqr(pos) > 0.04) points.addLast(pos);
        while (points.size() > length.getInt()) points.removeFirst();
    }

    @SubscribeEvent
    public void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || points.size() < 2) return;
        RenderUtil.begin(event.getPoseStack());
        Vec3 prev = null;
        for (Vec3 p : points) {
            if (prev != null && prev.distanceToSqr(p) < 100) RenderUtil.line(prev, p, color.get());
            prev = p;
        }
        RenderUtil.end();
    }
}
