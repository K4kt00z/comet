package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.command.Command;
import dev.comet.client.command.CommandManager;
import dev.comet.client.util.ChatUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public class HelpCommand extends Command {
    public HelpCommand() { super("help", "Lists commands.", "[command]", "h", "commands"); }

    @Override
    public boolean execute(String[] args) {
        String p = CommandManager.getPrefix();
        if (args.length == 1) {
            Command c = CometClient.get().commands().get(args[0]);
            if (c == null) { ChatUtil.error("Unknown command."); return true; }
            ChatUtil.info("%s%s %s - %s", p, c.getName(), c.getUsage(), c.getDescription());
            return true;
        }
        ChatUtil.info("Commands (%d):", CometClient.get().commands().getAll().size());
        for (Command c : CometClient.get().commands().getAll()) {
            ChatUtil.send(Component.literal(p + c.getName()).withStyle(ChatFormatting.AQUA)
                    .append(Component.literal(" " + c.getUsage()).withStyle(ChatFormatting.DARK_AQUA))
                    .append(Component.literal(" - " + c.getDescription()).withStyle(ChatFormatting.GRAY)));
        }
        return true;
    }
}
