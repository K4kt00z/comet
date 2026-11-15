package dev.comet.client.command.commands;

import dev.comet.client.ClientEvents;
import dev.comet.client.command.Command;

public class GuiCommand extends Command {
    public GuiCommand() { super("gui", "Opens the click GUI.", "", "clickgui"); }

    @Override
    public boolean execute(String[] args) {
        // Opening a screen from chat has to happen after the chat screen closes.
        mc.tell(ClientEvents::openClickGui);
        return true;
    }
}
