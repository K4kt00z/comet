package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.command.Command;
import dev.comet.client.module.modules.world.Pathfinder;
import dev.comet.client.pathing.Goal;
import dev.comet.client.util.ChatUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

public class GotoCommand extends Command {
    public GotoCommand() {
        super("goto", "Walks to coordinates or follows a player using the Pathfinder.",
                "<x> <y> <z> | <x> <z> | follow <player> | stop", "path");
    }

    @Override
    public boolean execute(String[] args) {
        if (mc.player == null) return true;
        Pathfinder pathfinder = CometClient.get().modules().get(Pathfinder.class);
        if (args.length == 1 && args[0].equalsIgnoreCase("stop")) {
            if (pathfinder.isEnabled()) pathfinder.setEnabled(false);
            else ChatUtil.info("Not pathing.");
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("follow")) {
            Player target = null;
            for (Player p : mc.level.players()) {
                if (p != mc.player && p.getGameProfile().getName().equalsIgnoreCase(args[1])) target = p;
            }
            if (target == null) {
                ChatUtil.error("%s is not in render distance.", args[1]);
                return true;
            }
            pathfinder.follow(target);
            ChatUtil.info("Following %s.", target.getGameProfile().getName());
            return true;
        }
        Goal goal;
        if (args.length == 3) {
            goal = new Goal.Exact(new BlockPos(coord(args[0], mc.player.getBlockX()),
                    coord(args[1], mc.player.getBlockY()), coord(args[2], mc.player.getBlockZ())));
        } else if (args.length == 2) {
            goal = new Goal.Column(coord(args[0], mc.player.getBlockX()), coord(args[1], mc.player.getBlockZ()));
        } else {
            return false;
        }
        pathfinder.goTo(goal);
        ChatUtil.info("Pathing to %s.", goal);
        return true;
    }

    /** Parses an absolute coordinate or a {@code ~}-relative one. */
    private static int coord(String s, int current) {
        if (s.startsWith("~")) return current + (s.length() == 1 ? 0 : Integer.parseInt(s.substring(1)));
        return (int) Math.floor(Double.parseDouble(s));
    }

    @Override
    public List<String> suggest(int index, String[] args) {
        if (index == 0) return List.of("follow", "stop", "~");
        if (index == 1 && args[0].equalsIgnoreCase("follow") && mc.level != null) {
            List<String> names = new ArrayList<>();
            for (Player p : mc.level.players()) if (p != mc.player) names.add(p.getGameProfile().getName());
            return names;
        }
        return index <= 2 ? List.of("~") : List.of();
    }
}
