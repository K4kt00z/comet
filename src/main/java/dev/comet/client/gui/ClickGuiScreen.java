package dev.comet.client.gui;

import com.google.gson.JsonObject;
import dev.comet.client.CometClient;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.module.modules.render.ClickGuiModule;
import dev.comet.client.setting.*;
import dev.comet.client.util.KeyUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.*;

/**
 * Category panels with expandable module rows. Left click toggles a module,
 * right click expands its settings. Panels can be dragged by their header and
 * collapsed with a right click. Typing filters modules by name.
 */
public class ClickGuiScreen extends Screen {
    private static final int PANEL_W = 112;
    private static final int ROW_H = 14;
    private static final int HEADER_H = 16;

    private static final Map<Category, Panel> PANELS = new EnumMap<>(Category.class);
    private static final Set<Module> EXPANDED = new HashSet<>();
    private static final Set<ColorSetting> EXPANDED_COLORS = new HashSet<>();

    static {
        int x = 10;
        for (Category c : Category.values()) {
            PANELS.put(c, new Panel(c, x, 24));
            x += PANEL_W + 8;
        }
    }

    private Panel dragging;
    private int dragOffX, dragOffY;
    private Slider activeSlider;
    private Module binding;
    private StringSetting editing;
    private String search = "";
    private String tooltip;

    /** Factor from GUI-scaled screen coordinates to the click GUI's own coordinates. */
    private float factor = 1;
    /** Screen size in the click GUI's own coordinates. */
    private int vw, vh;

    /** A slider currently being dragged. */
    private record Slider(int x, int w, java.util.function.DoubleConsumer setter) {
        void update(double mouseX) { setter.accept(Mth.clamp((mouseX - x) / w, 0, 1)); }
    }

    private static final class Panel {
        final Category category;
        int x, y;
        boolean open = true;
        Panel(Category c, int x, int y) { this.category = c; this.x = x; this.y = y; }
    }

    public ClickGuiScreen() { super(Component.literal("Comet Click GUI")); }

    public boolean isTyping() { return editing != null || binding != null; }

    /**
     * The click GUI draws at its own scale so it stays usable at large Minecraft GUI
     * scales. Scale 0 picks the largest half step that fits every panel side by side.
     */
    private void updateScale() {
        var window = minecraft.getWindow();
        double target = ClickGuiModule.INSTANCE.scale.get();
        if (target <= 0) {
            int needed = 10 + PANELS.size() * (PANEL_W + 8);
            target = Math.floor(window.getWidth() / (double) needed * 2) / 2;
            target = Mth.clamp(target, 1, window.getGuiScale());
        }
        factor = (float) (target / window.getGuiScale());
        vw = (int) (width / factor);
        vh = (int) (height / factor);
    }

    @Override
    protected void init() {
        updateScale();
        // Pull panels back on screen if the window or scale shrank since they were placed.
        for (Panel p : PANELS.values()) {
            p.x = Mth.clamp(p.x, 0, Math.max(0, vw - PANEL_W));
            p.y = Mth.clamp(p.y, 0, Math.max(0, vh - HEADER_H));
        }
    }

    private int accent() { return ClickGuiModule.INSTANCE.accent.get(); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x60000000);
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        if (activeSlider == null) updateScale(); // don't rescale under a slider mid-drag
        g.pose().pushPose();
        g.pose().scale(factor, factor, 1);
        mouseX = (int) (mouseX / factor);
        mouseY = (int) (mouseY / factor);
        tooltip = null;
        if (activeSlider != null) activeSlider.update(mouseX);

        for (Panel p : PANELS.values()) renderPanel(g, p, mouseX, mouseY);

        Font f = font;
        String s = search.isEmpty() ? "Type to search modules" : "Search: " + search + "_";
        g.drawString(f, s, vw / 2 - f.width(s) / 2, 6, search.isEmpty() ? 0xFF808080 : 0xFFFFFFFF, true);

