# Comet Client

A client-side utility mod for **NeoForge 1.21.1**, inspired by the feature set of
utility clients such as Meteor Client (which targets Fabric). Comet is an independent
implementation written from scratch for NeoForge. It is not affiliated with the
Meteor project and contains none of its code or assets.

> Many servers forbid modules like Kill Aura, Flight or XRay or they can ban mods altogether. Use them in
> singleplayer, on your own servers, or where the rules allow them.

## Features

- **60 modules** in six categories, each with its own settings
- **Click GUI** (right shift by default): drag panels, left-click to toggle,
  right-click to expand settings, type to search, bind keys inline
- **HUD**: watermark, module list (rainbow, accent or category colours), FPS, ping,
  server TPS, speed, coordinates with nether/overworld conversion, facing, armor
- **Commands** with a `.` prefix and tab completion in chat
- **Profiles**: everything is saved to `.minecraft/comet/<profile>.json`
- **Friends**: combat modules ignore friends, and ESP/Nametags colour them

### Modules

| Category | Modules |
|---|---|
| Combat | Kill Aura, Trigger Bot, Criticals, Velocity, Auto Totem, Auto Armor, Auto Log, Auto Dodge, Backtrack |
| Movement | Sprint, Flight, Speed, Step, No Fall, Spider, Air Jump, Jesus, Safe Walk, Parkour, Auto Walk, Inventory Move, Blink, Fake Lag, Elytra Boost |
| Player | Fast Place, Fast Break, Auto Tool, Auto Respawn, Auto Eat, Auto Fish, Chest Stealer, Middle Click Friend, Reach, Ghost Hand, Potion Spoof, Auto Trade, Auto Feed |
| Render | Fullbright, ESP (box/filled/glow), Block ESP, Storage ESP, Tracers, XRay (vanilla and modded ores), Nametags, Zoom, No Render, Breadcrumbs, HUD, Click GUI |
| World | Timer, Nuker, Scaffold, Pathfinder, Auto Smelt, Villager Trader |
| Misc | Auto Reconnect, Anti AFK, Name Spoof, Anti Packet, Packet Logger |

### Commands

| Command | Description |
|---|---|
| `.help [command]` | List commands |
| `.toggle <module> [on\|off]` / `.<module>` | Toggle a module |
| `.bind <module> <key\|none>` | Bind a key (`r`, `rshift`, `f6`...) |
| `.set <module> [setting] [value\|reset]` | View or change settings |
| `.modules` | List modules by category |
| `.friend <add\|remove\|list\|clear> [name]` | Manage friends |
| `.config <save\|load\|list\|folder> [name]` | Config profiles |
| `.prefix <prefix>` | Change the command prefix |
| `.vclip <n>` / `.hclip <n>` | Teleport vertically or forwards |
| `.drawn <module>` | Hide or show a module in the HUD list |
| `.reset <module>` | Reset a module's settings |
| `.panic` | Disable every module |
| `.say <msg>` | Send a message that starts with the prefix |
| `.goto <x> <y> <z>` / `.goto <x> <z>` | Walk somewhere with the Pathfinder (`~` for relative coordinates) |
| `.goto follow <player>` / `.goto stop` | Follow a player, or stop pathing |
| `.mine <ore\|block...> [count]` / `.mine stop` | Find and mine ores (`diamond`, `iron`...) or any block id |
| `.smelt <input\|output\|furnace>` | Mark the chest or furnace you're looking at for Auto Smelt |
| `.smelt <start\|stop\|clear\|info>` | Run, stop, reset or show the Auto Smelt setup |
| `.trade <input\|output\|villager>` | Mark the chest or villager you're looking at for Villager Trader |
| `.trade <start\|stop\|clear\|info>` | Run, stop, reset or show the Villager Trader setup |
| `.server`, `.coords`, `.dismount`, `.gui` | Utilities |

### Pathfinder

