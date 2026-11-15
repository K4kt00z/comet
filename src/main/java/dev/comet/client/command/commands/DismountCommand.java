package dev.comet.client.command.commands;

import dev.comet.client.command.Command;

public class DismountCommand extends Command {
    public DismountCommand() { super("dismount", "Dismounts you from your vehicle client-side.", ""); }

    @Override
    public boolean execute(String[] args) {
        if (mc.player != null) mc.player.stopRiding();
        return true;
    }
}
