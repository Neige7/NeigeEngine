# Mob models and animations

The server can change a mob's appearance for one viewer. The target must already exist in the client world. Rendering changes leave server collision, position, name and damage checks intact. For independent effects use `play-effect` and `attach`.

## Read a YSM player project directly

Experimental. With this client and server, point a model preset at the plaintext spec 2 manifest stored under e.g. `resources/assets/neigeengine/ysm/red/`. Keep manifest-relative paths and use lowercase ASCII names, digits, underscores, dots, hyphens and slashes. The client loads the body, separate arms, base texture and animation tracks from the project. Coordinates and tracks are adapted in memory per preset. Do not combine `ysm` with `geometry`, `animations` or `texture`.

```yaml
ysm_red:
  ysm: neigeengine:ysm/red/ysm.json
ysm_plain:
  ysm: neigeengine:ysm/red/ysm.json
  ysm-options:
    red_bow_headdress: false
```

Use `entity-model: set ysm_red` to equip and `entity-model: restore` to revert. The second preset hides the sample's ribbon. Override simple checkbox variables declared by the form, omitting the `v.` prefix. Select an alternate listed PNG with `ysm-texture` using its basename without the extension. Standard hands with item markers use calibrated vanilla sword, bow and shield grips. Bows follow the item marker’s reveal, translation and scale. For standard arm chains with a rearward carry or an overextended draw, the loader adjusts the final arm poses in memory. Starting a draw ends the equip intro. Set `ysm-grip: false` to keep the original clips and markers without these item calibrations. After updating assets run `neigeengine resources reload` and equip the model again.

Check `model-format`, `ysm-manifest`, `ysm-missing` and `ysm-partial`. The loader expects a playable `idle`, reads main, arm, extra and a subset of first-person and parallel tracks, and supports uniform scale and one base texture. Mirrored and rotated UVs are rejected. NE synchronizes the source files in plaintext. Encrypted packages, direct ZIP loading, full controllers and scripts, a wheel UI, mod integrations and vehicles are outside this subset.

## Automatic selection

Define appearance rules in YAML files under `entity-models/` and keep assets in `models/`. The companion client selects by name, type, category, current health and maximum health. Enable the disabled `guardian-demo` to show the built-in `guardian` on monsters matching `hostile-mob` whose unformatted name is exactly “守卫”.

To turn only guard husks below 100 health into crystals, leave the example disabled and create `entity-models/guards.yml`.

```yaml
# Unique ID within entity-models.
wounded-guard:
  # Enable this appearance.
  enabled: true
  # Higher wins, from 0 to 1024. Default 0.
  priority: 20
  # Model preset from models.
  model: guardian
  # Local condition for this rule.
  entity-condition:
    # Husks only.
    entity-type: "minecraft:husk"
    # Match the entire name.
    name: "equals: 守卫"
    # Accept any name color.
    ignore-color: true
    # Stop matching at 100 health.
    health: "<: 100"
  # Require both the local condition and hostile-mob from entity-conditions.
  rule: "this && hostile-mob"
```

After `/neigeengine reload`, a red-named “守卫” husk at 99.5 health displays a crystal. A villager with that name, a husk healed to 100 and a renamed guard fail. Use `entity-condition` or `rule` alone, or both with `this` in the expression for the inline section. See [entity conditions](entity-rules.md).

- Each mob uses one rule. Higher priority wins, then the first ID in ascending order. Enable at most 128 rules per reload, totaling at most 128 KiB with referenced conditions.
- Every 4 ticks the client checks loaded `Mob` instances within 64 blocks, excluding players and armor stands. Up to 32 automatic appearances are active. Higher priority, shorter distance and lower numeric entity ID win in that order. Manual models, blocks and scene effects have priority within the shared 128-instance budget.
- Keeping the same preset preserves animations and manual layers. Invisibility, death and unload release automatic appearances. Visibility triggers reselection. Server switches clear old rules. Invalid geometry, textures or initial clips leave vanilla rendering active until a resource refresh retries loading.
- Manual `set` takes precedence for that viewer. `restore` removes it and selection resumes at the next scan. Older clients keep manual commands and receive no automatic rules.

