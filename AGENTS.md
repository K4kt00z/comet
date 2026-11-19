# AGENTS.md

Guidance for AI agents and contributors working on **Comet Client**, a client-side
utility mod for NeoForge 1.21.1 (Java 21, Mojang mappings + Parchment).

## Build and verify

```sh
./gradlew compileJava    # fast check; run after every change
./gradlew build          # jar in build/libs/
./gradlew runServer      # dev server (needs run/eula.txt with eula=true)
./gradlew runClient -PquickPlay=localhost   # dev client that joins it
```

A change is not done until `./gradlew compileJava` passes. Mixin mistakes only show
up at runtime: if you add or change a mixin, launch the client and check the log
for `Mixin apply failed` / `InvalidInjectionException`.

Decompiled Minecraft sources are in `build/moddev/artifacts/neoforge-*-sources.jar`.
Check real method names and signatures there instead of guessing; 1.21.1 APIs differ
from older versions. The sources jar shows NeoForge's own access transformers, so a
field that looks `public` there may still be private at compile time.

## Layout

| Path | What lives there |
|---|---|
| `CometClient.java` | `@Mod` entry point, owns the managers |
| `ClientEvents.java` | global tick, keybind and chat-command listeners |
| `module/` | `Module`, `Category`, `ModuleManager` |
| `module/modules/<category>/` | one class per module |
| `setting/` | `BoolSetting`, `NumberSetting`, `EnumSetting`, `ColorSetting`, `StringSetting` |
| `command/`, `command/commands/` | command system and one class per command |
| `gui/` | `ClickGuiScreen`, `HudRenderer` |
| `config/` | JSON profiles (`ConfigManager`), `FriendManager`, and `WorldStore` for per-world data such as block positions |
| `event/` | `PacketEvent.Send` / `PacketEvent.Receive` (cancellable) |
| `pathing/` | `PathFinder` (A* search), `Goal`, `PathNode`, `BlockScanner`; driven by the `Pathfinder` module |
| `mixin/` | mixins and accessors, listed in `src/main/resources/comet.mixins.json` |
| `util/` | `ChatUtil`, `InvUtil`, `PlayerUtil`, `RenderUtil`, `KeyUtil`, `TpsTracker`, `ContainerAccess` (walk to and open chests/villagers for errand modules) |

All Java code is under `src/main/java/dev/comet/client/`.

## Adding features

Use the **`new-feature`** skill (`.claude/skills/new-feature/SKILL.md`) for any new
module, command, setting type or mixin. It has the templates and checklists. The
rules below are the short version.

### Conventions

- **Naming.** Module display names are Title Case with spaces (`"Auto Totem"`); the
  class is the same in PascalCase (`AutoTotem`). Command names are lowercase single
  words. Setting names are Title Case (`"Smart Delay"`).
- **Descriptions** are one sentence, start with a verb or noun phrase and end with
  a period: `"Automatically attacks entities around you."`
- **Settings** are `private final` fields declared above the constructor, created
  with the `Module` helpers (`bool`, `number`, `mode`, `color`, `string`). Use
  `.visibleWhen(() -> this.other.get())` for settings that only matter in one mode.
  Never rename a setting casually: names are the keys in saved configs.
- **Ticking vs events.** Per-tick logic goes in `onTick()` (only called in-game, so
  `mc.player` and `mc.level` are non-null). Anything else uses `@SubscribeEvent`
  methods on the module; they are registered only while the module is enabled.
  Event handlers and `onDisable()` must null-check `mc.player`.
- **Clean up.** Anything a module changes outside itself (key states, options,
  attributes, abilities, effects) must be restored in `onDisable()`.
- **Packets.** Use `PacketEvent`. `Receive` runs on the netty thread: don't touch
  the world there, set a flag and act in `onTick()`.
- **Reuse the utils** instead of re-implementing: `ChatUtil` for chat output,
  `InvUtil` for inventory clicks and slot maths, `PlayerUtil` for rotations and
  movement, `RenderUtil` for world rendering, `TargetUtil` for combat targets.
- **Static `INSTANCE`** fields exist only on modules a mixin needs to reach
  (`XRay`, `Timer`, `SafeWalk`, `NoRender`, `ClickGuiModule`, `NameSpoof`). Everything else uses
  `CometClient.get().modules().get(Foo.class)`.
- **Mixins** are named `<Target>Mixin` (or `<Target>Accessor`). Every injected
  method and accessor is prefixed `comet$`. Keep logic in the module; the mixin only
  calls it.
- **Access transformers** go in `src/main/resources/META-INF/accesstransformer.cfg`.
  Prefer an AT over reflection or an accessor mixin for plain fields.
- **Style:** 4-space indent, braces on the same line, no unused imports, Javadoc on
  any class or method whose purpose isn't obvious from its name.
- **Originality:** write new code. Don't copy source, assets or text from other
  clients (Meteor, etc.), even though features may be similar.

### When you add a feature, also

1. Register it (`ModuleManager#init` or `CommandManager#init`).
2. Update the tables and counts in `README.md`.
3. Run `./gradlew compileJava`.

## Git

- Commit messages: imperative summary line under ~70 chars, blank line, body
  explaining what and why.
- Don't commit `run/`, `build/` or IDE files (already in `.gitignore`).
