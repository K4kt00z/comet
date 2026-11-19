package dev.comet.client.module;

import dev.comet.client.module.modules.combat.*;
import dev.comet.client.module.modules.misc.*;
import dev.comet.client.module.modules.movement.*;
import dev.comet.client.module.modules.player.*;
import dev.comet.client.module.modules.render.*;
import dev.comet.client.module.modules.world.*;

import java.util.*;

public class ModuleManager {
    private final List<Module> modules = new ArrayList<>();
    private final Map<Class<? extends Module>, Module> byClass = new HashMap<>();

    public void init() {
        // Combat
        add(new KillAura());
        add(new TriggerBot());
        add(new Criticals());
        add(new Velocity());
        add(new AutoTotem());
        add(new AutoArmor());
        add(new AutoLog());
        add(new Backtrack());
        add(new AutoDodge());

        // Movement
        add(new Sprint());
        add(new Flight());
        add(new Speed());
        add(new Step());
        add(new NoFall());
        add(new Spider());
        add(new AirJump());
        add(new Jesus());
        add(new SafeWalk());
        add(new Parkour());
        add(new AutoWalk());
        add(new InventoryMove());
        add(new Blink());
        add(new FakeLag());
        add(new ElytraBoost());

        // Player
        add(new FastPlace());
        add(new FastBreak());
        add(new AutoTool());
        add(new AutoRespawn());
        add(new AutoEat());
        add(new AutoFish());
        add(new ChestStealer());
        add(new MiddleClickFriend());
        add(new Reach());
        add(new GhostHand());
        add(new PotionSpoof());
        add(new AutoTrade());
        add(new AutoFeed());

        // Render
        add(new Fullbright());
        add(new ESP());
        add(new BlockESP());
        add(new StorageESP());
        add(new Tracers());
        add(new XRay());
        add(new Nametags());
        add(new Zoom());
        add(new NoRender());
        add(new Breadcrumbs());
        add(new HudModule());
        add(new ClickGuiModule());

        // World
        add(new dev.comet.client.module.modules.world.Timer());
        add(new Nuker());
        add(new Scaffold());
        add(new Pathfinder());
        add(new AutoSmelt());
        add(new VillagerTrader());

        // Misc
        add(new AutoReconnect());
        add(new AntiAfk());
        add(new NameSpoof());
        add(new AntiPacket());
        add(new PacketLogger());

        modules.sort(Comparator.comparing(Module::getName));
    }

    private void add(Module module) {
        modules.add(module);
        byClass.put(module.getClass(), module);
    }

    public List<Module> getAll() { return Collections.unmodifiableList(modules); }

    public List<Module> getByCategory(Category category) {
        List<Module> list = new ArrayList<>();
        for (Module m : modules) if (m.getCategory() == category) list.add(m);
        return list;
    }

    public List<Module> getEnabled() {
        List<Module> list = new ArrayList<>();
        for (Module m : modules) if (m.isEnabled()) list.add(m);
        return list;
    }

    @SuppressWarnings("unchecked")
    public <T extends Module> T get(Class<T> clazz) { return (T) byClass.get(clazz); }

    public boolean isEnabled(Class<? extends Module> clazz) {
        Module m = byClass.get(clazz);
        return m != null && m.isEnabled();
    }

    public Module get(String name) {
        for (Module m : modules) {
            if (m.getName().equalsIgnoreCase(name) || m.getName().replace(" ", "").equalsIgnoreCase(name)) return m;
        }
        return null;
    }

    public void onKey(int key) {
        for (Module m : modules) if (m.getKey() == key) m.toggle();
    }

    public void tick() {
        for (Module m : modules) {
            if (m.isEnabled()) m.onTick();
        }
    }
}
