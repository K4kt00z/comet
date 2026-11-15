package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.command.Command;
import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.util.ChatUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class ModulesCommand extends Command {
    public ModulesCommand() { super("modules", "Lists all modules.", "", "mods", "list"); }

    @Override
    public boolean execute(String[] args) {
        for (Category c : Category.values()) {
            MutableComponent line = Component.literal(c.displayName + ": ").withStyle(s -> s.withColor(c.color));
            boolean first = true;
            for (Module m : CometClient.get().modules().getByCategory(c)) {
                if (!first) line.append(Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY));
                line.append(Component.literal(m.getName()).withStyle(m.isEnabled() ? ChatFormatting.GREEN : ChatFormatting.GRAY));
                first = false;
            }
            ChatUtil.send(line);
        }
        return true;
    }
}
