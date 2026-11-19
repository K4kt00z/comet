package dev.comet.client;

import dev.comet.client.command.CommandManager;
import dev.comet.client.config.ConfigManager;
import dev.comet.client.config.FriendManager;
import dev.comet.client.config.WorldStore;
import dev.comet.client.gui.HudRenderer;
import dev.comet.client.module.ModuleManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(value = CometClient.MOD_ID, dist = Dist.CLIENT)
public class CometClient {
    public static final String MOD_ID = "comet";
    public static final String NAME = "Comet";
    public static final String VERSION = "0.1.0";
    public static final Logger LOG = LoggerFactory.getLogger(NAME);

    private static CometClient instance;

    private final ModuleManager modules = new ModuleManager();
    private final CommandManager commands = new CommandManager();
    private final FriendManager friends = new FriendManager();
    private final WorldStore worlds = new WorldStore();
    private final ConfigManager config = new ConfigManager();
    private boolean loaded;

    public CometClient(IEventBus modBus) {
        instance = this;
        modBus.addListener(this::onClientSetup);
        modBus.addListener(HudRenderer::registerLayers);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        modules.init();
        commands.init();
        config.load();
        NeoForge.EVENT_BUS.register(new ClientEvents());
        NeoForge.EVENT_BUS.register(new dev.comet.client.util.TpsTracker());
        Runtime.getRuntime().addShutdownHook(new Thread(config::save, "Comet config save"));
        loaded = true;
        LOG.info("{} {} loaded with {} modules and {} commands", NAME, VERSION,
                modules.getAll().size(), commands.getAll().size());
    }

    public static CometClient get() { return instance; }

    public ModuleManager modules() { return modules; }
    public CommandManager commands() { return commands; }
    public FriendManager friends() { return friends; }
    public ConfigManager config() { return config; }
    public WorldStore worlds() { return worlds; }
    public boolean isLoaded() { return loaded; }
}
