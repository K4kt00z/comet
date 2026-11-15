package dev.comet.client.command.commands;

import dev.comet.client.command.Command;

public class VClipCommand extends Command {
    public VClipCommand() { super("vclip", "Teleports you vertically.", "<blocks>"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length != 1 || mc.player == null) return false;
        double d = Double.parseDouble(args[0]);
        var v = mc.player.getVehicle() != null ? mc.player.getVehicle() : mc.player;
        v.setPos(v.getX(), v.getY() + d, v.getZ());
        return true;
    }
}