Reuse [entity rules](entity-rules.md) across targets. Each is checked independently so identical names can produce different appearances. Use manual commands for server decisions such as viewer permissions.

## Manual appearance

With the companion mod, check for `guardian` in [models/example.yml](../../../../../server-plugin/src/main/resources/models/example.yml). Add `"entity-model: set guardian"` to the desired key's client or server actions, switch to third person, then try `"entity-model: restore"`.

Plugins and server key scripts can call `effects.model(viewer, targetUuid, "set guardian")` with the viewing Player, target UUID and a command below. Check permissions and the target on the viewer's region thread. A true result indicates dispatch. The client must be ready with capability bit 8. Server scripts and permissions stay on the server.

| Command | Effect |
| --- | --- |
| `set guardian` | Apply a model preset until restore, death, unload or session cleanup |
| `restore` | Release the model and animations and resume automatic selection, falling back to vanilla |
| `hide ring` / `show ring` | Hide or show ring and descendants. Held items follow locator visibility |
| `animate pulse` / `animate` | Play a base clip or omit its name to resume state selection |
| `emote wave` / `emote` | Start a registered emote or omit the name to cancel. Requires `PLAYER_CONTROLLERS` |
| `flight 0 1` | A remote player has permission to fly and is currently grounded or falling. Requires `PLAYER_CONTROLLERS` |
| `layer ring pulse` / `layer` | Replace or clear all manual layers |
| `layer-set ring pulse 4 1.5 60` | Play pulse on ring and descendants with a 4-tick transition at 1.5× for 60 ticks. Other layers continue |
| `layer-clear ring` / `layer-clear` | Remove the layer on this bone or omit the name to clear all. Configured automatic layers resume next tick |

Control up to 8 branches per entity. Geometry, both hands, particles, audio and passenger locators share the current pose. Assets compile once per preset ID. Entities keep independent clocks. Missing geometry or textures, unavailable initial clips or failed refresh restore vanilla. Invisible targets and spectators follow vanilla handling. Reapply after death or unload.

### Player tracks and hand anchors

Set `state-clips` in the model preset to enable automatic playback. Add these fields to the root of the animation file alongside `animations`. The example assumes the model has bones named `RightHand` and `LeftHand`.

```json
{
  "neigeengine:player_motion": {"version": 2},
  "neigeengine:player_rig": {
    "version": 1,
    "anchors": {
      "right_palm": {"bone": "RightHand"},
      "left_palm": {"bone": "LeftHand"}
    },
    "right": {
      "anchor": "right_palm",
      "items": {
        "minecraft:bow": {
          "hold": {"grip": [0, 0, 0]},
          "using": {"grip": [0, 0, 0], "support": [0, 0, 8], "draw_ticks": 20}
        }
      }
    },
    "left": {"anchor": "left_palm"}
  }
}
```

For the right arm, add `hold_mainhand:bow` and `use_mainhand:bow` to `animations`. Use `hold_offhand:bow` and `use_offhand:bow` for the left arm. Version 2 overrides only the channels written by each track. The item-specific form `hold_mainhand$minecraft:bow` takes precedence over the category.

An anchor uses one `bone` or `locator`. The optional `offset` is in model pixels and `rotation` is in degrees. During use the grip stays at the palm while the support point moves toward the other hand over `draw_ticks`. A fitted actor item on the main hand takes precedence when its locator is available.

### Optional player controllers

Add the following fields to the root of the animation JSON. Supply `blink`, `focus` and `wave` in its `animations` object or in the original model. The example blinks for five ticks after 48 ticks with open eyes. Aiming interrupts a blink immediately.

