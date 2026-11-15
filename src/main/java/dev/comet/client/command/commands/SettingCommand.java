package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import dev.comet.client.module.Module;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.Setting;
import dev.comet.client.util.ChatUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SettingCommand extends Command {
    public SettingCommand() { super("set", "Views or changes module settings.", "<module> [setting] [value]", "setting", "s"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length < 1) return false;
        Module m = Args.module(args[0]);
        if (m == null) return true;
        if (args.length == 1) {
            ChatUtil.info("%s settings:", m.getName());
            for (Setting<?> s : m.getSettings()) ChatUtil.info("  %s = %s  (%s)", s.getName().replace(" ", ""), s.displayValue(), s.getDescription());
            return true;
        }
        Setting<?> s = m.getSetting(args[1]);
        if (s == null) { ChatUtil.error("%s has no setting '%s'.", m.getName(), args[1]); return true; }
        if (args.length == 2) {
            ChatUtil.info("%s.%s = %s", m.getName(), s.getName(), s.displayValue());
            return true;
        }
        String value = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        if (value.equalsIgnoreCase("reset")) s.reset();
        else if (!s.parse(value)) {
            if (s instanceof EnumSetting<?> e) {
                List<String> names = new ArrayList<>();
                for (Enum<?> c : e.getConstants()) names.add(c.name().toLowerCase());
                ChatUtil.error("Invalid value. Options: %s", String.join(", ", names));
            } else ChatUtil.error("Invalid value '%s'.", value);
            return true;
        }
        ChatUtil.info("Set %s.%s to %s.", m.getName(), s.getName(), s.displayValue());
        return true;
    }

    @Override
    public List<String> suggest(int index, String[] args) {
        if (index == 0) return Args.moduleNames();
        var m = dev.comet.client.CometClient.get().modules().get(args[0]);
        if (m == null) return List.of();
        if (index == 1) {
            List<String> l = new ArrayList<>();
            for (Setting<?> s : m.getSettings()) l.add(s.getName().replace(" ", ""));
            return l;
        }
        if (index == 2) {
            Setting<?> s = m.getSetting(args[1]);
            if (s instanceof EnumSetting<?> e) {
                List<String> l = new ArrayList<>();
                for (Enum<?> c : e.getConstants()) l.add(c.name().toLowerCase());
                return l;
            }
            if (s instanceof dev.comet.client.setting.BoolSetting) return List.of("true", "false");
        }
        return List.of();
    }
}
