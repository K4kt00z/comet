package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.command.Command;
import dev.comet.client.util.ChatUtil;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Stream;

public class ConfigCommand extends Command {
    public ConfigCommand() { super("config", "Saves, loads and lists config profiles.", "<save|load|list> [name]", "cfg", "profile"); }

    @Override
    public boolean execute(String[] args) {
        var cfg = CometClient.get().config();
        if (args.length == 0) return false;
        switch (args[0].toLowerCase()) {
            case "save" -> {
                String name = args.length > 1 ? args[1] : cfg.getProfile();
                cfg.setProfile(name);
                cfg.save(name);
                ChatUtil.info("Saved profile '%s'.", name);
            }
            case "load" -> {
                if (args.length < 2) return false;
                cfg.save();
                if (cfg.load(args[1])) ChatUtil.info("Loaded profile '%s'.", args[1]);
                else ChatUtil.error("Profile '%s' not found.", args[1]);
            }
            case "list" -> {
                try (Stream<java.nio.file.Path> s = Files.list(cfg.getDirectory())) {
                    List<String> names = s.map(p -> p.getFileName().toString())
                            .filter(n -> n.endsWith(".json")).map(n -> n.substring(0, n.length() - 5)).toList();
                    ChatUtil.info("Profiles: %s (current: %s)", String.join(", ", names), cfg.getProfile());
                } catch (IOException e) {
                    ChatUtil.error("No profiles saved yet.");
                }
            }
            case "folder" -> net.minecraft.Util.getPlatform().openFile(cfg.getDirectory().toFile());
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> suggest(int index, String[] args) {
        return index == 0 ? List.of("save", "load", "list", "folder") : List.of();
    }
}
