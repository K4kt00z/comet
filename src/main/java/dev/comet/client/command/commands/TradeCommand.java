package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.command.Command;
import dev.comet.client.module.modules.world.VillagerTrader;
import dev.comet.client.util.ChatUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;

public class TradeCommand extends Command {
    public TradeCommand() {
        super("trade", "Sets up and runs Villager Trader (chest -> villagers -> chest).",
                "<input|output|villager|start|stop|clear|info>");
    }

    @Override
    public boolean execute(String[] args) {
        if (mc.player == null) return true;
        VillagerTrader trader = CometClient.get().modules().get(VillagerTrader.class);
        String sub = args.length == 0 ? "info" : args[0].toLowerCase();
        switch (sub) {
            case "input", "output" -> {
                if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                        || !(mc.level.getBlockEntity(hit.getBlockPos()) instanceof Container)) {
                    ChatUtil.error("Look at a chest, barrel or other container.");
                    return true;
                }
                BlockPos pos = hit.getBlockPos();
                if (sub.equals("input")) trader.setInput(pos);
                else trader.setOutput(pos);
                ChatUtil.info("Set the %s chest to %s.", sub, pos.toShortString());
            }
            case "villager" -> {
                if (!(mc.crosshairPickEntity instanceof Villager villager)) {
                    ChatUtil.error("Look at a villager.");
                    return true;
                }
                ChatUtil.info(trader.toggleVillager(villager) ? "Added this villager (%d marked)." : "Removed this villager (%d marked).",
                        trader.getVillagers().size());
            }
            case "start" -> trader.setEnabled(true);
            case "stop" -> trader.setEnabled(false);
            case "clear" -> {
                trader.clear();
                ChatUtil.info("Cleared the chests and villagers.");
            }
            case "info" -> {
                ChatUtil.info("Input: %s, output: %s", trader.getInput() == null ? "not set" : trader.getInput().toShortString(),
                        trader.getOutput() == null ? "same as input" : trader.getOutput().toShortString());
                int n = trader.getVillagers().size();
                ChatUtil.info("Villagers: %s", n == 0 ? "any nearby" : n + " marked");
            }
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> suggest(int index, String[] args) {
        return index == 0 ? List.of("input", "output", "villager", "start", "stop", "clear", "info") : List.of();
    }
}
