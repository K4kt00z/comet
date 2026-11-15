package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import net.minecraft.world.phys.Vec3;

public class HClipCommand extends Command {
    public HClipCommand() { super("hclip", "Teleports you horizontally in the direction you face.", "<blocks>"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length != 1 || mc.player == null) return false;
        double d = Double.parseDouble(args[0]);
        Vec3 dir = Vec3.directionFromRotation(0, mc.player.getYRot()).scale(d);
        var v = mc.player.getVehicle() != null ? mc.player.getVehicle() : mc.player;
        v.setPos(v.getX() + dir.x, v.getY(), v.getZ() + dir.z);
        return true;
    }
}
