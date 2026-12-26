# Developing extensions

Add-on authors can start with [server APIs and events](server-api.md). This guide covers both add-on interfaces and changes inside the engine. Check [source layout and build entry points](source-guide.md) first.

## Third-party API review

Check compatibility at the **specific entry points** below. Stable coverage prioritizes documented calls and event signatures. Experimental interfaces may change with documented alternatives. Public Java visibility alone makes no stability commitment. Include already released add-ons compiled against old signatures in migration checks.

| Area | Interfaces and status | Thread, ownership and limits |
| --- | --- | --- |
| Link | Stable accessors for player, stage and link on [ClientLinkEvent](lifecycle.md), `getEffects().link(player)`, original four `ClientLink` components, `ready` and `supports` | Player thread. Notifications cannot be cancelled. Discard stale results by link identity. Handle null before enable or after departure. New capabilities preserve the old constructor and four-component deconstruction |
| Slots | Stable listening, cancellation and item access on [SlotChangeEvent and SlotChangedEvent](storage.md) | Adjust or cancel the former. The latter reports results only. Writes respect player data locks and lifecycle. Avoid caching storage internals |
| NPCs and skills | Stable [provider registration](integrations.md#custom-integrations), calls and removal | Add-ons own registrations. Returned Runnable removes idempotently. The engine cleans up on disable. Success confirms acceptance |
| Clocks and regions | Experimental `getSchedulers().subscribe`, `getNextRefreshTime`, `getLastRefreshTime` | Same-ID subscriptions survive reload. Cancel on add-on disable. Dispatch player work from global callbacks to the owning thread. Unknown clocks return `Long.MAX_VALUE` and 0 respectively for next and last. Regions support ID and position queries, entry and exit notifications and single task cancellation |
| Custom blocks | Experimental [identity API](custom-blocks-api.md) methods `definitionId`, `instanceId`, `unregister` | Loaded chunk thread only. Unregister by placement UUID to keep the block. Automatic models and speed registrations withdraw on next sync. Caller manages manual displays and authorization. Test-only `miningStep` is internal |
| Forms and projections | Experimental `GuiManager` methods `open`, `close`, `setVariable`, `setSessionVariable`, `openOverlay`, `setOverlayVariable`, `closeOverlay` | [setSessionVariable](gui-sync.md#update-the-original-screen) targets only the original instance and returns the server write result asynchronously. Player-based writes select the current window at call time. `open` returns void with no client rendering guarantee |
| Scenes | Experimental `EffectManager` methods `play`, `playAt`, `attach`, `stop`, `animate`, `camera`, `model`, `navigate`, `block`, `blockAnimation` | Call [blockAnimation](item-models.md) on the viewer's thread with integer coordinates and a clip name or null for preset reset. A boolean indicates accepted dispatch. There is no animation completion callback |
| Client extensions | Experimental [custom world effects](#custom-client-world-effects) via `NeigeEngineMod.registerEffectType`, `EffectAsset.Factory`, Action and Node registration | Two arguments register permanently. Three provide removal and a resource release callback. GUI components and item or entity fields still depend on engine factory and compiler source |
| Internals | Test HTTP, diagnostic JSON, packets, resource cache, session Maps, storage locks and embedded matchers | Keep add-ons out of private state |

The connection constructor is `ClientLink(String status, String clientVersion, int resourceVersion, int capabilities)` with same-name accessors. `ClientLinkTest` checks the constructor and four components. Use `ready()` and `supports(...)`.

Experimental `EffectManager.extraCapabilities(player)` and `supportsExtra(player, mask)` query a separate bit space. Keep these bits out of `ClientLink.supports`. Check [protocol details](client-protocol.md) for base and extra capabilities before operating on the player's thread. Capabilities indicate presentation support. Server conditions still apply.

### Independent compatibility checks

1. Declare Paper API, a published engine JAR, NeigeItems and MySQLSaferModified as `compileOnly` in a separate project. Package only consumer classes and descriptors. Compile the example and record versions and SHA-256 for API, consumer and runtime engine.
2. Smoke-test on the original version, then load that exact frozen consumer on the new server. Check READY, owning thread, slot changes and cancellation, unregister, transfer and reconnect on Folia and Paper. Verify loaded plugin versions. Report newly compiled examples separately from older binaries.
3. Compare frozen interfaces with candidates using compatibility scripts for descriptors, static versus instance modifiers, caller compilation and runtime results. Supply replacements before necessary changes, mark deprecation periods and document [migration steps](upgrades.md). Check client and server consumers separately.

Both [styled navigation](navigation.md#older-clients-and-add-ons) and ordinary `navigate` overloads are experimental. Compile examples with player, destination, optional style and `boolean` result.

Bundle only your add-on classes and resources.

### Custom client world effects

This example draws a cyan camera-facing quad in front of the player. Create a separate 26.3 NeoForge client mod with JDK 25 and add the published NeigeEngine client JAR as `compileOnly`. In `neoforge.mods.toml` declare `neigeengine` a required client dependency with ordering `AFTER`. Package only your own classes and resources. Forge 1.20.1 requires a Java 17 target, Forge mappings, `mods.toml` and the corresponding client dependency. Use the version-specific rendering signatures below.

Place this entry point in your own package with `quadexample` as the mod ID in both class and descriptor. Treat public presets received by the factory as read-only. The vanilla texture follows pack changes.

```java
package example.quad;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;

@Mod("quadexample")
public final class QuadExample {
    public QuadExample() {
        NeigeEngineMod.registerEffectType("quadexample-marker",
            preset -> new Marker(Identifier.parse(preset.getString("texture", ""))));
    }

    private record Marker(Identifier texture) implements EffectAsset {
        @Override
        public int draw(Matrix4f pose, VertexConsumer out, float time, AnimationClip clip, Quaternionfc camera) {
            pose.rotate(camera);
            EffectAsset.vertex(pose, out, -.5f, -.5f, 0, 0, 1, -1, 0, 0, 1);
            EffectAsset.vertex(pose, out,  .5f, -.5f, 0, 1, 1, -1, 0, 0, 1);
            EffectAsset.vertex(pose, out,  .5f,  .5f, 0, 1, 0, -1, 0, 0, 1);
            EffectAsset.vertex(pose, out, -.5f,  .5f, 0, 0, 0, -1, 0, 0, 1);
            return 4;
        }
    }
}
```

Install both mods in client `mods/` and restart. Add the preset to `plugins/NeigeEngine/effect-extensions/quad.yml` on the server and run `/neigeengine reload`. Extension types require explicit `type`. IDs share the scene namespace.

```yaml
# Preset ID for playback.
cyan-marker:
  # Exactly match the registered client type.
  type: quadexample-marker
  # Texture ID read by the Marker factory.
  texture: minecraft:textures/block/cyan_concrete.png
  # Place three blocks ahead along the view direction.
  distance: 3
  # Last one hundred client ticks.
  duration-ticks: 100
```

After handshake readiness call `engine.getEffects().play(viewer, "cyan-marker")` on the owning thread of `viewer`. Hold the camera steady in open space, look for the quad and call `engine.getEffects().stop(viewer, "cyan-marker")` to stop early. Server `true` confirms dispatch acceptance without confirming client installation. Custom fields are public. Keep private data out.

- Register once at initialization. Names are case-sensitive. Blank, duplicate and built-in names throw `IllegalArgumentException` without changing the original factory. Reserved names are `model`, `particle`, `sprite`, `camera`, `sound`, `trail`, `shockwave`, `gif`, `screen` and `environment`. Match the preset's `type` exactly.
- Loading is cached by preset ID. Stop and replay can reuse resources. Refresh or session reset clears the cache while preserving registration. This two-argument method returns `void` without release notification and suits game-managed resources.
- `draw` returns the actual vertex count written. Use supplied matrices, time, nullable animation, camera orientation and loaded assets. Avoid live world access and file reads. Instrument a separate test extension to compare draw counts with images.

#### Unregister factories and release resources

For unloadable extensions or owned resources use the three-argument method. Replace the previous constructor with these fields, constructor and methods. Keep `Marker`. Call `disableMarker()` in your feature's shutdown logic. This example logs the released texture ID while leaving vanilla texture management to the game.

```java
private final Runnable unregister;

public QuadExample() {
    unregister = NeigeEngineMod.registerEffectType("quadexample-marker",
        preset -> new Marker(Identifier.parse(preset.getString("texture", ""))),
        asset -> System.getLogger("quadexample").log(System.Logger.Level.INFO,
            "Released quad {0}", ((Marker) asset).texture()));
}

public void disableMarker() {
    unregister.run();
}
```

- Register and unregister on any thread. Immediate same-name registration is safe and repeating an old handle leaves the new factory intact. Loading and drawing may still be in progress. The engine removes old playback and cache at a safe point on the client. Avoid waiting for callbacks or destroying resources early.
- Presets under one registration may share a live object. The engine tracks object identity and notifies once on the client thread after final CPU use. Reloads, pack changes, transfers, unregister and normal exit can release assets. Never share across registrations, including same-name replacements and mixed overloads. Do not return released objects. Clean up resources acquired before a factory throws.
- Callbacks may register and unregister. Keep the client thread responsive. Runtime exceptions log warnings without retrying or blocking other notifications. Release does not imply GPU completion. Follow the graphics API's synchronization rules for owned GPU resources. Forced process termination cannot guarantee notification.

### The same quad on Forge 1.20.1

Create a separate 1.20.1 add-on using `quadexample`, `cyan-marker` and the same server preset. Install only the entry point matching the game version. Forge uses `ResourceLocation` and annotations from `net.minecraftforge.fml`. Registration still uses `NeigeEngineMod`.

- For Java 17 official mappings, run `gradlew.bat :client-1201:build` in the engine checkout. Compile against the `-dev.jar` in `client-1201/build/dev/`. In `META-INF/mods.toml` require `neigeengine` on the client with `ordering` set to `AFTER`.
- Remap in the add-on's Forge build. Install the release from `client-1201/build/libs/` plus your own release JAR. Exclude engine classes from your add-on and development JARs from player `mods/`.
- Call `disableMarker()` explicitly to disable the feature. Forge does not call that name automatically. The quad borrows vanilla textures so the callback logs release without destroying them.

```java
package example.quad;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;

@Mod("quadexample")
public final class QuadExample {
    private final Runnable unregister;

    public QuadExample() {
        unregister = NeigeEngineMod.registerEffectType("quadexample-marker", preset -> {
            var texture = ResourceLocation.tryParse(preset.getString("texture", ""));
            if (texture == null) throw new java.io.IOException("Invalid texture");
            return new Marker(texture);
        }, asset -> System.getLogger("quadexample").log(
            System.Logger.Level.INFO, "Released quad {0}", ((Marker) asset).texture()));
    }

    public void disableMarker() {
        unregister.run();
    }

    private record Marker(ResourceLocation texture) implements EffectAsset {
        @Override
        public int draw(Matrix4f pose, VertexConsumer out, float time, AnimationClip clip, Quaternionfc camera) {
            var matrix = new Matrix4f(pose).rotate(camera);
            EffectAsset.vertex(matrix, out, -.5f, -.5f, 0, 0, 1, -1, 0, 0, 1);
            EffectAsset.vertex(matrix, out,  .5f, -.5f, 0, 1, 1, -1, 0, 0, 1);
            EffectAsset.vertex(matrix, out,  .5f,  .5f, 0, 1, 0, -1, 0, 0, 1);
            EffectAsset.vertex(matrix, out, -.5f,  .5f, 0, 0, 0, -1, 0, 0, 1);
            return 4;
        }
    }
}
```

Compare `cyan-marker` on both versions during play, stop, replay and factory removal. Observe load and release counts in the add-on. Stopping playback can leave resources cached.

The remaining sections cover engine internals for maintainers.

## 1. Project structure

```text
OpenSourceNeigeEngine/
├── common/
│   └── src/main/java/pers/neige/engine/common/
│       ├── gui/                 # GUI, component and overlay models and defaults
│       ├── nbt/                 # NBT-like binary codec independent of Minecraft
│       └── network/             # GuiPacket envelope
├── server-plugin/
│   └── src/main/java/pers/neige/engine/
│       ├── NeigeEnginePlugin.java
│       ├── data/GuiDefinition.java
│       ├── gui/GuiComponent.java
│       ├── manager/GuiActionManager.java
│       ├── manager/GuiManager.java
│       └── user/GuiSession.java / GuiOverlaySession.java
├── client-mod/
│   └── src/main/java/pers/neige/engine/client/
│       ├── NeigeEngineMod.java
│       ├── gui/GuiScreen.java
│       └── network/GuiPayload.java / GuiActionPayload.java
└── docs/
```

GUI internals may keep `Gui` names. Give new features their own subpackages.

```text
pers.neige.engine.chat
pers.neige.engine.entity
pers.neige.engine.client.overlay
```

## 2. Add a server action

Register in `GuiActionManager` or a module-specific manager.

```java
addConsumer("my-action", true, (context, content) -> {
    Player player = context.getPlayer();
    if (player != null) {
        plugin.recordEvent("my-action:" + content);
    }
});
```

Choose the async-safe flag deliberately.

- `true` permits asynchronous execution.
- `false` delegates scheduling to the appropriate thread through NeigeItems.

Avoid wrapping the handler in a global scheduler. Actions must return a result suitable for sequential chaining. Use `addConsumer` when no return value is needed.

## 3. Add a GUI component

The data path runs from server YAML through `GuiDefinition`/`GuiComponent`, common `GuiComponentData`, NBT with defaults omitted, client `GuiComponentFactory`, a concrete `GuiComponent` and finally rendering and input.

Client definitions live in `client-mod/src/main/java/pers/neige/engine/client/gui/component`.

- `GuiComponent` shares ID, parent, Evaluator and client action definitions.
- `GuiComponentContext` exposes layout, variables, media and rendering services.
- `GuiComponentFactory` creates implementations by `type`.
- `gui.component.impl` contains `LabelComponent`, `ButtonComponent`, `ScrollComponent`, `GifComponent`, `VideoComponent` and other implementations.

Coordinate changes across these points.

1. Read YAML fields into `GuiDefinition`.
2. Convert fields and client actions to common data in `GuiComponent#toData()`. `GuiComponentData` trims defaults.
3. Add the implementation in `GuiComponentFactory` and `gui.component.impl`. Access screen services only through `GuiComponentContext`.
4. Extend `GuiScreen` orchestration only for new layout, input or protocol behavior.
5. For server input define the action name and value and write NBT in `GuiScreen#sendAction()`.
6. For local behavior expose a safe API or built-in action in `client.action.ActionManager`.
7. Validate and resolve server actions in `GuiManager#handleClientAction()`.
8. Update GUI YAML examples and documentation.
9. Integrate on Paper and Folia and check local state on NeoForge.

### Third-party components and fallback

There is no add-on component registration API yet. Reuse [the shared neige-choice template](../../../../../server-plugin/src/main/resources/component-templates/example.yml) and [scrolling list example](../../../../../server-plugin/src/main/resources/gui/layout-test.yml) for appearance and actions. The server expands the template into a built-in `button` without another client mod. Run `/neigeengine open layout-test`.

Initially “晴空” and “海岸” are visible. Hover the second for a highlight and click for local event `sea`. The third row `night` becomes clickable only after scrolling into view. Test at two GUI scales.

For engine rendering extensions preserve these boundaries.

1. `GuiScreen` computes layout. Extensions receive evaluated bounds, screen transforms and intersected ancestor clips. Respect the parent viewport.
2. `GuiComponentFactory` currently creates built-ins. A removable renderer should track ownership per registration and reject built-in overrides. Preserve ordinary template buttons for missing registrations, old clients and unloading.
3. Keep hit testing, focus, keyboard and dispatch in the engine. Reuse button input for visual changes. Validate items and gameplay with the original session and predefined server actions. Avoid unrestricted messages or input method controls.

Never send unknown types with actions to older clients. `UnknownComponent` draws nothing but inherited `isInteractive()` may accept hits, creating invisible controls. Send a visible built-in component for reliable fallback.

### HUDs and world GUIs

Client components also support overlay sessions. `hud-open` and `world-open` carry the same common GUI data and overlay NBT.

- `hud-open` draws at fixed client GUI coordinates for persistent displays.
- `world-open` uses `overlay.entity-id` or `world-x/world-y/world-z` and projects onto the screen.
- `overlay.offset-x/y/z` adjusts world offsets from the target.
- Positive `overlay.duration-ticks` expires locally. The server should also send `overlay-close` when work ends.
- `overlay-update` changes server variables without restarting the client or rebuilding other overlays.
- `overlay-close` removes one instance by ID.

Use `world-open` with entity IDs for health bars or short-lived coordinates or entity offsets for damage indicators. Overlays share `GuiComponentFactory`, Evaluator, Node, Nashorn Action and media components with screens. They have no Screen input focus and `OverlayManager` controls lifecycle.

Validate every state-changing component through server sessions and actions.

## Local surfaces, media and block extensions {#client-surfaces}

Since 1.7.0 client add-ons can register drawing logic at startup. Keep each returned `AutoCloseable` and close it when unloading the add-on. Release resources owned by a window in its own `close` method.

| Entry point | Use |
| --- | --- |
| `GuiSurface.register(id, factory)` | Create a surface for a GUI ID. Use the same `PixelGrid`, `PixelClip` and `PixelScroll` coordinates for rendering and hit testing. Compose `SurfaceActor`, `SurfaceMask`, `SurfaceCaptions` and `AlphaTrack` as needed. |
| `HudSurface.register(id, factory)` | Create a separate surface for each opened HUD of this ID. |
| `ContainerSurface.register(factory)` | Check the vanilla container type and return `null` for unsupported screens. `GuiScreen.surfaceItem` supplies display items. Real inventory changes still go through vanilla container handling and server validation. |
| `ChatSurface.register(surface)` | Register one chat surface on either client for messages, input drawing and click-to-caret mapping. |
| `NeigeEngineMod.activateBoundButton(id)` | Dispatch one press and release of a synchronized binding from a local click on the client thread. |

Stream an animation with `screen.surfaceGif(id, true)`. GIF frames respect logical canvas offsets and disposal. Use `screen.surfaceVideo(id)` for timestamped playback and `surfaceMediaFrame(id)` for its frame index. A local add-on can register `MediaManager.registerVideoDecoder(resource, decoder)` for a specific resource. Return `false` before emitting any frames to use the built-in decoder. Observe the stop signal. To restrict movement during a video, give `CameraMovement` pairs of start times and durations in milliseconds. Call `start` with a monotonic nanosecond timestamp when opening and `close` when skipping.

On both clients, `SkullModels.replace(namespace, entries)` updates head models for one namespace. A floor-mounted player head selects a registered ID using the `neige_model` profile property. Pass an empty map to restore vanilla rendering and selection bounds. Forge 1.20.1 provides both APIs from 1.9.0. Compile add-ons against the resource and rendering types for their platform.

## 4. Add client capabilities

Use explicit `CustomPacketPayload`, the existing envelope or a safe `client-actions` API. Provide structured interfaces independent of screen coordinates, chat text and Computer Use. Keep Bukkit, Player and server command objects out of client actions.

1. Define server state and permissions.
2. Specify protocol fields.
3. Implement client state reception.
4. Implement return actions.
5. Expose structured test controls.
6. Run integration tests on Paper and Folia.

## 5. Add a non-GUI module

For entities, HUDs, chat, keys and test features, follow the same module boundaries.

- Keep `NeigeEngine` and `neigeengine` as top-level namespaces.
- Choose a clear kind or subprotocol such as `entity-*` or `overlay-*`.
- Exchange state via services. Keep session Maps private.
- Follow NeigeItems action and Paper/Folia scheduler rules for server data.
- Add structured test mod fields for client checks alongside visual assertions.

## 6. Build and verify

After code changes run at least the following.

```bat
gradlew.bat buildBoth --no-daemon
```

For protocol, GUI or threading changes run [both-version checks](testing-and-troubleshooting.md) on 26.3 and 1.20.1. Verify Folia independently of Paper.
