package dev.comet.client.command.commands;

import dev.comet.client.CometClient;
import dev.comet.client.command.Command;
import dev.comet.client.module.modules.world.Pathfinder;
import dev.comet.client.util.ChatUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MineCommand extends Command {
    private static final List<String> ORES = List.of("coal", "copper", "iron", "gold", "redstone", "lapis",
            "diamond", "emerald", "quartz", "ancient_debris");

    public MineCommand() { super("mine", "Finds and mines blocks or ores using the Pathfinder.", "<ore|block...> [count] | stop"); }

    @Override
    public boolean execute(String[] args) {
        if (mc.player == null) return true;
        Pathfinder pathfinder = CometClient.get().modules().get(Pathfinder.class);
        if (args.length == 0) return false;
        if (args.length == 1 && args[0].equalsIgnoreCase("stop")) {
            if (pathfinder.isEnabled()) pathfinder.setEnabled(false);
            else ChatUtil.info("Not mining.");
            return true;
        }

        int count = 0;
        int end = args.length;
        if (end > 1 && args[end - 1].matches("\\d+")) count = Integer.parseInt(args[--end]);

        Set<Block> blocks = new LinkedHashSet<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < end; i++) {
            Set<Block> resolved = resolve(args[i].toLowerCase(Locale.ROOT));
            if (resolved.isEmpty()) {
                ChatUtil.error("Unknown block '%s'.", args[i]);
                return true;
            }
            blocks.addAll(resolved);
            names.add(args[i]);
        }
        String name = String.join(", ", names);
        if (!pathfinder.startMining(blocks, name, count)) {
            ChatUtil.error("No %s found in the loaded chunks.", name);
            return true;
        }
        ChatUtil.info(count > 0 ? "Mining %2$d %1$s." : "Mining %s.", name, count);
        return true;
    }

    /**
     * Resolves a name to blocks. Ore names ("diamond", "gold") match every variant
     * ({@code diamond_ore}, {@code deepslate_diamond_ore}, {@code nether_gold_ore}...);
     * anything else is taken as a block id ({@code obsidian}, {@code mymod:tin_ore}).
     */
    private static Set<Block> resolve(String name) {
        Set<Block> out = new LinkedHashSet<>();
        if (!name.contains(":")) {
            for (String id : List.of(name + "_ore", "deepslate_" + name + "_ore", "nether_" + name + "_ore")) {
                add(out, ResourceLocation.withDefaultNamespace(id));
            }
            if (!out.isEmpty()) return out;
        }
        ResourceLocation id = ResourceLocation.tryParse(name.contains(":") ? name : "minecraft:" + name);
        if (id != null) add(out, id);
        return out;
    }

    private static void add(Set<Block> out, ResourceLocation id) {
        BuiltInRegistries.BLOCK.getOptional(id).ifPresent(out::add);
    }

    @Override
    public List<String> suggest(int index, String[] args) {
        List<String> out = new ArrayList<>(ORES);
        if (index == 0) out.add("stop");
        return out;
    }
}
