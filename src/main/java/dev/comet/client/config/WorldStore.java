package dev.comet.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.comet.client.CometClient;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Data tied to a particular world rather than to a config profile, such as block
 * positions, stored in {@code .minecraft/comet/worlds.json}. Entries are keyed by
 * server address (or singleplayer save folder) plus dimension, and each feature keeps
 * its own section inside an entry.
 */
public final class WorldStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file = FMLPaths.GAMEDIR.get().resolve("comet").resolve("worlds.json");
    private JsonObject root;

    /**
     * Identifies the world the player is in, e.g. {@code server:play.example.net/minecraft:overworld}
     * or {@code local:New World/minecraft:the_nether}; null when not in a world.
     */
    public static String currentKey() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        String world;
        if (mc.getSingleplayerServer() != null) {
            Path save = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            world = "local:" + save.getFileName();
        } else if (mc.getCurrentServer() != null) {
            world = "server:" + mc.getCurrentServer().ip.toLowerCase(Locale.ROOT);
        } else {
            return null;
        }
        return world + "/" + mc.level.dimension().location();
    }

    /** A copy of the {@code section} saved for {@code worldKey}, or null if there is none. */
    public synchronized JsonObject get(String worldKey, String section) {
        JsonObject world = root().getAsJsonObject(worldKey);
        JsonElement data = world == null ? null : world.get(section);
        return data != null && data.isJsonObject() ? data.getAsJsonObject().deepCopy() : null;
    }

    /** Saves {@code data} as the {@code section} for {@code worldKey}; null removes it. Writes to disk immediately. */
    public synchronized void put(String worldKey, String section, JsonObject data) {
        JsonObject world = root().getAsJsonObject(worldKey);
        if (world == null) {
            if (data == null) return;
            world = new JsonObject();
            root.add(worldKey, world);
        }
        if (data == null) world.remove(section);
        else world.add(section, data.deepCopy());
        if (world.isEmpty()) root.remove(worldKey);
        write();
    }

    private JsonObject root() {
        if (root != null) return root;
        root = new JsonObject();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                JsonElement e = JsonParser.parseReader(r);
                if (e.isJsonObject()) root = e.getAsJsonObject();
            } catch (Exception e) {
                CometClient.LOG.error("Failed to read {}", file, e);
            }
        }
        return root;
    }

    private void write() {
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) {
                GSON.toJson(root, w);
            }
        } catch (IOException e) {
            CometClient.LOG.error("Failed to write {}", file, e);
        }
    }

    /** Block position as {@code "x y z"}, the format used in saved sections. */
    public static String writePos(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    /** Reads a position written by {@link #writePos}; null if missing or malformed. */
    public static BlockPos readPos(JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) return null;
        String[] parts = e.getAsString().trim().split("\\s+");
        if (parts.length != 3) return null;
        try {
            return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
