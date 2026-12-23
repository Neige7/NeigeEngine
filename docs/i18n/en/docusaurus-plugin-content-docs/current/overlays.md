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

## HUD anchors, layers and rings {#ui-hud}

Both 26.3 and 1.20.1 HUDs support [textures and motion](gui-schema.md#ui-stage) and [text styles](resource-fonts.md#ui-text). This example places a half-filled ring in the upper left.

```yaml
# Design width.
width: 56
# Design height.
height: 52
# Variables the server can update.
variables:
  # Place in the upper left.
  ne-hud-anchor: top-left
  # Fit a reference resolution.
  ne-hud-scale: fit-960x540
  # Move eight design units right.
  ne-hud-offset-x: "8"
  # Move six units down.
  ne-hud-offset-y: "6"
  # Initial progress.
  ratio: "0.5"
# HUD content.
components:
  # Clockwise progress starting at the top.
  arc:
    # A procedural texture.
    type: texture
    # Horizontal position within the HUD.
    x: 8
    # Vertical position within the HUD.
    y: 6
    # Ring width.
    width: 40
    # Ring height.
    height: 40
    # A cyan ring controlled by ratio.
    path: "ring:cyan:var:ratio"
```

- Setting `ne-hud-anchor` or `ne-hud-scale` enables anchoring. Use `left`, `center` or `right` with a `top-` or `bottom-` prefix such as `bottom-center`. Omit the prefix for vertical centering. Offsets scale with the HUD. Negative offsets move it up or left. `fit` means `fit-960x540`. Use `fit-WxH` for another reference resolution or a numeric multiplier relative to the game's GUI scale.
- `ne-hud-hide` accepts comma-separated layers, for example `"health,armor,food,air,exp,hotbar,boss,crosshair"`. Aliases include `player_health`, `armor_level`, `food_level`, `air_level`, `experience_bar`, `experience` and `boss_event_progress`. A layer remains hidden until the last requesting HUD closes or withdraws its request. Disconnecting clears all requests.
- `ring:<style>:<progress>` accepts `norm`, `cyan`, `warn` or `dim`. Set progress to a value between 0 and 1, `var:name` or `motion:channel`. The matching `alpha` in `sections.ui-texture` applies to both the track and the filled part.

## Boundaries

Overlays share `GuiComponent` and `GuiComponentContext` with normal screens without taking focus or blocking movement. Local actions affect only instance variables, visibility, checked state and test events. Use server actions to change server state. A world GUI is a 2D projection. Use model or particle facilities for 3D content.
