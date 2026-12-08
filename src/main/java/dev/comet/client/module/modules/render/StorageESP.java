package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.ColorSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.util.RenderUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public class StorageESP extends Module {
    public enum Mode { BOX, FILLED }

    private final EnumSetting<Mode> mode = mode("Mode", "Render mode.", Mode.BOX);
    private final BoolSetting chests = bool("Chests", "Show chests and trapped chests.", true);
    private final BoolSetting enderChests = bool("Ender Chests", "Show ender chests.", true);
    private final BoolSetting shulkers = bool("Shulkers", "Show shulker boxes.", true);
    private final BoolSetting others = bool("Others", "Show barrels, furnaces, hoppers, droppers and dispensers.", true);
    private final ColorSetting chestColor = color("Chest Color", "", 0xFFFFA500);
    private final ColorSetting enderColor = color("Ender Color", "", 0xFFA040FF);
    private final ColorSetting shulkerColor = color("Shulker Color", "", 0xFFFF60C0);
    private final ColorSetting otherColor = color("Other Color", "", 0xFF909090);

    private int count;

    public StorageESP() { super("Storage ESP", "Highlights containers through walls.", Category.RENDER); }

    private int colorFor(BlockEntity be) {
        if (be instanceof ChestBlockEntity) return chests.get() ? chestColor.get() : 0;
        if (be instanceof EnderChestBlockEntity) return enderChests.get() ? enderColor.get() : 0;
        if (be instanceof ShulkerBoxBlockEntity) return shulkers.get() ? shulkerColor.get() : 0;
        if (be instanceof BarrelBlockEntity || be instanceof AbstractFurnaceBlockEntity || be instanceof HopperBlockEntity
                || be instanceof DispenserBlockEntity) return others.get() ? otherColor.get() : 0;
        return colorForModded(be.getBlockState().getBlock());
    }

    /**
     * Fallback for modded containers whose block entity doesn't extend the vanilla class
     * (e.g. Lootr barrels and shulkers): classify by block class, then by registry name.
     */
    private int colorForModded(Block block) {
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (block instanceof ShulkerBoxBlock || path.contains("shulker")) return shulkers.get() ? shulkerColor.get() : 0;
        if (block instanceof BarrelBlock || path.contains("barrel")) return others.get() ? otherColor.get() : 0;
        if (block instanceof ChestBlock || path.contains("chest")) return chests.get() ? chestColor.get() : 0;
        return 0;
    }

    @SubscribeEvent
    public void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || mc.level == null) return;
        boolean filled = mode.is(Mode.FILLED);
        if (filled) RenderUtil.beginFilled(event.getPoseStack());
        else RenderUtil.begin(event.getPoseStack());
        int n = 0;
        int radius = mc.options.getEffectiveRenderDistance();
        var center = mc.player.chunkPosition();
        for (int cx = -radius; cx <= radius; cx++) {
            for (int cz = -radius; cz <= radius; cz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(center.x + cx, center.z + cz, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    int c = colorFor(be);
                    if (c == 0) continue;
                    BlockPos p = be.getBlockPos();
                    AABB box = new AABB(p).deflate(0.06);
                    if (filled) RenderUtil.boxFilled(box, RenderUtil.withAlpha(c, 60));
                    else RenderUtil.boxOutline(box, c);
                    n++;
                }
            }
        }
        count = n;
        if (filled) RenderUtil.endFilled();
        else RenderUtil.end();
    }

    @Override public String getInfo() { return String.valueOf(count); }
}