`.goto` plans a route with an incremental A* search (spread over several ticks so
the game doesn't freeze) and walks it for you: it walks and sprints in eight
directions, jumps up blocks, drops down ledges, swims and climbs ladders and vines,
and avoids lava, fire, cactus and similar hazards. With **Break Blocks** on it also
tunnels through or digs down, switching to the best hotbar tool, but never opens a
hole that would let in water, lava or falling sand. With **Place Blocks** on it
bridges across gaps (sneaking, so it can't slip off) and pillars straight up, using
only the item ids in the **Blocks** setting (dirt, cobblestone, netherrack and other
common stone by default); if it runs out mid-route it finds another way. Goals beyond
the loaded chunks are reached in legs: it walks as close as it can, then plans again.

`.mine` scans the loaded chunks for the requested blocks, tunnels to the nearest
one, mines it, picks up the drop and moves on to the next, until it has mined
`count` blocks or none are left nearby. Ore names cover every variant: `.mine gold`
mines gold, deepslate gold and nether gold ore. Mining always breaks blocks, even
when Break Blocks is off.

### Auto Smelt

Look at the chest with your ores and type `.smelt input`, look at the chest for the
results and type `.smelt output` (optional: defaults to the input chest), then
`.smelt start`. Auto Smelt takes the ores (the **Inputs** setting: raw iron, gold and
copper, the ore blocks and ancient debris) and enough fuel (the **Fuels** setting) from
the input chest. It shares them between the furnaces, adds just enough fuel to each,
and waits. Then it collects the results, puts them in the output chest and repeats
until the input chest is empty, finally returning any fuel it didn't use. It uses
every furnace and blast furnace within **Furnace Range**, unless you mark specific
ones with `.smelt furnace`. It walks with the Pathfinder but never breaks or places
blocks on these trips.

The marked chests and furnaces are saved in `.minecraft/comet/worlds.json`, separately
for each server (or singleplayer world) and dimension, so every base keeps its own
setup across restarts.

### Villager Trader

Mark a chest of trade goods with `.trade input` and a chest for the proceeds with
`.trade output` (optional: defaults to the input chest), then `.trade start`. It takes
goods from the input chest, walks to each villager in **Villager Range** (or only the
ones you marked with `.trade villager`) and makes every trade it can until the
villager is out of stock or the goods run out. Then it stores what it got, refills
from the chest and goes round again. It only trades away the **Pay Items** (paper,
crops, string, coal...), and only makes trades whose result is in **Buy Items**
(emeralds by default; clear it to allow any). After the first round it only fetches
goods some villager actually wants, and at the end it returns unused goods to the
input chest. The setup is saved per world like Auto Smelt's.

## Building

Requires Java 21.

```sh
./gradlew build        # jar in build/libs/
./gradlew runClient    # launch a dev client
./gradlew runServer    # launch a dev server (accept the EULA in run/eula.txt first)
./gradlew runClient -PquickPlay=localhost   # launch and join that server
```

Put `build/libs/comet-<version>.jar` in the `mods` folder of a NeoForge 21.1.x instance.

## Project layout

```
src/main/java/dev/comet/client/
├── CometClient.java        mod entry point
├── ClientEvents.java       ticking, keybinds, chat command interception
├── module/                 Module base class, categories, manager
│   └── modules/<category>/ the modules
├── setting/                bool, number, enum, colour and string settings
├── command/                command system and commands
├── gui/                    click GUI and HUD
├── config/                 JSON profiles, friends and per-world data
├── event/                  PacketEvent (send/receive, cancellable)
├── pathing/                A* path finder and goals used by the Pathfinder module
├── mixin/                  hooks into vanilla code
└── util/                   render, inventory, player, chat helpers
```

### Writing a module

```java
public class MyModule extends Module {
    private final NumberSetting speed = number("Speed", "How fast.", 1, 0, 5, 0.1);

    public MyModule() { super("My Module", "Does something.", Category.MISC); }

    @Override
    public void onTick() { /* runs every tick while enabled */ }

    @SubscribeEvent // registered on the NeoForge bus only while the module is enabled
    public void onPacket(PacketEvent.Receive event) { }
}
```

Then register it in `ModuleManager#init`.

## License

GPL-3.0-only
