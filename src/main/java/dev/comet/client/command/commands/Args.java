package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.module.Module;

import java.util.ArrayList;
import java.util.List;

final class Args {
    private Args() {}

    static List<String> moduleNames() {
        List<String> l = new ArrayList<>();
        for (Module m : CometClient.get().modules().getAll()) l.add(m.getName().replace(" ", ""));
        return l;
    }

    static Module module(String name) {
        Module m = CometClient.get().modules().get(name);
        if (m == null) dev.comet.client.util.ChatUtil.error("No module named '%s'.", name);
        return m;
    }
}
