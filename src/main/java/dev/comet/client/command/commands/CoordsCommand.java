package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import dev.comet.client.util.ChatUtil;

public class CoordsCommand extends Command {
    public CoordsCommand() { super("coords", "Copies your coordinates to the clipboard.", "", "pos"); }

    @Override
    public boolean execute(String[] args) {
        if (mc.player == null) return true;
        String s = String.format("%d %d %d", mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ());
        mc.keyboardHandler.setClipboard(s);
        ChatUtil.info("Copied %s to clipboard.", s);
        return true;
    }
}
