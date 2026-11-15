package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import dev.comet.client.util.ChatUtil;

public class ServerCommand extends Command {
    public ServerCommand() { super("server", "Shows information about the current server.", "", "info"); }

    @Override
    public boolean execute(String[] args) {
        if (mc.getConnection() == null) return true;
        var data = mc.getCurrentServer();
        if (data == null) ChatUtil.info("Singleplayer world.");
        else {
            ChatUtil.info("Address: %s", data.ip);
            ChatUtil.info("Version: %s", data.version.getString());
        }
        ChatUtil.info("Brand: %s", String.valueOf(mc.getConnection().serverBrand()));
        ChatUtil.info("Players: %d", mc.getConnection().getOnlinePlayers().size());
        var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        if (info != null) ChatUtil.info("Ping: %dms", info.getLatency());
        return true;
    }
}
