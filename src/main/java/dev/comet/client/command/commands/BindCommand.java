package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import dev.comet.client.module.Module;
import dev.comet.client.util.ChatUtil;
import dev.comet.client.util.KeyUtil;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class BindCommand extends Command {
    public BindCommand() { super("bind", "Binds a module to a key.", "<module> <key|none>", "b"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length < 2) return false;
        Module m = Args.module(args[0]);
        if (m == null) return true;
        int key = KeyUtil.parse(args[1]);
        if (key == GLFW.GLFW_KEY_UNKNOWN) { ChatUtil.error("Unknown key '%s'.", args[1]); return true; }
        m.setKey(key);
        ChatUtil.info("Bound %s to %s.", m.getName(), KeyUtil.name(key));
        return true;
    }

    @Override
    public List<String> suggest(int index, String[] args) { return index == 0 ? Args.moduleNames() : List.of(); }
}
