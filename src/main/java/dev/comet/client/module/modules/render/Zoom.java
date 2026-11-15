package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.NumberSetting;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

public class Zoom extends Module {
    private final NumberSetting zoom = number("Zoom", "Zoom factor.", 4, 1.5, 50, 0.5);
    private final BoolSetting scroll = bool("Scroll", "Change the zoom with the scroll wheel.", true);
    private final BoolSetting cinematic = bool("Smooth Camera", "Use cinematic camera while zoomed.", true);

    private double scrollFactor = 1;
    private boolean prevSmooth;

    public Zoom() { super("Zoom", "Zooms in like a spyglass.", Category.RENDER); }

    @Override
    protected void onEnable() {
        scrollFactor = 1;
        prevSmooth = mc.options.smoothCamera;
        if (cinematic.get()) mc.options.smoothCamera = true;
    }

    @Override
    protected void onDisable() { mc.options.smoothCamera = prevSmooth; }

    @SubscribeEvent
    public void onFov(ViewportEvent.ComputeFov event) {
        event.setFOV(event.getFOV() / (zoom.get() * scrollFactor));
    }

    @SubscribeEvent
    public void onScroll(InputEvent.MouseScrollingEvent event) {
        if (!scroll.get() || mc.screen != null) return;
        scrollFactor = Math.max(0.2, Math.min(10, scrollFactor * (event.getScrollDeltaY() > 0 ? 1.2 : 1 / 1.2)));
        event.setCanceled(true);
    }
}