```json
{
  "neigeengine:player_motion": {"version": 2},
  "neigeengine:player_controllers": {
    "version": 1,
    "controllers": [{
      "name": "face",
      "initial": "open",
      "states": [
        {"name": "open", "blend_ticks": 2, "transitions": [
          {"to": "aim", "when": "aiming"},
          {"to": "blink", "after_ticks": 48}
        ]},
        {"name": "blink", "clip": "blink", "transitions": [
          {"to": "aim", "when": "aiming"},
          {"to": "open", "after_ticks": 5}
        ]},
        {"name": "aim", "clip": "focus", "blend_ticks": 2,
         "transitions": [{"to": "open", "when": "!aiming"}]}
      ]
    }],
    "emotes": [{"clip": "wave", "duration_ticks": 65, "cancel_when": "moving || using || hurt"}]
  }
}
```

Controllers write over the v2 layers and emote in declaration order. Later writes win on authored local rotation, position and scale channels only. Omit `clip` to release a layer. Models share validated configuration. Each target has independent clocks and transition poses. Missing clips or bones, global or quaternion rotation, visibility tracks, cues, invalid conditions or limits trigger a warning and disable the controller section. Base animation and anchors remain available.

- Use up to 4 controllers with 16 states each. Allow 8 transitions per state and 128 total. Each controller takes the first matching transition once per tick at most. Specify `when`, `after_ticks` or both. When present together, both must match.
- `when` and `cancel_when` support the signals below and `!`, `&&` and `||` in decreasing precedence. Each condition allows 128 characters and 8 terms. `after_ticks` and `duration_ticks` range from 1 to 1200. `blend_ticks` ranges from 0 to 20 with defaults of 0 for states and 2 for emotes.
- Each controller and the emote set can each target up to 64 distinct bones. Register up to 16 emotes. The last valid request per tick wins. A manual base clip suspends controllers and discards emote requests until `animate` resumes automatic selection.

Available signals

`moving` `forward` `backward` `left` `right` `turn_left` `turn_right` `sprint` `sneak` `ground` `air` `rise` `descend` `jump` `fall` `land` `climb` `ride` `fly` `can_fly` `glide` `swim` `water` `lava` `sleep` `hurt` `attack` `using` `aiming` `blocking` `helmet` `chestplate` `leggings` `boots` `main_hand` `off_hand` `left_handed` `left_hand` `right_hand` `use_left` `use_right` `attack_left` `attack_right` `bow` `crossbow` `sword` `shield`

On the viewer’s owning thread call `playModelEmote(uuid, "wave")` or `stopModelEmote(uuid)` on `api.player(viewer)`. After applying a remote model and whenever flight changes, capture both flags on the target’s owning thread. Recheck the session and model on the viewer’s owning thread and call `setModelFlight(uuid, flying, canFly)`. Both ordinary `state-clips.fly` mappings and the `fly` clip in player motion receive the flight state without a controller. Local players use their own abilities. Without an update, remote players rely on the client’s limited information. Resend after replacement or reload. Return values indicate dispatch only.

### Animation layers

Layer commands need capability bit 8192. On either side use `"entity-model: layer-set ring pulse 4 1.5 60"`. Bone and clip names are required. Optional arguments are transition ticks (0–20, default 0), speed (0.05–4, default 1) and duration (0–72000 ticks, default 0 for manual removal). Speed affects sampling and particle and sound events. Duration uses game ticks. Manual layers override automatic layers on the same bone. Child bones use the nearest layer's local animation and inherit parent spatial transforms.

Add these settings to a preset in `models/` to keep the crystal root spinning while the ring responds to weapons independently.

