package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import dev.comet.client.command.CommandManager;
import dev.comet.client.util.ChatUtil;

public class PrefixCommand extends Command {
    public PrefixCommand() { super("prefix", "Changes the command prefix.", "<prefix>"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length != 1 || args[0].startsWith("/")) return false;
        CommandManager.setPrefix(args[0]);
        ChatUtil.info("Prefix set to '%s'.", args[0]);
        return true;
    }
}
