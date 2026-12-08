package dev.comet.client.module.modules.render;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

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
    /**
     * Ore blocks from popular mods that neither tag themselves {@code c:ores} nor have
     * "ore" in their ID, so {@link #isOre} can't find them on its own.
     */
    private static final Set<String> KNOWN_ORES = Set.of(
            "create_new_age:magnetite_block",
            "spelunkery:raw_magnetite_block", "spelunkery:rough_cinnabar_block", "spelunkery:rough_diamond_block",
            "spelunkery:rough_emerald_block", "spelunkery:rough_lazurite_block", "spelunkery:rough_quartz_block");
    /** Splits a block ID path into words: {@code deepslate_tin_ore} becomes deepslate, tin, ore. */
    private static final Pattern ID_WORDS = Pattern.compile("[_/.-]");

    private final BoolSetting moddedOres = bool("Modded Ores", "Also show ores from other mods, found by their tags or ID.", true);
    private final BoolSetting extras = bool("Extras", "Also show spawners, chests, fluids and bedrock.", true);
    private final BoolSetting fullbright = bool("Fullbright", "Turn Fullbright on with XRay.", true);

    /**
     * Blocks that are rendered. Chunk meshing reads this on worker threads for every
     * block face, so it is a precomputed set that is replaced whole, never modified.
     */
    private volatile Set<Block> visible = ORES;
    private boolean builtModded, builtExtras;

    public XRay() {
        super("XRay", "Only renders ores and other valuable blocks.", Category.RENDER);
        INSTANCE = this;
    }

    public boolean isVisible(Block b) {
        return visible.contains(b);
    }

    @Override
    protected void onEnable() {
        if (fullbright.get()) dev.comet.client.CometClient.get().modules().get(Fullbright.class).setEnabled(true);
        rebuild();
        reload();
    }

    @Override
    protected void onDisable() { reload(); }

    @Override
    public void onTick() {
        // A setting was changed while XRay is on, e.g. from the click GUI.
        if (moddedOres.get() != builtModded || extras.get() != builtExtras) refresh();
    }

    /**
     * Block tags come from the server, so the {@code c:ores} tag is only filled in
     * once a world is joined, and it can change on {@code /reload}.
     */
    @SubscribeEvent
    public void onTagsUpdated(TagsUpdatedEvent event) {
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) refresh();
    }

    /** Rebuilds the visible set and re-renders the world if it changed. */
    private void refresh() {
        if (rebuild()) reload();
    }

    /** Recomputes {@link #visible} from the settings and current tags. Returns true if it changed. */
    private boolean rebuild() {
        builtModded = moddedOres.get();
        builtExtras = extras.get();
        Set<Block> blocks = new HashSet<>(ORES);
        if (builtExtras) blocks.addAll(EXTRAS);
        if (builtModded) {
            for (Block b : BuiltInRegistries.BLOCK) {
                if (isOre(b)) blocks.add(b);
            }
        }
        if (blocks.equals(visible)) return false;
        visible = Set.copyOf(blocks);
        return true;
    }

    /**
     * True for modded blocks that are ores:
     * <ul>
     *   <li>blocks in the common {@code c:ores} tag (NeoForge also folds the legacy
     *       {@code forge:ores} tag into it), which covers ores named otherwise, like
     *       Forbidden &amp; Arcanus' {@code stella_arcanum} or RFTools' dimensional shards;</li>
     *   <li>budding blocks and clusters ({@code c:budding_blocks}, {@code c:clusters}),
     *       the modded amethyst-style ores such as AE2's certus quartz;</li>
     *   <li>the {@link #KNOWN_ORES};</li>
     *   <li>as a fallback for untagged ores, blocks with "ore" as a word in their ID
     *       ({@code tin_ore}, {@code ore_tin}, {@code uraninite_ore_dense}). Blocks with
     *       a block entity are skipped: those are machines such as GregTech's
     *       {@code lv_ore_washer}, never ores.</li>
     * </ul>
     * Vanilla blocks are left to {@link #ORES} and {@link #EXTRAS}.
     */
    private static boolean isOre(Block b) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(b);
        if (id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)) return false;
        BlockState state = b.defaultBlockState();
        if (state.is(Tags.Blocks.ORES) || state.is(Tags.Blocks.BUDDING_BLOCKS) || state.is(Tags.Blocks.CLUSTERS)) return true;
        if (KNOWN_ORES.contains(id.toString())) return true;
        if (b instanceof EntityBlock) return false;
        for (String word : ID_WORDS.split(id.getPath())) {
            if (word.equals("ore")) return true;
        }
        return false;
    }

    private void reload() {
        if (mc.levelRenderer != null && mc.level != null) mc.levelRenderer.allChanged();
    }
}
