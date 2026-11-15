package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

public class XRay extends Module {
    public static XRay INSTANCE;

    private static final Set<Block> ORES = Set.of(
            Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
            Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE,
            Blocks.NETHER_GOLD_ORE, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.LAPIS_ORE,
            Blocks.DEEPSLATE_LAPIS_ORE, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.EMERALD_ORE,
            Blocks.DEEPSLATE_EMERALD_ORE, Blocks.NETHER_QUARTZ_ORE, Blocks.ANCIENT_DEBRIS);
    private static final Set<Block> EXTRAS = Set.of(
            Blocks.SPAWNER, Blocks.TRIAL_SPAWNER, Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.ENDER_CHEST,
            Blocks.LAVA, Blocks.WATER, Blocks.BEDROCK, Blocks.AMETHYST_CLUSTER, Blocks.BUDDING_AMETHYST,
            Blocks.RAW_IRON_BLOCK, Blocks.RAW_COPPER_BLOCK, Blocks.RAW_GOLD_BLOCK);

    private final BoolSetting extras = bool("Extras", "Also show spawners, chests, fluids and bedrock.", true);
    private final BoolSetting fullbright = bool("Fullbright", "Turn Fullbright on with XRay.", true);

    public XRay() {
        super("XRay", "Only renders ores and other valuable blocks.", Category.RENDER);
        INSTANCE = this;
    }

    public boolean isVisible(Block b) {
        return ORES.contains(b) || (extras.get() && EXTRAS.contains(b));
    }

    @Override
    protected void onEnable() {
        if (fullbright.get()) dev.comet.client.CometClient.get().modules().get(Fullbright.class).setEnabled(true);
        reload();
    }

    @Override
    protected void onDisable() { reload(); }

    private void reload() {
        if (mc.levelRenderer != null && mc.level != null) mc.levelRenderer.allChanged();
    }
}
