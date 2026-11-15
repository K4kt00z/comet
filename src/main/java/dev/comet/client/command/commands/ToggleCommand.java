package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import dev.comet.client.module.Module;

import java.util.List;

public class ToggleCommand extends Command {
    public ToggleCommand() { super("toggle", "Toggles a module.", "<module> [on|off]", "t"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length < 1) return false;
        Module m = Args.module(args[0]);
        if (m == null) return true;
        if (args.length > 1) m.setEnabled(args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("true"));
        else m.toggle();
        return true;
    }

    @Override
    public List<String> suggest(int index, String[] args) {
        return index == 0 ? Args.moduleNames() : index == 1 ? List.of("on", "off") : List.of();
    }
}
