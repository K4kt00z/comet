package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.command.Command;
import dev.comet.client.util.ChatUtil;

import java.util.ArrayList;
import java.util.List;

public class FriendCommand extends Command {
    public FriendCommand() { super("friend", "Manages friends (ignored by combat modules).", "<add|remove|list|clear> [name]", "f", "friends"); }

    @Override
    public boolean execute(String[] args) {
        var friends = CometClient.get().friends();
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            ChatUtil.info("Friends (%d): %s", friends.getAll().size(), String.join(", ", friends.getAll()));
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "add" -> {
                if (args.length < 2) return false;
                ChatUtil.info(friends.add(args[1]) ? "Added %s as a friend." : "%s is already a friend.", args[1]);
            }
            case "remove", "del" -> {
                if (args.length < 2) return false;
                ChatUtil.info(friends.remove(args[1]) ? "Removed %s." : "%s is not a friend.", args[1]);
            }
            case "clear" -> { friends.clear(); ChatUtil.info("Cleared friends."); }
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> suggest(int index, String[] args) {
        if (index == 0) return List.of("add", "remove", "list", "clear");
        if (index == 1 && mc.getConnection() != null) {
            List<String> names = new ArrayList<>();
            mc.getConnection().getOnlinePlayers().forEach(p -> names.add(p.getProfile().getName()));
            return names;
        }
        return List.of();
    }
}
