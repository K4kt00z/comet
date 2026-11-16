---
name: new-feature
description: Add a new feature to Comet Client in the project's standard format - a module, a chat command, a setting type, or a mixin/access transformer. Use whenever the user asks to add, create or implement a module, hack, command, setting, hook or other feature in this repo.
---

# Adding a feature to Comet Client

Read `AGENTS.md` first if you haven't this session. This skill gives the exact shape
each kind of feature takes so every file looks the same.

## 0. Before writing code

1. Decide what kind of feature it is: **module**, **command**, **setting type** or
   **mixin**. Many modules need a mixin or AT too.
2. Look at one or two existing files of the same kind and match them.
3. Check vanilla APIs in the decompiled sources rather than guessing:
   ```sh
   SRC=$(mktemp -d) && unzip -q -o build/moddev/artifacts/neoforge-*-sources.jar -d "$SRC"
   grep -n "methodName" "$SRC"/net/minecraft/path/To/Class.java
   ```
   (If `build/moddev` is missing, run `./gradlew compileJava` once.)

## 1. Module

**File:** `src/main/java/dev/comet/client/module/modules/<category>/<ClassName>.java`
where `<category>` is `combat`, `movement`, `player`, `render`, `world` or `misc`.

```java
package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.BoolSetting;
import dev.comet.client.setting.EnumSetting;
import dev.comet.client.setting.NumberSetting;

public class HighJump extends Module {
    public enum Mode { VELOCITY, BOOST }

    private final EnumSetting<Mode> mode = mode("Mode", "How the jump is boosted.", Mode.VELOCITY);
    private final NumberSetting height = number("Height", "Jump velocity.", 0.6, 0.42, 3, 0.01);
    private final BoolSetting onlySneaking = bool("Only Sneaking", "Only boost while sneaking.", false)
            .visibleWhen(() -> this.mode.is(Mode.BOOST));

    public HighJump() { super("High Jump", "Makes you jump higher.", Category.MOVEMENT); }

    @Override
    public void onTick() {
        // mc.player and mc.level are guaranteed non-null here
    }

    @Override
    protected void onDisable() {
        if (mc.player == null) return;
        // restore anything this module changed
    }

    @Override public String getInfo() { return mode.displayValue(); }
}
```

Order inside the class, always:
1. nested enums / records
2. `public static ... INSTANCE` (only if a mixin needs it; assign it in the constructor)
3. settings (`private final`, or `public final` only if a mixin/GUI reads them)
4. other state fields
5. constructor - one line `super(...)` when it fits
6. `onEnable` / `onDisable`
7. `onTick`
8. `@SubscribeEvent` handlers
9. helpers
10. `getInfo` (short HUD suffix: mode, count or value; return `null` for none)

Setting helpers and argument order:

| Helper | Signature |
|---|---|
| `bool` | `(name, description, default)` |
| `number` | `(name, description, default, min, max, step)` - step `1` shows integers |
| `mode` | `(name, description, defaultEnumConstant)` - enum constants in `UPPER_SNAKE`, shown prettified |
| `color` | `(name, description, 0xAARRGGBB)` |
| `string` | `(name, description, default)` |

Events: annotate instance methods with `@SubscribeEvent`. They are registered only
while the module is enabled; no manual registration. Common ones:
- `PacketEvent.Send` / `PacketEvent.Receive` (cancel with `event.setCanceled(true)`;
  `Receive` is on the netty thread, so defer world changes to `onTick`)
- `RenderLevelStageEvent` at `Stage.AFTER_WEATHER` with
  `RenderUtil.begin(event.getPoseStack())` ... `RenderUtil.end()` (or
  `beginFilled`/`endFilled` for filled boxes)
- `InputEvent.Key`, `InputEvent.InteractionKeyMappingTriggered`, `ScreenEvent.*`,
  `ViewportEvent.*`, `RenderNameTagEvent`

Return `false` from `showToggleMessages()` only for UI-style modules (HUD, Click GUI).

**Register** in `module/ModuleManager.java#init` under the matching category comment.

## 2. Command

**File:** `src/main/java/dev/comet/client/command/commands/<Name>Command.java`

```java
package dev.comet.client.command.commands;

import dev.comet.client.command.Command;
import dev.comet.client.util.ChatUtil;

import java.util.List;

public class PingCommand extends Command {
    public PingCommand() { super("ping", "Shows your latency.", "[player]", "latency"); }

    @Override
    public boolean execute(String[] args) {
        if (args.length > 1) return false; // false prints the usage line
        ChatUtil.info("...");
        return true;
    }

    @Override
    public List<String> suggest(int index, String[] args) {
        return index == 0 ? List.of(/* completions */) : List.of();
    }
}
```

- `super(name, description, usage, aliases...)`: name lowercase, usage uses
  `<required>` and `[optional]`, `""` if none.
- Output only through `ChatUtil.info` / `ChatUtil.error` (printf-style).
- Module-name arguments: use `Args.module(name)` and `Args.moduleNames()` for
  suggestions.
- To open a screen from a command, use `mc.tell(...)` so it runs after chat closes.

**Register** in `command/CommandManager.java#init`.

## 3. Setting type

Only if none of the five existing types fits. Add
`src/main/java/dev/comet/client/setting/<Name>Setting.java` extending `Setting<T>` and
implement `parse`, `toJson`, `fromJson` (and `displayValue` if `toString` isn't
right). Then:
- add a helper method to `Module` next to the others,
- add rendering and click handling in `gui/ClickGuiScreen` (`renderSettings` and
  `clickSettings`, keeping the row height `ROW_H`),
- add completions in `SettingCommand#suggest` if useful.

## 4. Mixin or access transformer

Prefer, in order: a NeoForge event → an access transformer → a mixin.

**Access transformer** - append to `src/main/resources/META-INF/accesstransformer.cfg`:
```
public net.minecraft.client.multiplayer.MultiPlayerGameMode destroyDelay # destroyDelay
```

**Mixin** - `src/main/java/dev/comet/client/mixin/<Target>Mixin.java`, then add the
class name to the `"client"` array in `src/main/resources/comet.mixins.json`.

```java
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "someMethod", at = @At("HEAD"), cancellable = true)
    private void comet$someFeature(CallbackInfo ci) {
        if (SomeModule.INSTANCE != null && SomeModule.INSTANCE.isEnabled()) ci.cancel();
    }
}
```

- Every injected method, shadow-added method and accessor starts with `comet$`.
- Accessors are interfaces named `<Target>Accessor`; use `@Mutable @Accessor` for
  final fields.
- The mixin only checks state and calls into the module; logic lives in the module.
- Guard against the client not being loaded: `CometClient.get() != null &&
  CometClient.get().isLoaded()`, or a null-checked `INSTANCE`.

## 5. Finish

1. `./gradlew compileJava` - must pass.
2. For mixins, launch (`./gradlew runClient`) and check the log for mixin errors.
3. Update `README.md`: the module or command table and the count in the Features list.
4. Summarise for the user what was added, which settings/usage it has, and whether
   it was only compiled or also tested in-game.
