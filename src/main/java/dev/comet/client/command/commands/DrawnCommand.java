package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import dev.comet.client.module.Module;
import dev.comet.client.util.ChatUtil;

import java.util.List;

public class DrawnCommand extends Command {
    public DrawnCommand() { super("drawn", "Toggles whether a module shows in the HUD module list.", "<module>", "hide"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length != 1) return false;
        Module m = Args.module(args[0]);
        if (m == null) return true;
        m.setVisible(!m.isVisible());
        ChatUtil.info("%s is now %s in the module list.", m.getName(), m.isVisible() ? "shown" : "hidden");
        return true;
    }

    @Override
    public List<String> suggest(int index, String[] args) { return index == 0 ? Args.moduleNames() : List.of(); }
}
