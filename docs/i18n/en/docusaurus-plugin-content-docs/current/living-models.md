# Mob models and animations

The server can change a mob's appearance for one viewer. The target must already exist in the client world. Rendering changes leave server collision, position, name and damage checks intact. For independent effects use `play-effect` and `attach`.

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
| `layer ring pulse` / `layer` | Replace or clear all manual layers |
| `layer-set ring pulse 4 1.5 60` | Play pulse on ring and descendants with a 4-tick transition at 1.5× for 60 ticks. Other layers continue |
| `layer-clear ring` / `layer-clear` | Remove the layer on this bone or omit the name to clear all. Configured automatic layers resume next tick |

Control up to 8 branches per entity. Geometry, both hands, particles, audio and passenger locators share the current pose. Assets compile once per preset ID. Entities keep independent clocks. Missing geometry or textures, unavailable initial clips or failed refresh restore vanilla. Invisible targets and spectators follow vanilla handling. Reapply after death or unload.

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

This uses vanilla `LivingEntityRenderer`. First-person arms, renderers entirely replaced by mods, custom equipment layers and outlines are outside this coverage.
