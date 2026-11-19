package dev.comet.client.command;

import dev.comet.client.CometClient;
import dev.comet.client.command.commands.*;
import dev.comet.client.util.ChatUtil;

import java.util.*;

public class CommandManager {
    private static String prefix = ".";
    private final List<Command> commands = new ArrayList<>();

    public void init() {
        commands.add(new HelpCommand());
        commands.add(new ToggleCommand());
        commands.add(new BindCommand());
        commands.add(new SettingCommand());
        commands.add(new ModulesCommand());
        commands.add(new FriendCommand());
        commands.add(new ConfigCommand());
        commands.add(new PrefixCommand());
        commands.add(new VClipCommand());
        commands.add(new HClipCommand());
        commands.add(new DrawnCommand());
        commands.add(new PanicCommand());
        commands.add(new ResetCommand());
        commands.add(new SayCommand());
        commands.add(new ServerCommand());
        commands.add(new CoordsCommand());
        commands.add(new DismountCommand());
        commands.add(new GuiCommand());
        commands.add(new GotoCommand());
        commands.add(new MineCommand());
        commands.add(new SmeltCommand());
        commands.add(new TradeCommand());
        commands.sort(Comparator.comparing(Command::getName));
    }

    public static String getPrefix() { return prefix; }
    public static void setPrefix(String p) { prefix = p; }

    public List<Command> getAll() { return Collections.unmodifiableList(commands); }

    public Command get(String label) {
        for (Command c : commands) if (c.matches(label)) return c;
        return null;
    }

    public void dispatch(String input) {
        String[] parts = input.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            ChatUtil.error("Type %shelp for a list of commands.", prefix);
            return;
        }
        Command cmd = get(parts[0]);
        if (cmd == null) {
            // ".<module>" toggles a module directly, like ".flight"
            var module = CometClient.get().modules().get(parts[0]);
            if (module != null && parts.length == 1) {
                module.toggle();
                return;
            }
            ChatUtil.error("Unknown command '%s'. Type %shelp.", parts[0], prefix);
            return;
        }
        String[] args = Arrays.copyOfRange(parts, 1, parts.length);
        try {
            if (!cmd.execute(args)) ChatUtil.error("Usage: %s%s %s", prefix, cmd.getName(), cmd.getUsage());
        } catch (Exception e) {
            ChatUtil.error("Error running command: %s", e.getMessage());
            CometClient.LOG.error("Command {} failed", cmd.getName(), e);
        }
    }

    /** Completions for partially typed input (without the prefix). */
    public List<String> complete(String input) {
        String[] parts = input.split(" ", -1);
        List<String> out = new ArrayList<>();
        if (parts.length == 1) {
            String start = parts[0].toLowerCase(Locale.ROOT);
            for (Command c : commands) if (c.getName().startsWith(start)) out.add(c.getName());
            return out;
        }
        Command cmd = get(parts[0]);
        if (cmd == null) return out;
        String[] args = Arrays.copyOfRange(parts, 1, parts.length);
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        for (String s : cmd.suggest(args.length - 1, args)) {
            if (s.toLowerCase(Locale.ROOT).startsWith(last)) out.add(s);
        }
        return out;
    }
}
