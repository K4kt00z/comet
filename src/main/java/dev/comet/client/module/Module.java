package dev.comet.client.module;

import dev.comet.client.CometClient;
import dev.comet.client.setting.*;
import dev.comet.client.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base class for every toggleable feature.
 * <p>
 * Modules that declare {@code @SubscribeEvent} instance methods are automatically
 * registered on the NeoForge event bus while they are enabled and unregistered
 * again when they get disabled, so handlers never run for inactive modules.
 */
public abstract class Module {
    protected static final Minecraft mc = Minecraft.getInstance();

    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting<?>> settings = new ArrayList<>();
    private final boolean hasListeners;

    private boolean enabled;
    private int key = -1;
    private boolean visible = true;

    protected Module(String name, String description, Category category) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.hasListeners = detectListeners(getClass());
    }

    private static boolean detectListeners(Class<?> c) {
        for (Class<?> k = c; k != null && k != Module.class; k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.isAnnotationPresent(SubscribeEvent.class)) return true;
            }
        }
        return false;
    }

    // ---- settings helpers -------------------------------------------------

    protected <S extends Setting<?>> S add(S setting) {
        settings.add(setting);
        return setting;
    }

    protected BoolSetting bool(String name, String desc, boolean def) {
        return add(new BoolSetting(name, desc, def));
    }

    protected NumberSetting number(String name, String desc, double def, double min, double max, double step) {
        return add(new NumberSetting(name, desc, def, min, max, step));
    }

    protected <E extends Enum<E>> EnumSetting<E> mode(String name, String desc, E def) {
        return add(new EnumSetting<>(name, desc, def));
    }

    protected ColorSetting color(String name, String desc, int argb) {
        return add(new ColorSetting(name, desc, argb));
    }

    protected StringSetting string(String name, String desc, String def) {
        return add(new StringSetting(name, desc, def));
    }

    public List<Setting<?>> getSettings() { return Collections.unmodifiableList(settings); }

    public Setting<?> getSetting(String name) {
        for (Setting<?> s : settings) {
            if (s.getName().equalsIgnoreCase(name) || s.getName().replace(" ", "").equalsIgnoreCase(name)) return s;
        }
        return null;
    }

    // ---- lifecycle --------------------------------------------------------

    public final void toggle() { setEnabled(!enabled); }

    public final void setEnabled(boolean state) {
        if (state == enabled) return;
        enabled = state;
        if (state) {
            if (hasListeners) NeoForge.EVENT_BUS.register(this);
            onEnable();
        } else {
            if (hasListeners) NeoForge.EVENT_BUS.unregister(this);
            onDisable();
        }
        if (CometClient.get() != null && CometClient.get().isLoaded() && showToggleMessages()) {
            ChatUtil.toggleMessage(this);
        }
    }

    protected boolean showToggleMessages() { return true; }

    protected void onEnable() {}
    protected void onDisable() {}

    /** Called once per client tick while enabled and the player is in a world. */
    public void onTick() {}

    /** Extra text shown next to the name in the HUD module list. */
    public String getInfo() { return null; }

    // ---- getters ----------------------------------------------------------

    public String getName() { return name; }
    public String getDescription() { return description; }
    public Category getCategory() { return category; }
    public boolean isEnabled() { return enabled; }
    public int getKey() { return key; }
    public void setKey(int key) { this.key = key; }
    public boolean isVisible() { return visible; }
    public void setVisible(boolean visible) { this.visible = visible; }

    protected static boolean inGame() { return mc.player != null && mc.level != null; }
}
