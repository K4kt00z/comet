package dev.comet.client.gui;

import dev.comet.client.CometClient;
import dev.comet.client.module.Module;
import dev.comet.client.module.modules.render.ClickGuiModule;
import dev.comet.client.module.modules.render.HudModule;
import dev.comet.client.util.RenderUtil;
import dev.comet.client.util.TpsTracker;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class HudRenderer {
    private HudRenderer() {}

    public static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CHAT, ResourceLocation.fromNamespaceAndPath(CometClient.MOD_ID, "hud"), HudRenderer::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (CometClient.get() == null || !CometClient.get().isLoaded() || mc.player == null) return;
        if (mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
        HudModule hud = CometClient.get().modules().get(HudModule.class);
        if (hud == null || !hud.isEnabled()) return;

        Font font = mc.font;
        boolean shadow = hud.textShadow.get();
        int accent = ClickGuiModule.INSTANCE.accent.get();
        int sw = g.guiWidth(), sh = g.guiHeight();

        // ---- watermark + info (top left)
        int y = 4;
        if (hud.watermark.get()) {
            g.drawString(font, CometClient.NAME, 4, y, accent, shadow);
            g.drawString(font, " " + CometClient.VERSION, 4 + font.width(CometClient.NAME), y, 0xFFAAAAAA, shadow);
            y += 11;
        }
        List<String> info = new ArrayList<>();
        if (hud.fps.get()) info.add("FPS §f" + mc.getFps());
        if (hud.ping.get() && mc.getConnection() != null) {
            var pi = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            info.add("Ping §f" + (pi == null ? 0 : pi.getLatency()) + "ms");
        }
        if (hud.tps.get() && !mc.isLocalServer()) info.add(String.format("TPS §f%.1f", TpsTracker.get()));
        if (hud.speed.get()) {
            var v = mc.player.getDeltaMovement();
            double bps = Math.sqrt(v.x * v.x + v.z * v.z) * 20;
            info.add(String.format("Speed §f%.1f b/s", bps));
        }
        for (String s : info) {
            g.drawString(font, s, 4, y, 0xFFAAAAAA, shadow);
            y += 10;
        }

        // ---- module list (top right)
        if (hud.moduleList.get()) {
            List<Module> enabled = new ArrayList<>();
            for (Module m : CometClient.get().modules().getEnabled()) if (m.isVisible()) enabled.add(m);
            enabled.sort(Comparator.comparingInt((Module m) -> -font.width(label(m))));
            int ly = 2;
            int i = 0;
            for (Module m : enabled) {
                String name = m.getName();
                String extra = m.getInfo();
                String full = label(m);
                int x = sw - font.width(full) - 3;
                int color = switch (hud.colorMode.get()) {
                    case ACCENT -> accent;
                    case RAINBOW -> RenderUtil.rainbow(i * -150L, 0.5f);
                    case CATEGORY -> m.getCategory().color;
                };
                g.fill(x - 2, ly - 1, sw, ly + 9, 0x70000000);
                g.fill(sw - 1, ly - 1, sw, ly + 9, color);
                g.drawString(font, name, x, ly, color, shadow);
                if (extra != null) g.drawString(font, " " + extra, x + font.width(name), ly, 0xFFAAAAAA, shadow);
                ly += 10;
                i++;
            }
        }

        // ---- coordinates (bottom left, above chat input)
        int by = sh - 12;
        if (mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen) by -= 14;
        if (hud.coords.get()) {
            double x = mc.player.getX(), py = mc.player.getY(), z = mc.player.getZ();
            String main = String.format("XYZ §f%.1f %.1f %.1f", x, py, z);
            String other = null;
            if (mc.level.dimension() == Level.NETHER) other = String.format(" §7[§f%.1f %.1f§7]", x * 8, z * 8);
            else if (mc.level.dimension() == Level.OVERWORLD) other = String.format(" §7[§f%.1f %.1f§7]", x / 8, z / 8);
            g.drawString(font, main + (other == null ? "" : other), 4, by, 0xFFAAAAAA, shadow);
            by -= 10;
        }
        if (hud.direction.get()) {
            var dir = mc.player.getDirection();
            String axis = switch (dir) {
                case NORTH -> "-Z"; case SOUTH -> "+Z"; case EAST -> "+X"; case WEST -> "-X"; default -> "";
            };
            String name = dir.getName();
            g.drawString(font, "Facing §f" + Character.toUpperCase(name.charAt(0)) + name.substring(1) + " §7(" + axis + ")", 4, by, 0xFFAAAAAA, shadow);
        }

        // ---- armor (above hotbar)
        if (hud.armor.get() && !mc.player.isCreative() && !mc.player.isSpectator()) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            int ax = sw / 2 + 10;
            int ay = sh - 56 - (mc.player.isUnderWater() || mc.player.getAirSupply() < mc.player.getMaxAirSupply() ? 10 : 0);
            for (EquipmentSlot slot : slots) {
                ItemStack stack = mc.player.getItemBySlot(slot);
                if (!stack.isEmpty()) {
                    g.renderItem(stack, ax, ay);
                    g.renderItemDecorations(font, stack, ax, ay);
                }
                ax += 18;
            }
        }
    }

    private static String label(Module m) {
        String info = m.getInfo();
        return info == null ? m.getName() : m.getName() + " " + info;
    }
}
