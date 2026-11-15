package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.gui.ClickGuiScreen;
import dev.comet.client.setting.ColorSetting;

public class ClickGuiModule extends Module {
    public static ClickGuiModule INSTANCE;

    public final ColorSetting accent = color("Accent", "Accent colour of the GUI.", 0xFF9B6BFF);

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
