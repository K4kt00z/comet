package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.gui.ClickGuiScreen;
import dev.comet.client.setting.ColorSetting;
import dev.comet.client.setting.NumberSetting;

public class ClickGuiModule extends Module {
    public static ClickGuiModule INSTANCE;

    public final ColorSetting accent = color("Accent", "Accent colour of the GUI.", 0xFF9B6BFF);
    public final NumberSetting scale = number("Scale", "Size of the GUI, independent of Minecraft's GUI scale. 0 picks the largest size that fits.", 0, 0, 6, 0.25);

    public ClickGuiModule() {
        super("Click GUI", "Opens the click GUI. Bound to right shift by default.", Category.RENDER);
        INSTANCE = this;
        setVisible(false);
    }

    @Override
    protected void onEnable() {
        mc.setScreen(new ClickGuiScreen());
        setEnabled(false);
    }

    @Override protected boolean showToggleMessages() { return false; }
}
