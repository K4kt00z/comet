package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

public class NoRender extends Module {
    public static NoRender INSTANCE;

    public final BoolSetting hurtCam = bool("Hurt Cam", "Disable the screen shake when you take damage.", true);
    private final BoolSetting fire = bool("Fire Overlay", "Hide the fire overlay.", true);
    private final BoolSetting water = bool("Water Overlay", "Hide the underwater overlay.", true);
    private final BoolSetting inWall = bool("In Wall", "Hide the overlay when your head is inside a block.", true);
    private final BoolSetting pumpkin = bool("Pumpkin", "Hide the carved pumpkin and powder snow overlays.", true);
    private final BoolSetting fog = bool("Fog", "Push fog far away.", false);
    private final BoolSetting bossBar = bool("Boss Bar", "Hide boss bars.", false);
    private final BoolSetting portal = bool("Portal", "Hide the nether portal overlay.", true);

    public NoRender() {
        super("No Render", "Disables annoying visual effects.", Category.RENDER);
        INSTANCE = this;
    }

    @SubscribeEvent
    public void onOverlay(RenderBlockScreenEffectEvent event) {
        switch (event.getOverlayType()) {
            case FIRE -> { if (fire.get()) event.setCanceled(true); }
            case WATER -> { if (water.get()) event.setCanceled(true); }
            case BLOCK -> { if (inWall.get()) event.setCanceled(true); }
        }
    }

    @SubscribeEvent
    public void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        var name = event.getName();
        if (pumpkin.get() && name.equals(VanillaGuiLayers.CAMERA_OVERLAYS)) event.setCanceled(true);
        if (bossBar.get() && name.equals(VanillaGuiLayers.BOSS_OVERLAY)) event.setCanceled(true);
        if (portal.get() && name.equals(VanillaGuiLayers.CAMERA_OVERLAYS)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onFog(ViewportEvent.RenderFog event) {
        if (!fog.get()) return;
        event.setNearPlaneDistance(event.getFarPlaneDistance() * 4);
        event.setFarPlaneDistance(event.getFarPlaneDistance() * 5);
        event.setCanceled(true);
    }
}
