package dev.comet.client.command;

import net.minecraft.client.Minecraft;

import java.util.List;

public abstract class Command {
    protected static final Minecraft mc = Minecraft.getInstance();

    private final String name;
    private final String description;
    private final String usage;
    private final List<String> aliases;

    protected Command(String name, String description, String usage, String... aliases) {
        this.name = name;
        this.description = description;
        this.usage = usage;
        this.aliases = List.of(aliases);
    }

    /**
     * @return false to print the usage string
     */
    public abstract boolean execute(String[] args);

    /** Suggestions for the argument at {@code index} (0 based). */
    public List<String> suggest(int index, String[] args) { return List.of(); }

    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getUsage() { return usage; }
    public List<String> getAliases() { return aliases; }

    public boolean matches(String label) {
        if (name.equalsIgnoreCase(label)) return true;
        for (String a : aliases) if (a.equalsIgnoreCase(label)) return true;
        return false;
    }
}
