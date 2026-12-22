# HUDs and world panels

An overlay is a client GUI session without a `Screen`. Use it for HUDs, health bars, damage numbers, names and world hints.

On a same-server world change, `hud` remains and `world` closes even with duration 0. The server checks worlds every tick only for players with world panels, including asynchronous Folia teleports. It closes by old session with reason `world-change`. Reuse the ID in the new world. See [world changes](effects.md#world-changes).

## Server calls

Start with `showHud` and `showWorldGui` in the [player API](server-api.md). For finer control get `GuiManager` through `NeigeEnginePlugin.getInstance().guiManager()` after enable. Here `player` observes `entity` in the same world. Work on the player thread. On Folia confirm it also owns the target.

```java
var origin = entity.getLocation();
guiManager.openOverlay(
    player,
    "overlay-test",       // GUI definition
    "world",              // hud or world
    "mob-health-123",     // Unique per viewer
    entity.getEntityId(),
    origin.getX(), origin.getY(), origin.getZ(),
    0.0D, entity.getHeight() + 0.4D, 0.0D,
    0L                     // Zero disables time expiry
);
```

HUDs use `overlay.x` and `overlay.y`. World panels prefer `overlay.entity-id`, otherwise `world-x/y/z`. Each frame projects world coordinates. Behind-camera, unloaded and out-of-view targets temporarily disappear.

For a fixed waypoint, supply `x`, `y`, `z` and another instance ID for `overlay-test`.

```java
guiManager.openOverlay(
    player, "overlay-test", "world", "spawn-point", -1,
    x, y, z, 0.0D, 0.0D, 0.0D, 0L,
    true,       // distanceScale adjusts size with camera distance
    1.0D,       // scaleReferenceDistance gives full size
    5.0D,       // scaleMinDistance stops further shrinking
    true        // throughWorld ignores block and entity occlusion
);
```

- `distance-scale` defaults off. Enabling uses `scaleReferenceDistance / distance` with a minimum of `scaleReferenceDistance / scaleMinDistance`. Values 1 and 5 give a minimum size of one fifth.
- `through-world` defaults on for older calls and missing fields. It ignores blocks and entities. GUI and HUD can still cover the panel. Off tests a visual block ray and pickable entity bounds from camera to target.
- `binding: location` uses `world-x/y/z`. `binding: entity` follows `entity-id`.
- `offset-mode: absolute` uses world offsets `offset-x/y/z`. `offset-mode: relative` uses left, up and forward from the entity or viewer.
- `orientation: face-player` is the default. `orientation: fixed` uses `fixed-yaw` and `fixed-pitch`.
- NeoForge registers world panels via `registerBelowAll` and HUDs via `registerAboveAll`. World panels draw over terrain but below the vanilla HUD, engine HUD and open screens.

## Example

```yaml
# Definition ID.
id: mob-health
# Width.
width: 120
# Height.
height: 24
# Initial values.
variables:
  # Health.
  health: "100"
  # Maximum.
  max-health: "100"
components:
  # Background.
  background:
    # Color component.
    type: color
    # X.
    x: 0
    # Y.
    y: 12
    # Width.
    width: 120
    # Height.
    height: 6
    # Background color.
    color: -16777216
  # Current amount.
  health:
    # Color component.
    type: color
    # X.
    x: 0
    # Y.
    y: 12
    # Width from variables.
    width: "js: 120 * Number(variables.health) / Number(variables['max-health'])"
    # Height.
    height: 6
    # Fill color.
    color: -16711936
```

Call `setOverlayVariable(player, overlayId, "health", value)` to update health without recreating the instance or restarting the client.

## Protocol

Use `neigeengine:main`.

| Kind | Effect |
| --- | --- |
| `hud-open` | Create or replace a HUD |
| `world-open` | Create or replace a world panel |
| `overlay-update` | Update instance variables |
| `overlay-close` | Close one instance |

`guiId` identifies an instance. Binary NBT components come from the YAML template, which may have a different ID.

In client `/state`, `neige-overlays` reports `renderable`, `projection`, `distance`, `scale`, `through-world`, `occluded` and `layer`. A projected panel must be in view and pass occlusion checks. Assert these independently of screenshots.

## 1.20.1 client HUD scaling, layer hiding and rings

On the 1.20.1 client, `hud` overlays share `sections.ui-motion`, `sections.ui-texture` and `sections.ui-text` (see [component schema](gui-schema.md) and [resource fonts](resource-fonts.md)), and add three declarative options:

- **Physical-pixel anchoring and scaling**: Set `ne-hud-anchor` (`bottom-center`, `bottom-left`, `bottom-right`, `top-center`, `top-right`, `center`, `left`, `right`), `ne-hud-scale` (`fit-960x540`, `fit-<W>x<H>`, or a float multiplier) and `ne-hud-offset-x` / `ne-hud-offset-y` to keep HUD proportions consistent across resolutions and `guiScale` values.
- **Hide vanilla HUD layers**: Set comma-separated `ne-hud-hide` with any of `player_health` (`health`), `armor_level` (`armor`), `food_level` (`food`), `air_level` (`air`), `experience_bar` (`exp` / `experience`), `hotbar`, `boss_event_progress` (`boss`) and `crosshair`. Layers are restored automatically when the overlay closes or the client disconnects.
- **Procedural progress rings**: Set a `texture` component's `path` to `ring:<style>:<ratio>` (`<style>`: `norm`, `cyan`, `warn`, `dim`; `<ratio>`: number, `var:<key>`, or `motion:<channel>`) to draw a clockwise ring arc respecting `ui-texture` alpha.

## Boundaries

Overlays share `GuiComponent` and `GuiComponentContext` with normal screens without taking focus or blocking movement. Local actions affect only instance variables, visibility, checked state and test events. Use server actions to change server state. A world GUI is a 2D projection. Use model or particle facilities for 3D content.
