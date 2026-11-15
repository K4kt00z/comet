package dev.comet.client.command.commands;

import dev.comet.client.command.Command;

public class SayCommand extends Command {
    public SayCommand() { super("say", "Sends a chat message, even if it starts with the prefix.", "<message>"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length == 0 || mc.getConnection() == null) return false;
        mc.getConnection().sendChat(String.join(" ", args));
        return true;
    }
}