        if (binding != null) {
            String msg = "Press a key to bind " + binding.getName() + " (Esc/Del to unbind)";
            g.drawString(f, msg, vw / 2 - f.width(msg) / 2, vh - 30, 0xFFFFFF55, true);
        }
        if (tooltip != null && !tooltip.isEmpty()) {
            int tw = f.width(tooltip);
            g.fill(mouseX + 8, mouseY - 2, mouseX + 14 + tw, mouseY + 11, 0xE0101010);
            g.drawString(f, tooltip, mouseX + 11, mouseY, 0xFFDDDDDD, false);
        }
        g.pose().popPose();
    }

    private List<Module> visibleModules(Category c) {
        List<Module> list = new ArrayList<>();
        for (Module m : CometClient.get().modules().getByCategory(c)) {
            if (search.isEmpty() || m.getName().toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))) list.add(m);
        }
        return list;
    }

    private void renderPanel(GuiGraphics g, Panel p, int mx, int my) {
        List<Module> mods = visibleModules(p.category);
        if (!search.isEmpty() && mods.isEmpty()) return;
        g.fill(p.x, p.y, p.x + PANEL_W, p.y + HEADER_H, 0xF0141418);
        g.fill(p.x, p.y + HEADER_H - 1, p.x + PANEL_W, p.y + HEADER_H, p.category.color);
        g.drawString(font, p.category.displayName, p.x + 5, p.y + 4, 0xFFFFFFFF, true);
        String count = String.valueOf(mods.size());
        g.drawString(font, count, p.x + PANEL_W - 5 - font.width(count), p.y + 4, 0xFF808080, false);
        if (!p.open) return;

        int y = p.y + HEADER_H;
        for (Module m : mods) {
            boolean hover = in(mx, my, p.x, y, PANEL_W, ROW_H);
            g.fill(p.x, y, p.x + PANEL_W, y + ROW_H, m.isEnabled() ? withAlpha(accent(), 0xC0) : hover ? 0xE0262630 : 0xE01C1C22);
            g.drawString(font, m.getName(), p.x + 5, y + 3, m.isEnabled() ? 0xFFFFFFFF : 0xFFC0C0C0, false);
            if (!m.getSettings().isEmpty()) {
                String arrow = EXPANDED.contains(m) ? "-" : "+";
                g.drawString(font, arrow, p.x + PANEL_W - 9, y + 3, 0xFF909090, false);
            }
            if (hover) tooltip = m.getDescription();
            y += ROW_H;
            if (EXPANDED.contains(m)) y = renderSettings(g, p, m, y, mx, my);
        }
        g.fill(p.x, y, p.x + PANEL_W, y + 2, 0xF0141418);
    }

    private int renderSettings(GuiGraphics g, Panel p, Module m, int y, int mx, int my) {
        int x = p.x + 4, w = PANEL_W - 4;
        int bg = 0xE0121216;
        for (Setting<?> s : m.getSettings()) {
            if (!s.isVisible()) continue;
            g.fill(p.x, y, p.x + PANEL_W, y + ROW_H, bg);
            g.fill(p.x, y, p.x + 2, y + ROW_H, withAlpha(accent(), 0xFF));
            if (in(mx, my, p.x, y, PANEL_W, ROW_H)) tooltip = s.getDescription();

            if (s instanceof BoolSetting b) {
                g.drawString(font, s.getName(), x + 2, y + 3, 0xFFD0D0D0, false);
                int bx = p.x + PANEL_W - 12;
                g.fill(bx, y + 3, bx + 8, y + 11, 0xFF3A3A44);
                if (b.get()) g.fill(bx + 1, y + 4, bx + 7, y + 10, accent());
            } else if (s instanceof NumberSetting n) {
                double frac = (n.get() - n.getMin()) / (n.getMax() - n.getMin());
                g.fill(x, y + 1, x + (int) ((w - 4) * frac), y + ROW_H - 1, withAlpha(accent(), 0x90));
                g.drawString(font, s.getName(), x + 2, y + 3, 0xFFD0D0D0, false);
                String v = n.displayValue();
                g.drawString(font, v, p.x + PANEL_W - 4 - font.width(v), y + 3, 0xFFFFFFFF, false);
            } else if (s instanceof EnumSetting<?> e) {
                g.drawString(font, s.getName(), x + 2, y + 3, 0xFFD0D0D0, false);
                String v = e.displayValue();
                g.drawString(font, v, p.x + PANEL_W - 4 - font.width(v), y + 3, 0xFFFFFFFF, false);
            } else if (s instanceof ColorSetting c) {
                g.drawString(font, s.getName(), x + 2, y + 3, 0xFFD0D0D0, false);
                int cx = p.x + PANEL_W - 14;
                g.fill(cx, y + 2, cx + 10, y + 12, 0xFF000000);
                g.fill(cx + 1, y + 3, cx + 9, y + 11, c.get() | 0xFF000000);
                if (EXPANDED_COLORS.contains(c)) {
                    String[] labels = {"R", "G", "B", "A"};
                    int[] colors = {0xFFE04040, 0xFF40E040, 0xFF4080FF, 0xFFC0C0C0};
                    for (int ch = 0; ch < 4; ch++) {
                        y += ROW_H;
                        g.fill(p.x, y, p.x + PANEL_W, y + ROW_H, bg);
                        g.fill(p.x, y, p.x + 2, y + ROW_H, withAlpha(accent(), 0xFF));
                        int v = c.getChannel(ch);
                        g.fill(x + 6, y + 1, x + 6 + (int) ((w - 10) * (v / 255.0)), y + ROW_H - 1, withAlpha(colors[ch], 0x90));
                        g.drawString(font, labels[ch], x + 8, y + 3, 0xFFFFFFFF, false);
                        String vs = String.valueOf(v);
                        g.drawString(font, vs, p.x + PANEL_W - 4 - font.width(vs), y + 3, 0xFFFFFFFF, false);
                    }
                }
            } else if (s instanceof StringSetting str) {
                String v = str.get() + (editing == str ? "_" : "");
                g.drawString(font, s.getName() + ": " + v, x + 2, y + 3, editing == str ? 0xFFFFFF55 : 0xFFD0D0D0, false);
            }
            y += ROW_H;
        }
        // keybind + visibility rows
        g.fill(p.x, y, p.x + PANEL_W, y + ROW_H, bg);
        g.fill(p.x, y, p.x + 2, y + ROW_H, withAlpha(accent(), 0xFF));
        String bind = binding == m ? "..." : KeyUtil.name(m.getKey());
        g.drawString(font, "Bind", x + 2, y + 3, 0xFFD0D0D0, false);
        g.drawString(font, bind, p.x + PANEL_W - 4 - font.width(bind), y + 3, 0xFFFFFFFF, false);
        y += ROW_H;
        g.fill(p.x, y, p.x + PANEL_W, y + ROW_H, bg);
        g.fill(p.x, y, p.x + 2, y + ROW_H, withAlpha(accent(), 0xFF));
        g.drawString(font, "Drawn", x + 2, y + 3, 0xFFD0D0D0, false);
        int bx = p.x + PANEL_W - 12;
        g.fill(bx, y + 3, bx + 8, y + 11, 0xFF3A3A44);
        if (m.isVisible()) g.fill(bx + 1, y + 4, bx + 7, y + 10, accent());
        return y + ROW_H;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        updateScale();
        int mx = (int) (mouseX / factor), my = (int) (mouseY / factor);
        editing = null;
        if (binding != null) {
            // mouse buttons cancel binding
            binding = null;
            return true;
        }
        // iterate in reverse so the panel drawn last (on top) gets the click
        List<Panel> panels = new ArrayList<>(PANELS.values());
        Collections.reverse(panels);
        for (Panel p : panels) {
            if (!search.isEmpty() && visibleModules(p.category).isEmpty()) continue;
            if (in(mx, my, p.x, p.y, PANEL_W, HEADER_H)) {
                if (button == 0) { dragging = p; dragOffX = mx - p.x; dragOffY = my - p.y; }
                else if (button == 1) p.open = !p.open;
                return true;
            }
            if (!p.open) continue;
            int y = p.y + HEADER_H;
            for (Module m : visibleModules(p.category)) {
                if (in(mx, my, p.x, y, PANEL_W, ROW_H)) {
                    if (button == 0) m.toggle();
                    else if (button == 1 && !EXPANDED.remove(m)) EXPANDED.add(m);
                    return true;
                }
                y += ROW_H;
                if (EXPANDED.contains(m)) {
                    int[] yRef = {y};
                    if (clickSettings(p, m, yRef, mx, my, button)) return true;
                    y = yRef[0];
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean clickSettings(Panel p, Module m, int[] yRef, int mx, int my, int button) {
        int x = p.x + 4, w = PANEL_W - 4;
        int y = yRef[0];
        for (Setting<?> s : m.getSettings()) {
            if (!s.isVisible()) continue;
            boolean hit = in(mx, my, p.x, y, PANEL_W, ROW_H);
            if (hit) {
                if (s instanceof BoolSetting b) b.toggle();
                else if (s instanceof NumberSetting n) {
                    if (button == 0) {
                        activeSlider = new Slider(x, w - 4, f -> n.set(n.getMin() + f * (n.getMax() - n.getMin())));
                        activeSlider.update(mx);
                    } else n.reset();
                } else if (s instanceof EnumSetting<?> e) e.cycle(button == 0);
                else if (s instanceof ColorSetting c) { if (!EXPANDED_COLORS.remove(c)) EXPANDED_COLORS.add(c); }
                else if (s instanceof StringSetting str) editing = str;
                return true;
            }
            if (s instanceof ColorSetting c && EXPANDED_COLORS.contains(c)) {
                for (int ch = 0; ch < 4; ch++) {
                    y += ROW_H;
                    if (in(mx, my, p.x, y, PANEL_W, ROW_H)) {
                        final int channel = ch;
                        activeSlider = new Slider(x + 6, w - 10, f -> c.setChannel(channel, (int) Math.round(f * 255)));
                        activeSlider.update(mx);
                        return true;
                    }
                }
            }
            y += ROW_H;
        }
        if (in(mx, my, p.x, y, PANEL_W, ROW_H)) {
            if (button == 0) binding = m; else m.setKey(-1);
            return true;
        }
        y += ROW_H;
        if (in(mx, my, p.x, y, PANEL_W, ROW_H)) { m.setVisible(!m.isVisible()); return true; }
        y += ROW_H;
        yRef[0] = y;
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = null;
        activeSlider = null;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging != null) {
            dragging.x = Mth.clamp((int) (mouseX / factor) - dragOffX, 0, Math.max(0, vw - PANEL_W));
            dragging.y = Mth.clamp((int) (mouseY / factor) - dragOffY, 0, Math.max(0, vh - HEADER_H));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int dy = (int) (scrollY * 12);
        for (Panel p : PANELS.values()) p.y += dy;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (binding != null) {
            binding.setKey(keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_DELETE ? -1 : keyCode);
            binding = null;
            return true;
        }
        if (editing != null) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !editing.get().isEmpty()) {
                editing.set(editing.get().substring(0, editing.get().length() - 1));
            } else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_ESCAPE) {
                editing = null;
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && !search.isEmpty()) {
            search = "";
            return true;
        }
        // The bind key for this GUI also closes it
        if (keyCode == ClickGuiModule.INSTANCE.getKey() && search.isEmpty()) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (binding != null) return true;
        if (editing != null) { editing.set(editing.get() + c); return true; }
        if (c >= ' ' && c != 127) search += c;
        return true;
    }

    @Override
    public void onClose() {
        CometClient.get().config().save();
        super.onClose();
    }

    // ---------------------------------------------------------------- persistence

    public static JsonObject savePositions() {
        JsonObject obj = new JsonObject();
        for (Panel p : PANELS.values()) {
            JsonObject o = new JsonObject();
            o.addProperty("x", p.x);
            o.addProperty("y", p.y);
            o.addProperty("open", p.open);
            obj.add(p.category.name(), o);
        }
        return obj;
    }

    public static void loadPositions(JsonObject obj) {
        for (Panel p : PANELS.values()) {
            if (!obj.has(p.category.name())) continue;
            JsonObject o = obj.getAsJsonObject(p.category.name());
            p.x = o.get("x").getAsInt();
            p.y = o.get("y").getAsInt();
            p.open = o.get("open").getAsBoolean();
        }
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int withAlpha(int c, int a) { return (c & 0xFFFFFF) | (a << 24); }
}
