package dev.comet.client.module.modules.misc;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.StringSetting;

/**
 * Replaces your username with an alias in all text drawn on your screen (chat, tab
 * list, nametags, scoreboard). Display only: nothing you send to the server changes.
 */
public class NameSpoof extends Module {
    public static NameSpoof INSTANCE;

    private final StringSetting alias = string("Name", "The name shown instead of yours.", "Player");

    public NameSpoof() {
        super("Name Spoof", "Shows a different name instead of yours on your screen.", Category.MISC);
        INSTANCE = this;
    }

    /** Called by the StringDecomposer mixin for every piece of text before it is drawn or measured. */
    public String apply(String text) {
        // Only touch client rendering, never the integrated server's text handling.
        if (text == null || text.isEmpty() || !RenderSystem.isOnRenderThread()) return text;
        String name = mc.getUser().getName();
        String replacement = alias.get();
        if (name.isEmpty() || replacement.isEmpty() || name.equals(replacement) || !text.contains(name)) return text;
        return text.replace(name, replacement);
    }

    @Override protected boolean showToggleMessages() { return false; }
}
