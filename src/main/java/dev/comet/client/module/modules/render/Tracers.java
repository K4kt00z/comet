package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.CometClient;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.util.RenderUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public class Tracers extends Module {
    private final BoolSetting distanceColor = bool("Distance Color", "Colour lines from red (close) to green (far).", false);

    public Tracers() { super("Tracers", "Draws lines to entities. Uses the ESP module's filters and colours.", Category.RENDER); }

    @SubscribeEvent
    public void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || mc.level == null) return;
        ESP esp = CometClient.get().modules().get(ESP.class);
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        var camera = event.getCamera();
        // Start slightly in front of the camera so the line origin sits at the crosshair.
        Vec3 start = camera.getPosition().add(new Vec3(camera.getLookVector()).scale(0.5));
        RenderUtil.begin(event.getPoseStack());
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!esp.shouldShow(e)) continue;
            Vec3 target = e.getPosition(pt).add(0, e.getBbHeight() / 2, 0);
            int color = esp.colorFor(e);
            if (distanceColor.get()) {
                float f = (float) Math.min(1, mc.player.distanceTo(e) / 60.0);
                color = 0xFF000000 | ((int) ((1 - f) * 255) << 16) | ((int) (f * 255) << 8);
            }
            RenderUtil.line(start, target, color);
        }
        RenderUtil.end();
    }
}
