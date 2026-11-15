package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import dev.comet.client.module.Module;
import dev.comet.client.setting.Setting;
import dev.comet.client.util.ChatUtil;

import java.util.List;

public class ResetCommand extends Command {
    public ResetCommand() { super("reset", "Resets a module's settings to defaults.", "<module>"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length != 1) return false;
        Module m = Args.module(args[0]);
        if (m == null) return true;
        m.getSettings().forEach(Setting::reset);
        ChatUtil.info("Reset %s.", m.getName());
        return true;
    }

    @Override
    public List<String> suggest(int index, String[] args) { return index == 0 ? Args.moduleNames() : List.of(); }
}
