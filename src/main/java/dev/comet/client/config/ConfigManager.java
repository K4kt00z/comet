package dev.comet.client.config;

import com.google.gson.*;
import dev.comet.client.CometClient;
import dev.comet.client.command.CommandManager;
import dev.comet.client.gui.ClickGuiScreen;
import dev.comet.client.module.Module;
import dev.comet.client.setting.Setting;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Persists modules (state, keybind, settings), friends, the command prefix and
 * click GUI panel positions to {@code .minecraft/comet/<profile>.json}.
 */
public class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path dir = FMLPaths.GAMEDIR.get().resolve("comet");
    private String profile = "default";

    public Path getDirectory() { return dir; }
    public String getProfile() { return profile; }

    public void setProfile(String profile) { this.profile = profile; }

    private Path file(String name) { return dir.resolve(name + ".json"); }

    public synchronized void save() { save(profile); }

    public synchronized void save(String name) {
        if (!CometClient.get().isLoaded()) return;
        JsonObject root = new JsonObject();
        root.addProperty("prefix", CommandManager.getPrefix());

        JsonObject modules = new JsonObject();
        for (Module m : CometClient.get().modules().getAll()) {
            JsonObject obj = new JsonObject();
            obj.addProperty("enabled", m.isEnabled());
            obj.addProperty("key", m.getKey());
            obj.addProperty("visible", m.isVisible());
            JsonObject settings = new JsonObject();
            for (Setting<?> s : m.getSettings()) settings.add(s.getName(), s.toJson());
            obj.add("settings", settings);
            modules.add(m.getName(), obj);
        }
        root.add("modules", modules);

        JsonArray friends = new JsonArray();
        CometClient.get().friends().getAll().forEach(friends::add);
        root.add("friends", friends);
        root.add("gui", ClickGuiScreen.savePositions());

        try {
            Files.createDirectories(dir);
            try (Writer w = Files.newBufferedWriter(file(name))) {
                GSON.toJson(root, w);
            }
            Files.writeString(dir.resolve("profile.txt"), profile);
        } catch (IOException e) {
            CometClient.LOG.error("Failed to save config", e);
        }
    }

    public void load() {
        try {
            Path p = dir.resolve("profile.txt");
            if (Files.exists(p)) profile = Files.readString(p).trim();
        } catch (IOException ignored) {
        }
        if (!load(profile)) applyDefaults();
    }

    /** First run defaults: show the HUD and bind the click GUI to right shift. */
    private void applyDefaults() {
        var mods = CometClient.get().modules();
        mods.get(dev.comet.client.module.modules.render.HudModule.class).setEnabled(true);
        mods.get(dev.comet.client.module.modules.render.ClickGuiModule.class).setKey(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    public boolean load(String name) {
        Path f = file(name);
        if (!Files.exists(f)) return false;
        try (Reader r = Files.newBufferedReader(f)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            if (root.has("prefix")) CommandManager.setPrefix(root.get("prefix").getAsString());

            JsonObject modules = root.has("modules") ? root.getAsJsonObject("modules") : new JsonObject();
            for (Map.Entry<String, JsonElement> entry : modules.entrySet()) {
                Module m = CometClient.get().modules().get(entry.getKey());
                if (m == null || !entry.getValue().isJsonObject()) continue;
                JsonObject obj = entry.getValue().getAsJsonObject();
                if (obj.has("settings")) {
                    JsonObject settings = obj.getAsJsonObject("settings");
                    for (Setting<?> s : m.getSettings()) {
                        if (settings.has(s.getName())) {
                            try {
                                s.fromJson(settings.get(s.getName()));
                            } catch (Exception e) {
                                CometClient.LOG.warn("Bad value for {}.{}", m.getName(), s.getName());
                            }
                        }
                    }
                }
                if (obj.has("key")) m.setKey(obj.get("key").getAsInt());
                if (obj.has("visible")) m.setVisible(obj.get("visible").getAsBoolean());
                if (obj.has("enabled")) m.setEnabled(obj.get("enabled").getAsBoolean());
            }

            CometClient.get().friends().clear();
            if (root.has("friends")) {
                for (JsonElement e : root.getAsJsonArray("friends")) CometClient.get().friends().add(e.getAsString());
            }
            if (root.has("gui")) ClickGuiScreen.loadPositions(root.getAsJsonObject("gui"));
            profile = name;
            return true;
        } catch (Exception e) {
            CometClient.LOG.error("Failed to load config {}", name, e);
            return false;
        }
    }
}