```yaml
# Automatic layers by bone.
animation-layers:
  # The ring bone in the geometry.
  ring:
    # Blend from the current pose over two ticks.
    blend-ticks: 2
    # Play at the original speed.
    speed: 1
    # Use the base layer's state names.
    state-clips:
      # Required fallback clip.
      idle: pulse
      # Ordinary swing.
      attack: spin
    # Choose swing and use clips by item.
    weapon-clips:
      # Iron sword swing takes priority over an ordinary swing.
      "minecraft:iron_sword":
        # Change only the ring branch.
        attack: slash
```

Interrupting a transition preserves the current pose. Clearing a layer without an automatic controller immediately restores its parent layer. Base and branch clips fire events independently. Put each effect on only one timeline. Older mods ignore new preset fields.

### Optional dynamic bones

Add `neigeengine:player_dynamics` at the root of the living model's external animation file. Keep any existing clips in `animations`. This section works independently of the player controllers. Give the moving part its own joint with the pivot at its fixed end. Replace `tip` with the joint name in your model. This example sweeps a hair tip back during forward motion and locks the Y axis. Start with small angles and check the clearance during a sudden stop.

```json
{
  "animations": {},
  "neigeengine:player_dynamics": {
    "version": 1,
    "bones": {
      "tip": {
        "frequency": 2.4,
        "damping": 0.65,
        "response": 0.1,
        "min": [-6, 0, -4],
        "max": [2, 0, 4],
        "forward": [-0.75, 0, 0],
        "right": [0, 0, -0.5],
        "up": [-0.3, 0, 0],
        "turn": [0, 0, 0.01]
      }
    }
  }
}
```

Each actor advances a second-order follower on client game ticks. Each target angle is the sum of the input speeds times their coefficients for that axis. Walking straight ahead at four blocks per second gives a target of −3° on X in this example. After clip blending, the rotation is applied in the joint's animated local axes, preserving the pivot, authored motion and scale. Children inherit the transform. The base mesh, emissive pass, skin and locators interpolate between the same two ticks. Avoid applying an equivalent `math.second_order` expression to the same part.

| Per-joint field | Meaning and limits |
| --- | --- |
| `frequency`, `damping` | Required. Frequency in Hz from 0.1 to 8 and damping ratio from 0.05 to 4. Lower damping generally increases rebound |
| `response` | Target velocity response from −4 to 4, default 0. Positive values anticipate changes. Negative values can produce an initial movement in the opposite direction |
| `min`, `max` | Required XYZ triples in degrees. Each lower bound is between −90 and 0, each upper bound between 0 and 90. Set both to zero to lock an axis. Targets and integration substeps respect these limits on the added rotation. A stop cancels outward velocity |
| `forward`, `right`, `up` | Forward and right relative to current entity yaw, and world up, in blocks per second |
| `turn`, `pitch` | Positive for turning right and looking down, in degrees per second. Yaw takes the short arc across ±180° |

Each of the five drives is an optional XYZ coefficient triple with components from −32 to 32. Omitted drives contribute zero. Drive at least one unlocked axis per joint. Use numeric version 1, standard JSON, unique keys and 1–32 existing bone names per model. Unknown fields, duplicate settings, missing bones, incorrect types or out-of-range values log a warning and disable the entire section for that model. Other valid clips remain available.

History resets on initialization, skipped ticks, displacements over 8 blocks in a tick, mount or sleep changes, model replacement and world unload. Smaller position corrections can cause movement. The client uses positions observed locally, so network interpolation can produce different angles on different clients. No extra per-tick messages are sent. Inspect `tick`, `reset` and the current `bones` angles under `player-dynamics` in the effect diagnostics. Run `neigeengine resources reload` and reapply the appearance as needed. Remove the section to disable it. Cloth and body collisions are outside the simulation.

## Automatic clips and animation libraries {#clip-library}

Since 1.7.0, map backward and sideways steps to `walk-back`, `walk-left` and `walk-right` in `state-clips`. Define a base `ride`, `swim`, `fly` or `sneak` before adding the matching `-walk` variant. Riding, flying and crouching also support `-sprint`. Use `glide` for gliding and `sneak-back` for crouching backwards. Keep `idle` and `walk` as fallbacks.

