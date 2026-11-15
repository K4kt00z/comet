package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.command.Command;
import dev.comet.client.module.Module;
import dev.comet.client.module.modules.render.HudModule;
import dev.comet.client.util.ChatUtil;

public class PanicCommand extends Command {
    public PanicCommand() { super("panic", "Disables every module.", "", "disableall"); }

    @Override
    public boolean execute(String[] args) {
        int n = 0;
        for (Module m : CometClient.get().modules().getAll()) {
            if (m.isEnabled() && !(m instanceof HudModule)) { m.setEnabled(false); n++; }
        }
        ChatUtil.info("Disabled %d modules.", n);
        return true;
    }
}
