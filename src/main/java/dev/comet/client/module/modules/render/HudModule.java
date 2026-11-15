package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.EnumSetting;

public class HudModule extends Module {
    public enum ColorMode { ACCENT, RAINBOW, CATEGORY }

    public final BoolSetting watermark = bool("Watermark", "Show the client name and version.", true);
    public final BoolSetting moduleList = bool("Module List", "Show enabled modules in the top right.", true);
    public final BoolSetting coords = bool("Coordinates", "Show your coordinates (and nether/overworld equivalents).", true);
    public final BoolSetting fps = bool("FPS", "Show frames per second.", true);
    public final BoolSetting ping = bool("Ping", "Show your latency.", true);
    public final BoolSetting speed = bool("Speed", "Show your horizontal speed.", true);
    public final BoolSetting tps = bool("Server TPS", "Show the estimated server ticks per second.", true);
    public final BoolSetting armor = bool("Armor", "Show your armor above the hotbar.", true);
    public final BoolSetting direction = bool("Direction", "Show the direction you are facing.", true);
    public final BoolSetting textShadow = bool("Shadow", "Draw text with a shadow.", true);
    public final EnumSetting<ColorMode> colorMode = mode("Color Mode", "Module list colouring.", ColorMode.RAINBOW);

    public HudModule() {
        super("HUD", "Shows client information on screen.", Category.RENDER);
        setVisible(false);
    }

    @Override protected boolean showToggleMessages() { return false; }
}
