package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.command.Command;
import dev.comet.client.module.modules.world.AutoSmelt;
import dev.comet.client.util.ChatUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.stream.Collectors;

public class SmeltCommand extends Command {
    public SmeltCommand() {
        super("smelt", "Sets up and runs Auto Smelt (chest -> furnaces -> chest).",
                "<input|output|furnace|start|stop|clear|info>");
    }

    @Override
    public boolean execute(String[] args) {
        if (mc.player == null) return true;
        AutoSmelt smelt = CometClient.get().modules().get(AutoSmelt.class);
        String sub = args.length == 0 ? "info" : args[0].toLowerCase();
        switch (sub) {
            case "input", "output" -> {
                BlockPos pos = lookedAt();
                if (pos == null) return true;
                BlockEntity be = mc.level.getBlockEntity(pos);
                if (!(be instanceof Container) || be instanceof AbstractFurnaceBlockEntity) {
                    ChatUtil.error("Look at a chest, barrel or other container.");
                    return true;
                }
                if (sub.equals("input")) smelt.setInput(pos);
                else smelt.setOutput(pos);
                ChatUtil.info("Set the %s chest to %s.", sub, pos.toShortString());
            }
            case "furnace" -> {
                BlockPos pos = lookedAt();
                if (pos == null) return true;
                if (!(mc.level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity)) {
                    ChatUtil.error("Look at a furnace or blast furnace.");
                    return true;
                }
                ChatUtil.info(smelt.toggleFurnace(pos) ? "Added the furnace at %s." : "Removed the furnace at %s.", pos.toShortString());
            }
            case "start" -> smelt.setEnabled(true);
            case "stop" -> smelt.setEnabled(false);
            case "clear" -> {
                smelt.clear();
                ChatUtil.info("Cleared the chests and furnaces.");
            }
            case "info" -> {
                ChatUtil.info("Input: %s, output: %s", str(smelt.getInput()),
                        smelt.getOutput() != null ? str(smelt.getOutput()) : "same as input");
                ChatUtil.info("Furnaces: %s", smelt.getFurnaces().isEmpty() ? "any nearby"
                        : smelt.getFurnaces().stream().map(BlockPos::toShortString).collect(Collectors.joining("; ")));
            }
            default -> { return false; }
        }
        return true;
    }

    private static BlockPos lookedAt() {
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) return hit.getBlockPos();
        ChatUtil.error("Look at a block first.");
        return null;
    }

    private static String str(BlockPos pos) { return pos == null ? "not set" : pos.toShortString(); }

    @Override
    public List<String> suggest(int index, String[] args) {
        return index == 0 ? List.of("input", "output", "furnace", "start", "stop", "clear", "info") : List.of();
    }
}