Add these fields at the top of the animation JSON. The referenced file contains a single Bedrock animation object with fields such as `animation_length` and `bones` directly at its root. Give each reference a name distinct from embedded animations.

```json
{
  "variable-playback": true,
  "clip-resources": {"spin": "demo:animations/spin.json"}
}
```

Use `idle: spin@1.5` for the main living model clip. Exact names take precedence. Rates must be positive and at most 16. Clips with sound or particle cues require normal speed. Set `smooth_time` on a clip in milliseconds for a transition of up to 20 ticks. If an appearance request arrives before its entity, the client keeps the latest replacement for up to 64 UUIDs for at most 40 ticks.

## Model settings

Use [numeric Bedrock geometry and animations](effects.md) or a [Blockbench Generic Model](effects.md#blockbench). Use group names for bones and locator names for held items and passengers. The origin is at the feet and orientation follows the body. Add fields as needed.

```yaml
# Set true to hide the vanilla nameplate. Default follows game visibility.
hide-name: true
# Main-hand locator in geometry locators. Omit to hide the held item.
main-hand: tip
# Off-hand locator follows the same rule.
off-hand: top
# Enable automatic clips.
state-clips:
  # Normal state.
  idle: spin
  # Swing when no weapon matches.
  attack: pulse
# Override attack or use by item registry ID.
weapon-clips:
  # Iron sword override.
  "minecraft:iron_sword":
    # Trigger on main-hand swing.
    attack: slash
```

Held items use third-person left and right hand rendering. `attack` or `use` matches the main-hand swing or item in use, with hurt taking priority. Enable `state-clips` too. Locator offsets use model pixels. Items inherit bone rotation and scale.

Declare contiguous `sit0` through `sit19` locators in passenger order. Each controls the corresponding living passenger's visual offset and pose. Missing or hidden locators use vanilla positions. This creates no riding relationship and leaves the player's actual viewpoint unchanged. Large offsets may diverge from hitboxes.

The crystal has `sit0` on the root and `sit1` on the ring. Hiding `ring` restores vanilla positioning for the second passenger while the first follows the root. Remaining passengers take seats in the new order when the first leaves. Invisible or spectator mounts or passengers use vanilla positions. See [test steps](render-load.md).

This uses vanilla `LivingEntityRenderer`. Full renderer replacements, custom equipment layers and outlines require separate integration.

## First-person arms

From 1.10.0, both Forge 1.20.1 and NeoForge 26.3 support this optional section beside `animations` in the model's animation JSON. Names are case sensitive. Each side refers to a physical arm, regardless of the dominant hand. Vanilla controls when an arm appears and how it moves for empty hands and maps. Held items keep their own first-person transforms. Items that render without arms do not gain an extra arm.

```json
{
  "neigeengine:first_person": {
    "version": 1,
    "right": {"bone": "RightArm", "scale": 1.05},
    "left": {"bone": "LeftArm", "offset": [0, 0, 0], "rotation": [0, 0, 0]}
  }
}
```

The selected shoulder pivot maps to the vanilla arm pivot. Body scale, torso motion and third-person weapon tracks are independent. Each side requires a `bone` and accepts an existing `clip` for pose sampling from the time the model was applied. Optional values include `scale` from 0.25 to 2 (default 1), `offset` in model pixels (up to 16 per axis) and `rotation` in XYZ degrees (up to 180 per axis). Both vectors default to zero.

Single-texture Bedrock models may supply a separate `geometry` object beside `version` with `description.texture_width`, `description.texture_height` and `bones` in NE coordinates. The two subtrees must be disjoint and contain at most 64 bones and 256 cubes in total. Local limits also apply to separate geometry. Remove the section to disable this feature. Invalid sections log a resource warning and leave vanilla arms available.
