package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.ColorSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;
import dev.comet.client.setting.StringSetting;
import dev.comet.client.util.RenderUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Highlights all blocks within range that match a configurable list of block IDs.
 */
public class BlockESP extends Module {
    public enum Mode { BOX, FILLED, BOTH }

    private final EnumSetting<Mode> mode = mode("Mode", "Render mode.", Mode.BOX);
    private final StringSetting blocks = string("Blocks", "Comma-separated block IDs (e.g. diamond_ore, ancient_debris, spawner).", "diamond_ore, ancient_debris");
    private final NumberSetting range = number("Range", "Scan radius around you in blocks.", 48, 8, 96, 4);
    private final ColorSetting color = color("Color", "Highlight colour.", 0xFF00E5FF);

    private final List<BlockPos> found = new ArrayList<>();
    private final Set<Block> targets = new HashSet<>();
    private String lastFilter;
    private int lastRange = -1;
    private int scanTicks;

    public BlockESP() { super("Block ESP", "Highlights a specific list of blocks through walls.", Category.RENDER); }

    @Override
    protected void onEnable() {
        lastFilter = null;
        scanTicks = 0;
    }

    @Override
    protected void onDisable() {
        found.clear();
    }

    @Override
    public void onTick() {
        String current = blocks.get();
        int r = range.getInt();
        boolean changed = !current.equals(lastFilter) || r != lastRange;
        if (changed) {
            rebuildTargets(current);
            lastFilter = current;
            lastRange = r;
            scanTicks = 0;
        }
        if (targets.isEmpty()) {
            found.clear();
            return;
        }
        if (scanTicks-- > 0) return;
        scanTicks = 10;
        scan(r);
    }

    @SubscribeEvent
    public void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || mc.level == null || found.isEmpty()) return;
        int c = color.get();
        if (mode.is(Mode.FILLED) || mode.is(Mode.BOTH)) {
            RenderUtil.beginFilled(event.getPoseStack());
            int fc = RenderUtil.withAlpha(c, 60);
            for (BlockPos pos : found) RenderUtil.boxFilled(new AABB(pos).deflate(0.02), fc);
            RenderUtil.endFilled();
        }
        if (mode.is(Mode.BOX) || mode.is(Mode.BOTH)) {
            RenderUtil.begin(event.getPoseStack());
            for (BlockPos pos : found) RenderUtil.boxOutline(new AABB(pos).deflate(0.02), c);
            RenderUtil.end();
        }
    }

    private void rebuildTargets(String raw) {
        targets.clear();
        if (raw == null || raw.isBlank()) return;
        for (String token : raw.split(",")) {
            String t = token.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (t.isEmpty()) continue;
            ResourceLocation id = ResourceLocation.tryParse(t.contains(":") ? t : "minecraft:" + t);
            if (id == null) continue;
            BuiltInRegistries.BLOCK.getOptional(id).ifPresent(b -> {
                if (b != Blocks.AIR || t.equals("air") || t.equals("minecraft:air")) targets.add(b);
            });
        }
    }

    private void scan(int r) {
        found.clear();
        BlockPos origin = mc.player.blockPosition();
        int minY = Math.max(mc.level.getMinBuildHeight(), origin.getY() - r);
        int maxY = Math.min(mc.level.getMaxBuildHeight() - 1, origin.getY() + r);
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.getX() - r, minY, origin.getZ() - r,
                origin.getX() + r, maxY, origin.getZ() + r)) {
            if (targets.contains(mc.level.getBlockState(pos).getBlock())) {
                found.add(pos.immutable());
            }
        }
    }

    @Override public String getInfo() { return String.valueOf(found.size()); }
}
