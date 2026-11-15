package dev.comet.client.module.modules.world;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class Nuker extends Module {
    public enum Mode { ALL, FLATTEN, SAME_BLOCK }

    private final EnumSetting<Mode> mode = mode("Mode", "Which blocks to break.", Mode.ALL);
    private final NumberSetting range = number("Range", "Break radius.", 4, 1, 6, 0.5);
    private final NumberSetting perTick = number("Per Tick", "Blocks broken per tick (creative/instant blocks).", 1, 1, 10, 1);
    private final BoolSetting swing = bool("Swing", "Swing your hand.", true);

    private BlockState selected;

    public Nuker() { super("Nuker", "Breaks blocks around you.", Category.WORLD); }

    @Override
    protected void onEnable() {
        selected = null;
        if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr && mc.level != null) {
            selected = mc.level.getBlockState(bhr.getBlockPos());
        }
    }

    private boolean canBreak(BlockPos pos) {
        BlockState s = mc.level.getBlockState(pos);
        if (s.isAir() || !s.getFluidState().isEmpty() || s.getDestroySpeed(mc.level, pos) < 0) return false;
        return switch (mode.get()) {
            case ALL -> true;
            case FLATTEN -> pos.getY() >= mc.player.getBlockY();
            case SAME_BLOCK -> selected != null && s.is(selected.getBlock());
        };
    }

    @Override
    public void onTick() {
        int r = (int) Math.ceil(range.get());
        BlockPos center = mc.player.blockPosition();
        List<BlockPos> targets = new ArrayList<>();
        var eyes = mc.player.getEyePosition();
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
            if (p.getCenter().distanceTo(eyes) <= range.get() && canBreak(p)) targets.add(p.immutable());
        }
        targets.sort(Comparator.comparingDouble(p -> p.getCenter().distanceToSqr(eyes)));

        int broken = 0;
        for (BlockPos p : targets) {
            if (broken >= perTick.getInt()) break;
            if (mc.player.isCreative()) {
                mc.gameMode.startDestroyBlock(p, Direction.UP);
            } else {
                mc.gameMode.continueDestroyBlock(p, Direction.UP);
                broken = perTick.getInt(); // survival mines one block at a time
            }
            if (swing.get()) mc.player.swing(InteractionHand.MAIN_HAND);
            broken++;
        }
    }

    @Override public String getInfo() { return mode.displayValue(); }
}
