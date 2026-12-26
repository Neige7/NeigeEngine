---
pagination_label: "Scene presets and playback"
---

# Scene presets and playback

Start with [your first key](#three-step-preview). Both game versions use the same presets and calls. See the [version comparison](compatibility-1201.md) before installing and [spatial audio and world sprites](world-media.md) for sounds, textures and locators.

See also [focus, recording and playback](camera.md), [trails, shockwaves and GIFs](trails.md) and [navigation](navigation.md). Built-ins live in [separate directories by type](#presets-and-playback).

## Three-step preview

1. After first startup set `crystal-preview.enabled` to `true` in `plugins/NeigeEngine/keys/example.yml`. Check that K is free.
2. Run `neigeengine reload` from the console. Close menus and leave about three blocks of space ahead.
3. Hold K. Server actions control the spinning crystal while client actions narrow the FOV, roll slightly and spawn particles. Release to restore. Holding runs the example for up to 120 ticks. The mod includes the assets.

The default [bindings](../../../../../server-plugin/src/main/resources/keys/example.yml), [models](../../../../../server-plugin/src/main/resources/models/example.yml) and [cameras](../../../../../server-plugin/src/main/resources/cameras/example.yml) are complete examples. Existing files are preserved. Actual bindings depend on `keys/` and player remaps.

## Player remapping

1. Run `/neigeengine keys` for IDs, categories, keys and remap availability. The server must set `remappable: true` on a binding in `keys/` for players to change the main key. `display-name` and `category` control presentation.
2. Run `/neigeengine keys bind crystal-preview v` or use `key.keyboard.v` for V. Modifiers stay intact. Release held keys before editing. Other bindings in the group reserve their current and default combinations. Avoid vanilla and mod shortcuts.
3. Run `/neigeengine keys reset crystal-preview` to restore the server's main key.

Preferences live in `neige-engine/keybindings` under the game directory, separated by address and `client.key-profile`. If a reload introduces a conflict, affected preferences use defaults this time. Clients report only binding IDs and key states. Remapping leaves actions, cooldowns and server conditions intact.

## Activation

Joining, reloading or changing the resource manifest triggers negotiation. Automatic synchronization registers keys after missing files download and the pack loads successfully. Refreshing the same resources preserves scene progress. Manual mode reads the active local pack version. Override the built-in `assets/neigeengine/resource-version.txt` value of 1 with a plain integer at the same path. Keep the three-part mod version out of this file.

For outdated-version warnings, check both mod and resource pack. After rate limiting, wait for the window to end before `/neigeengine resources refresh`. Older clients without a ready report get a notice after 400 ticks and can recover with a later successful report. GUI and item tooltips work independently.

## Keys and scripts

Use Minecraft key names such as `key.keyboard.k`. Plain and modified bindings can share a main key, but each combination must be unique. Listening leaves vanilla controls active. Chat, inventory and other screens block new presses. Losing focus or opening a screen releases held keys.

Optional `modifiers` accept `shift`, `control`, `alt` and `super` in any order. Exact modifier matches win, followed by the plain binding. With K and Shift+K configured, Ctrl+Shift+K invokes K. Release uses the original binding even if Shift was released first.

```yaml
# Save in keys/camera.yml and adjust any conflicting shortcut.
preview-orbit:
  # Use K.
  key: key.keyboard.k
  # Hold Shift as well.
  modifiers: [shift]
  # Link model and camera.
  actions:
    # Control the model and marker on the server.
    server:
      # The model has locator particles and sound.
      press: ["play-effect: orbit", "play-effect: marker"]
      # Remove attachments on release.
      release: ["stop-effect: orbit", "stop-effect: marker"]
    # Run the local camera without waiting.
    client:
      # Move above the player's eyes.
      press: "play-effect: flyby"
      # Allow early cancellation.
      release: "stop-effect: flyby"
```

The bundled presets work directly. For custom setups define `orbit`, `tip-trail`, `chime`, `marker` and `flyby`.

```yaml
# Save separately in keys/scene.yml.
inspect:
  # Disabled by default. Check conflicts before enabling.
  enabled: false
  # Use G.
  key: key.keyboard.g
  # Server press interval in units of 50 ms.
  cooldown-ticks: 10
  # Require permission for server actions.
  condition: "player.hasPermission('example.inspect')"
  # Separate actions by side.
  actions:
    # Keep game decisions on the server.
    server:
      # Combine native actions and Nashorn in one list.
      press:
        - "play-effect: crystal"
        - "js: guiManager.record(player, 'opened-' + keyId); true"
      # Remove on release.
      release: "stop-effect: crystal"
    # Local feedback can run independently.
    client:
      # Start the local camera immediately.
      press:
        - "play-effect: focus"
        - "js: client.record('focused'); true"
      # Restore the original view.
      release: "stop-effect: focus"
```

The server executes as the player with `keyId`, `keyAction`, `effects` and `guiManager`. It validates binding version, ID, press/release order, cooldown and Condition. Conditions are checked before each applicable action phase. Repeated presses generate no new sends. Server conditions and actions stay private. Key packets cannot supply scripts, players or preset contents.

The client uses ActionManager, variables, Nashorn and asynchronous chains. Key scope has no GUI components. Use `client.record(...)` or local variables. Local feedback can play even when the server denies an action. Put permission-dependent effects under `actions.server`. Keep gameplay scripts on the server and private data out of public presets and client actions.

### Short and long presses

Each key supports all four phases. `threshold-ticks` defaults to 10 and accepts 1–72000. The server counts player region ticks while the client counts local ticks. Lag can change the result near the threshold. Use server playback when feedback must agree.

| Field under `actions.server` or `actions.client` | Trigger |
| --- | --- |
| `press` | Immediately on the first press. Held repeats are ignored |
| `short` | Release before the threshold runs this before release actions |
| `long` | Once at the threshold while held. No repeats or short press on release |
| `release` | Every valid release, including after a short or long press |

```yaml
# Bind another key to change the active crystal clip.
change-animation:
  # Press L in game.
  key: key.keyboard.l
  # Switch back to spin after 14 ticks.
  threshold-ticks: 14
  # Select where to run actions.
  actions:
    # Measure hold time on the server.
    server:
      # Pulse after a short press.
      short: "animate-model: crystal pulse"
      # Spin on a long press.
      long: "animate-model: crystal spin"
```

## Presets and playback

Define public presets by top-level ID in the following directories. The server infers `type` from the directory. Examples omit it. An explicit matching value works, while a null or conflicting value rejects the whole reload and preserves previous presets. Nested fields are unaffected. All presets share an ID space. Omit spaces and reserve `*` for stopping everything. Presets are sent to players.

Dots belong to IDs. Define `preview` under `cameras/` and `preview.snow` under `environments/`, then run `play-effect: preview.snow`. Environment and screen `condition` and `permission` checks run on the server. Players who fail them do not receive those presets. Nested content still uses normal field paths.

| Directory and example | Type | Contents |
| --- | --- | --- |
| [cameras](../../../../../server-plugin/src/main/resources/cameras/example.yml) | camera | Camera, zoom and paths |
| [models](../../../../../server-plugin/src/main/resources/models/example.yml) | model | Model geometry, locators and animation |
| [particles](../../../../../server-plugin/src/main/resources/particles/example.yml) | particle | Bedrock particles |
| [sounds](../../../../../server-plugin/src/main/resources/sounds/example.yml) | sound | Spatial audio |
| [sprites](../../../../../server-plugin/src/main/resources/sprites/example.yml) | sprite | World textures and frame sequences |
| [trails](../../../../../server-plugin/src/main/resources/trails/example.yml) | trail | Entity trails |
| [shockwaves](../../../../../server-plugin/src/main/resources/shockwaves/example.yml) | shockwave | Block shockwaves |
| [gifs](../../../../../server-plugin/src/main/resources/gifs/example.yml) | gif | Animated world images |
| [environments](../../../../../server-plugin/src/main/resources/environments/example.yml) | environment | Weather, time, fog and six-sided skies |
| [screen-effects](../../../../../server-plugin/src/main/resources/screen-effects/example.yml) | screen | Transitions, tint, blur and post-processing |

Each directory loads YAML recursively. First installation supplies examples. Duplicate IDs across directories reject the batch and log both sources while preserving active settings. For [third-party client factories](extension-guide.md#custom-client-world-effects) create `effect-extensions/` and specify a custom `type`. Built-in types are rejected there.

These actions also work in GUI action lists on either side.

| Action | Behavior |
| --- | --- |
| `play-effect: focus` | Play by ID. Replaying resets time. Only one camera is active |
| `play-effect: crystal` | Place a world model at a fixed position in front of the player's view at startup |
| `animate-model: crystal pulse` | Keep anchor and expiry and start the new clip at frame zero |
| `animate-model: orbit` | Omit the name to resume entity state selection or the static pose without mappings |
| `play-effect: sparks` | Create an emitter. Existing particles continue after emission stops until their lifetime or instance expires |
| `stop-effect: crystal` | Remove this instance. `stop-effect: *` clears all instances and the camera |

All types use `duration-ticks` from 1 to 72000, default 60. World effects use `distance` for initial forward distance, default 3, with world offsets `offset-x`, `offset-y` and `offset-z`.

- **camera** accepts `fov-scale`, `yaw`, `pitch`, `roll`, `shake`, `fade-ticks` and third-person `distance`. Angles are relative to the camera. Fades interpolate smoothly. Stopping restores immediately without changing player direction or options.
- **model** uses `geometry`, `texture`, optional `animations`, `clip` and `scale`. [Generic Models](#blockbench) can embed textures and clips. One block equals 16 model pixels. Additional models preserve hitboxes and original entities.
- **particle** references particle JSON in `particle`. The emitter uses its own texture. Quads face the camera.
- **sprite** uses one `texture` or 1–256 ordered `frames`. `frame-ticks` defaults to 2. `loop` defaults to true. Disabling it holds the last frame. Camera-facing quads use `width` and `height` in blocks and `roll` in degrees.
- **sound** takes an event such as `minecraft:block.amethyst_block.chime` in `sound`. It uses the player audio category with `volume` 0–4 and `pitch` 0.5–2. It plays once by default or repeats with `loop: true` until stopped. Its position follows the entity or bone locator.

### Camera paths

A `path` under `cameras/` controls position, yaw, pitch, roll and FOV. Supply 2–512 nodes with strictly increasing integer `tick` values from 0 to `duration-ticks`. `x`, `y`, `z`, `yaw`, `pitch` and `roll` default to zero and `fov-scale` to 1. Outside the timeline, hold the nearest endpoint. Nodes ease in and out by default. `smooth: false` selects linear interpolation. Yaw and roll take the shorter arc. `fade-ticks` defaults to 0 and sets transition time back to the game camera.

- `space: relative` starts at the viewing entity's eyes, with world-axis offsets and relative yaw and pitch. Enable `collision` to check blocks from the eyes toward the target and stop before walls. Maximum offset length per node is 128 blocks.
- `space: world` uses absolute coordinates and angles within the loaded client world. It moves no player and requests no chunks. Replace `survey` coordinates with your own location.

### State clips and animation events

After `effects.attach(viewer, 'orbit', targetUuid)`, `state-clips` checks `death` for dead targets with idle fallback. Live priority is `hurt`, `attack`, `use`, `ride`, `swim`, `sneak`, `heal`, current movement state, `air`, `sprint`, `walk`. Skip missing states, then fall back to `idle` or the preset `clip`. Manual clips pause selection. `blend-ticks` accepts 0–20 with immediate switching by default. Interrupting a transition starts from the current pose. Old particles and sounds release immediately.

Base and bone `state-clips` under `animation-layers` share one sample per instance per game tick but can use different clips. The default [acrobat model](../../../../../server-plugin/src/main/resources/models/example.yml) stretches the crystal with `lift` on jump and opens the ring with `expand`. Layers without jump or fall clips can use `air`.

| State | Trigger and duration |
| --- | --- |
| `jump` | Leave the ground moving up. Ends on descent, landing or after 6 ticks |
| `fall` | Lose height in air. Loop clips for sustained descent |
| `land` | Touch ground after jumping or falling, for up to 6 ticks |
| `climb` | Stay on a climbable block such as a ladder |
| `heal` | Health increases between consecutive ticks on the same live target with unchanged maximum. Lasts 6 ticks. Continuous healing triggers once and damage ends it immediately |

Use short non-looping jump, land and heal clips. First attachment, temporary target loss and entity changes reset the health baseline. Riding, swimming, being in liquid, player flight and elytra gliding suppress those movement states. Client selection uses synchronized position and health and never decides server healing.

Bone `locators` accept three-value offsets or objects with `offset` and `rotation`. Index `particle_effects` and `sound_effects` by seconds in the animation. Each time accepts an object or array. Insert this fragment in a clip.

```json
{
  "particle_effects": {
    "0": {"effect": "tip-trail", "locator": "tip"},
    "0.2": {"effect": "sparks", "locator": "tip", "bind_to_actor": false}
  },
  "sound_effects": {"0.15": {"effect": "chime", "locator": "tip"}}
}
```

`effect` must reference a public preset of the same type. Omitting `locator` uses the model anchor. Events run on client ticks. Time zero fires at startup and each loop. Crossed timestamps fire in order without duplicate render-frame events. Sounds move every tick. Particle emitters follow the locator by default. Set `"bind_to_actor": false` on a particle event to keep its emitter at the position and orientation where it fired, for example for impact dust. Without a locator this captures the model anchor. Switching the main clip or stopping the parent still clears its children. The flag does not change sounds. Event clips last 0.05–3600 seconds and support up to 128 events by default. Damage and item decisions stay on the server.

## Concurrent instances of one preset {#scene-placement}

Since 1.7.0, call `EffectManager.playScene` on the viewer's owning thread. This crystal starts at world coordinates and travels 0.02 blocks per tick along X for up to 100 ticks. Use a new UUID for another cast. To end this one early, call `effects.stopScene(viewer, "crystal", instance)` in a later task.

```java
UUID instance = UUID.randomUUID();
ScenePlacement placement = new ScenePlacement(instance, null,
    x, y, z, 0.02, 0, 0, 0, 0, 0, 1, 1, 1, 100, false);
boolean sent = effects.playScene(viewer, "crystal", placement);
```

- Import `ScenePlacement` from `pers.neige.engine.common.network`. Passing a target UUID as the second argument makes the position a world-axis offset. Set the final flag to follow body rotation. Velocity is followed by yaw, pitch and roll in degrees, then scale on three axes. The lifetime is 1 to 72000 ticks.
- Models and particles work directly. Third-party world assets require `allow-placement: true` in the preset and a local factory. Both calls return `false` for clients without `scene-placement-v1`. Ordinary playback remains available.
- With `per-target: true`, attachments of one preset are keyed by target UUID. Use `follow-yaw`, `show-in-first-person` and `render-range` (1 to 128 blocks) to control rotation and visibility. `linked-clip` with `commit-tick` can cancel a scene when an animation is interrupted early. Target and instance entries share a limit of 64.

## Asset formats and limits

Place files under `plugins/NeigeEngine/resources/assets/neigeengine/` and reference `neigeengine:subdirectory/filename`. Run `neigeengine resources reload` to update the manifest. `neigeengine reload` reloads presets and actions, clears active instances and resends bindings. During development try `/neigeengine resources refresh` on the client.

| Format | Supported features | Example |
| --- | --- | --- |
| [Bedrock geometry](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.12.0?view=minecraft-bedrock-stable) | First geometry, bone hierarchy, pivots, rotations, locators, cube origin, size, inflate, box UV and per-face UV with omitted faces or negative uv_size for flipping | [crystal.geo.json](../../../../../client-mod/src/main/resources/assets/neigeengine/models/crystal.geo.json) |
| Skeletal animation | Positive animation_length, boolean loop, keyframes in seconds, rotation, position and scale with numbers or [MoLang expressions](#model-molang) per axis | [crystal.animation.json](../../../../../client-mod/src/main/resources/assets/neigeengine/animations/crystal.animation.json) |
| [Bedrock particle](particles.md) | Instant and steady emission, looping, point, sphere, disc, box, local space, motion, collision, size and tint curves and flipbooks | [sparks.particle.json](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/sparks.particle.json) |

For frame swaps, NeigeEngine also accepts `"visible": {"0": false, "0.2": true, "0.5": false}` or a fixed boolean on each animated bone. Bones start visible and switch at each timestamp. Hidden subtrees skip mesh drawing while locators and the animation clock continue to update.

#### Bedrock keyframes {#bedrock-keyframes}

Use this value for `bones.root.position`. X approaches 4 linearly during the first second. At exactly 1 second it jumps to 8 and holds until 2 seconds, then follows a Catmull-Rom curve from 12 to 16.

```json
{
  "0": [0, 0, 0],
  "1": {"pre": [4, 0, 0], "post": [8, 0, 0], "lerp_mode": "step"},
  "2": {"post": [12, 0, 0], "lerp_mode": "catmullrom"},
  "3": [16, 0, 0]
}
```

The incoming segment targets `pre`. At the key and on the outgoing segment the value starts at `post`. If only one side is present, both use it. Both sides can use model expressions. Interpolation defaults to linear. A starting key with `lerp_mode` set to `step` holds until the next key. Otherwise `catmullrom` on either end selects a curve. The game reports an invalid bone channel and keeps the remaining channels.

See [tip.particle.json](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/tip.particle.json) for a directional point source. Particles support [bounded arithmetic](particles.md). Models also support [initialization and pre-animation scripts](#model-molang). Select assets dynamically with NeigeItems conditions or JS branches. Meshes and sorted keyframes are cached per preset. Refresh validates models, animations, locators and active children. Invalid particle groups release. On success, particles restart, models keep elapsed time and one-shot sounds do not replay.

Each client supports 128 primary instances, including up to 16 additional scene instances. By default, animation children are capped at 32 overall and 16 per parent. Excess events are skipped. Each emitter supports up to 256 particles. Additional instances beyond 128 blocks from the camera skip drawing. [Mob replacements](living-models.md) follow vanilla entity visibility and revert to vanilla on invalid resources.

### Bedrock animation event limits

Set any of these **client JVM arguments** in the launcher and restart. Invalid values fall back to the corresponding default. Presets and resource packs cannot raise these limits.

| Example argument | Scope | Accepted integers | Default |
| --- | --- | --- | --- |
| `-Dneigeengine.bedrock.maxAnimationEvents=256` | Particle and sound events per clip | 1–512 | 128 |
| `-Dneigeengine.bedrock.maxParticleChildrenPerModel=32` | Simultaneous children per parent | 1–512 | 16 |
| `-Dneigeengine.bedrock.maxParticleChildren=64` | Simultaneous animation children across the client | 1–1024 | 32 |

Each array element at a timestamp counts separately. Strict parsing rejects clips above the event limit. The in-game loader warns, keeps bone animation and skips all particle and sound events in that clip. During playback both active limits apply. Particles and sounds share the counts, and only particles can use the extra slots. Higher limits can increase simulation and rendering costs, especially with many models or long-lived emitters.

### Blockbench

Since 1.1.0 both 26.3 and 1.20.1 can read **Generic Model** projects from Blockbench 4.x and 5.x. Start a Generic Model, name the groups that need animation, import PNGs and create an animation in the Animate tab. Embed the images and save a regular uncompressed `.bbmodel` project. Check that the model format is `free`. Other project types share the same file extension. See [Blockbench's format notes](https://blockbench.net/wiki/docs/bbmodel/).

**Try the bundled model**. New installations have a [prism preset](../../../../../server-plugin/src/main/resources/models/example.yml) and [prism.bbmodel](../../../../../client-mod/src/main/resources/assets/neigeengine/models/prism.bbmodel). Use `play-effect: prism` in an existing client key action, switch with `animate-model: prism pulse` and stop with `stop-effect: prism`. On upgraded installations, copy just the `prism` section to its own file if the preset is missing.

![Blue triangular mesh with orbiting amber shards on Forge 1.20.1](../../../../images/blockbench-prism.png)

Here the test server sent a 4.10 version of the model to Forge 1.20.1. The blue crystal uses an embedded texture. The orbiting shards use `amber.png` next to the project. If you see only one color, check the face texture indices and the external PNG path.

![The same model on an armor stand, in hand and in the hotbar on NeoForge 26.3](../../../../images/blockbench-equipment.png)

On NeoForge 26.3, [item model rules](item-models.md) display the bundled 5.x project on an armor stand, in the player's hand and in the hotbar. Adjust scale and offsets separately for each view.

**Load your project**. Put `wings.bbmodel` in `plugins/NeigeEngine/resources/assets/neigeengine/models/`. Create `plugins/NeigeEngine/models/wings.yml` as shown below. Omit `clip` for a static model.

```yaml
# Reusable scene, entity, item or block preset.
wings:
  # Load the project from the resource pack. Embed the PNGs if possible.
  geometry: neigeengine:models/wings.bbmodel
  # Case-sensitive name from the Animate tab.
  clip: idle
  # At scale 1, 16 model pixels equal one block.
  scale: 1.0
```

Run `neigeengine resources reload` and `neigeengine reload`. Wait for the resource pack to apply before activating the preset. Players receive the actual project. Review local path metadata, notes, scripts and distribution rights. Prepare a separate distribution copy if necessary.

- **Textures**. Omit `texture` to use embedded PNGs. Otherwise the loader resolves a missing image using `relative_path` inside the same resource namespace, falling back to the texture file name when the field is absent. It accounts for the path convention before 4.10. Use lowercase resource names. The client never opens absolute file paths or remote URLs. Setting `texture` explicitly replaces all materials with one PNG. Unassigned faces are white. Faces with a null texture are omitted.
- **Geometry**. Use cubes, box UVs, individual face UVs rotated in 90° increments and meshes with triangular or quadrilateral faces. Mesh normals are flat. Multiple PNGs are packed into one atlas on load. Keep UVs inside each image for multi-texture projects. UV dimensions come from each texture or the project resolution in older projects. Hidden groups and elements and those excluded from export are skipped.
- **Bones and animation**. Give each group a unique bone name. `$root` is reserved. Name locators separately. The usual `main-hand`, `off-hand`, `sit0` and [layer conventions](living-models.md) apply. Local Euler rotations, position, scale, two values per key, looping, linear and step interpolation are supported. Catmull-Rom and Bézier curves are approximated with 64 subdivisions per segment at load time. Non-looping clips hold the final frame. An external Bedrock `animations` file adds clips and overrides matching names. Sound and particle events use `effect` to reference engine presets.
- Reuse the preset for world effects, [entities and attachments](living-models.md), [inventory icons, gear, held items and blocks](item-models.md) or [navigation arrows](navigation.md). Arrows still use a static directional model. There is no standalone Generic Model GUI widget. The engine does not execute project scripts, timeline instructions or external audio paths.
- **Troubleshooting**. Search the client log for `Blockbench model` and the resource path. The group and cube limits below apply. Each triangle or quad counts as one face. All faces including cubes share a cap of six times the cube limit. Each project allows up to 16 MiB, 64 levels, 512 locators, 512 clips, 32,768 keys and 131,072 compiled samples. Each preset uses up to 32 PNGs totaling 16 MiB, with an atlas up to 4096 pixels per side and 8,388,608 pixels in area. All live atlases together are capped at 512 textures and 33,554,432 pixels. [Server resource limits](resources.md) also apply.

### Model animation and materials {#model-animation}

Download `pinion.bbmodel` from the [Wing Atelier](gallery.md#wing-atelier). Compare [two poses from the same flap](gallery.md#wing-skinning), then see the material in game with [Iris and Oculus](gallery.md#wing-shaders).

Both 1.2.0 clients include [aurora.bbmodel](../../../../../client-mod/src/main/resources/assets/neigeengine/models/aurora.bbmodel). Save the following preset in `plugins/NeigeEngine/models/aurora.yml`, run `neigeengine reload`, then bind `play-effect: aurora` to a client key. Switch with `animate-model: aurora pulse` and stop with `stop-effect: aurora`.

```yaml
# Preset ID.
aurora:
  # Includes textures, an armature and animations.
  geometry: neigeengine:models/aurora.bbmodel
  # Flex the top of the gem while the ring rotates independently.
  clip: spin
  # Play for ten seconds.
  duration-ticks: 200
  # Center the gem in the view.
  offset-y: -0.25
```

![Teal transition frame and the pink emission layer on NeoForge 26.3](../../../../images/blockbench-aurora.png)

The 26.3 test pack in this screenshot includes a deliberately broken scale channel. The other tracks and materials keep working.

#### Exporting Generic Models

- With `quaternion_interpolation` on a linear rotation track, spherical interpolation includes the bind rotation and follows the short arc. A turn from 170° to −170° travels about 20°. Use Euler keys or intermediate poses for a full turn. With `rotation_global`, orientation is relative to the model and follows the entity or item. Step keys and split values still work. Curved tracks with expressions or quaternion rotations fall back to linear or spherical interpolation with a warning.
- Place meshes and bones under an Armature. A bone origin is relative to its parent and mesh vertices are relative to the mesh origin. For each `armature_bone`, the loader checks `vertex_weights` by the first six characters of the mesh UUID plus a colon and the vertex key, then the legacy bare key. Supply finite nonnegative weights. The four strongest positive influences are normalized. Unweighted points stay in place. CPU linear blend skinning recalculates face normals. Cubes still follow ordinary groups.
- A 16 × 32 PNG with 16 × 16 UVs gives two vertical frames. Set `frame_time` in ticks and choose `loop`, `backwards`, `back_and_forth` or `custom` for `frame_order_type`. For custom playback, `frame_order` can be `0:8 1:4 0`. Indices start at zero. An omitted duration uses the default. The sequence repeats independently of clip switches. For a static tall image, match the UV aspect ratio to the entire image.
- With `frame_interpolate: true`, adjacent frames including the loop boundary are blended at load time for each tick. Playback changes only UV offsets. Sequences can span up to 65,536 ticks. If the expanded strip exceeds the per-image size or area budget, playback uses discrete frames. Invalid indices or durations use the first frame.
- Place `gem_e.png` beside the Bedrock texture `gem.png`. Transparent pixels do not glow. Generic Models use matching `group` values. Set the base `pbr_channel` to `color`. Use the engine's `emissive` channel for a separate RGBA layer, or the green channel of `mer` to control emission of the base color. The independent layer takes precedence. Match the base width and either one frame or the full strip height. A preset `texture` override replaces the project materials. Full-bright emission does not light nearby blocks or entities.

#### Model bloom {#model-bloom}

Both clients (26.3 from 1.8.0 and 1.20.1 from 1.9.0) can draw a soft halo around selected regions of world models and living entity replacements. Add `bloom` next to `geometry` in a preset under `models/`. The example enables this optional effect and keeps the default numeric values.

```yaml
# Preset ID.
glowing-gem:
  # Bedrock geometry.
  geometry: neigeengine:models/gem.geo.json
  # Base texture next to the optional mask.
  texture: neigeengine:textures/models/gem.png
  # Bloom settings for this model.
  bloom:
    # Enable the effect.
    enabled: true
    # Overall gain.
    intensity: 1.3
    # Balance between the two halos.
    radius: 1.0
    # Narrow halo strength.
    near-strength: 0.68
    # Wide halo strength.
    far-strength: 0.52
```

For Bedrock, place a matching `gem_bloom.png` beside the base texture. White selects the full base color. Black or transparent selects none. The maximum RGB channel times mask alpha scales the base color and alpha. If the mask is missing or its dimensions differ, the client uses an explicit `emissive` texture or `gem_e.png` and applies `emissive-intensity`. Generic Models follow the animated `emissive` or `mer` layer described above. A model without a source produces no halo. A separate mask does not add a full-bright layer.

`intensity` sets overall strength (0 to 4). `near-strength` and `far-strength` weight the two blur widths (0 to 2 each). Increasing `radius` (0.25 to 4) shifts more light into the wider blur at constant total strength. It has no effect with only one width enabled. Zero intensity or two zero weights disable bloom. Out-of-range values skip bloom and keep the model visible.

Run `neigeengine reload` and try the client action `play-effect: glowing-gem`. A model can opt in independently. It shares range, strength, blur settings and depth tests with [ordinary glow](item-models.md). Each model contributes once. Use `entity-glow: start` to include ordinary emission, `entity-glow: stop` to disable both while keeping full-bright textures, and `entity-glow: default` to restore the configured defaults. Disabling model bloom still allows ordinary glow on emissive textures.

Set the client JVM option `-Dneigeengine.bloom=medium` to choose quality. The narrow pass defaults to half resolution and follows global quality and resolution limits. `low` combines both weights in that pass. `medium` adds a wide halo at half its width and height when needed. `high` halves both dimensions again for an outer halo. `off` and unknown values disable glow post-processing. Model bloom reserves up to 128 draws and 262,144 quad vertices per frame. Models beyond this budget fall back to ordinary emission glow if enabled and space permits. GUI previews, active Iris or Oculus shader packs and unsupported targets retain existing emission.

#### Common MoLang expressions

Use [MoLang](https://learn.microsoft.com/en-us/minecraft/creator/documents/molang/syntax-guide) in Bedrock animation `bones` or in each axis of Generic Model `data_points`. Each axis takes a numeric result. This Bedrock clip moves up and down once every two seconds. Time is in seconds and trigonometric functions use degrees. Set `animation_length` explicitly where possible. Otherwise the last timed key determines the duration, or 3600 seconds for expression-only clips.

```json
{
  "animation_length": 2,
  "loop": true,
  "bones": {
    "root": {
      "position": [0, "math.sin(q.anim_time * 180) * 6", 0],
      "rotation": [0, "t.speed = q.is_sneaking ? 90 : 180; return t.speed * q.anim_time;", 0]
    }
  }
}
```

| Feature | Supported names |
| --- | --- |
| Time and speed | `q.anim_time` for the current clip, `q.life_time` for entity age or playback time, `q.ground_speed` and `q.vertical_speed` in blocks per second |
| Entity snapshot | `q.health`, `q.max_health`, `q.head_x_rotation`, `q.head_y_rotation`, `q.body_y_rotation`, `q.body_x_rotation` (pitch) |
| State | `q.is_alive`, `q.is_on_ground`, `q.is_sneaking`, `q.is_moving`, `q.is_sprinting`, `q.is_swimming` |
| Operators | Arithmetic, remainder, parentheses, comparison, `!`, `&&`, `\|\|`, ternary, `true`, `false`, assignment and `return` |
| Math | Use the `math.` prefix with `pi`, `sin`, `cos`, `asin`, `acos`, `atan`, `atan2`, `abs`, `floor`, `ceil`, `round`, `trunc`, `sqrt`, `exp`, `ln`, `pow`, `min`, `max`, `mod`, `min_angle`, `clamp`, `lerp` and `lerprotate` |

Use `q.` or `query.`. Temporary variables (`t.` or `temp.`) last for one evaluation. Variables (`v.` or `variable.`) persist per world playback instance and are isolated across entities and resource reloads. Item views evaluate each pass independently. Without an entity the playback clock is used and health, speed and orientation default to zero. Base cycles on time, since a model can be drawn multiple times.

Expressions compile on load. Each allows 1024 characters, 128 expression nodes, 32 nesting levels and 32 temporary variables. Each playback retains up to 128 ordinary variables. Loops and dice share 1024 iterations per expression and 16384 per pose pass. Exhausted execution budgets, division by zero and non-finite results yield zero. Particles, actions and server JavaScript retain their own rules.

At the same instant, the model, glow layer and locators start from the same variable values. A locator that visits only some bones preserves the writes on other bones for the next frame. After 128 distinct names, writes to existing variables still work and new names are ignored.

#### Model expressions in 1.3.0 {#model-molang}

Both clients use the same compiler. All 61 entries in the [MoLang math reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/molangreference/examples/molangconcepts/mathfunctions?view=minecraft-bedrock-stable) are available, including the constant `math.pi`. The functions above are joined by `math.sign`, `math.copy_sign`, `math.inverse_lerp`, `math.hermite_blend`, `math.random`, `math.random_integer`, `math.die_roll` and `math.die_roll_integer`. Use `math.ease_in_out_quad(start,end,progress)` for easing. Combine `in`, `out` or `in_out` with `sine`, `quad`, `cubic`, `quart`, `quint`, `expo`, `circ`, `back`, `elastic` or `bounce`. Random draws repeat for the same expression, playback and instant.

**Model inputs**　Add this optional NeigeEngine extension to the root of a Generic Model or Bedrock geometry file, alongside `textures` or `minecraft:geometry`. Check the exported file because editors may remove extension data.

```json
{
  "neigeengine:molang": {
    "arrays": {"height": [2, 6]},
    "properties": {"mode": "wave"},
    "initialize": ["v.index = 1;"],
    "pre_animation": ["v.limit = q.property('mode') == 'wave' ? array.height[v.index] : 0;"]
  }
}
```

Use `math.sin(q.anim_time * 180) * v.limit` for the Y position of `root`. Initialization runs on the first frame. Pre-animation runs before sampling bones. Repeated passes for the same instant start from the same values. Each script list allows 32 expressions. Arrays and properties each allow 128 names, and an array holds up to 128 numbers, booleans or strings. Use single quotes for case-sensitive strings in expressions. Array indices truncate fractions, clamp negatives to zero and wrap at the array length.

- `t.p.a=3; v.copy=t.p; t.p.a=4; return v.copy.a;` returns 3. Struct fields use dot access and assignments preserve the copied value.
- `t.n=0; loop(10,{t.n=t.n+1; t.n>=4?break;}); return t.n;` returns 4. Enclose loop bodies in braces. Nested blocks, early returns and `continue` are supported.
- `for_each(t.r,c.riders,{t.total=t.total+t.r->q.health;}); return t.total;` sums the health of up to 32 direct passengers. The same read-only arrow operator works with `c.vehicle` and `c.player`. Their snapshots include position, age, health, orientation and basic state.
- `q.timer_flag_2 ?? 9` returns 9 for missing data and preserves a real zero. Use `q.any`, `q.all`, `q.approx_eq`, `q.in_range`, `q.count` and `q.combine_entities` to combine values. Short-circuit evaluation skips inactive branches.

**Query coverage**　Use `c.` as shorthand for `context.`. A world model without an actor can read local player health with `c.player->q.health`.

| Context | Examples and limits |
| --- | --- |
| Time and camera | `q.state_time` counts from the start of the clip. `q.delta_time` measures time between snapshots, `q.frame_alpha` gives partial ticks and `q.key_frame_lerp_time` gives progress between keys. Use `q.camera_rotation(1)`, `q.distance_from_camera`, `q.camera_distance_range_lerp(2,8)`, `q.time_of_day` or `q.moon_phase` |
| Bones and position | Axis indices 0, 1 and 2 mean X, Y and Z in `q.position(0)`, `q.position_delta(1)` and `q.movement_direction(2)`. Use `q.bone_origin('root').y`, `q.bone_rotation('root').x` and `q.bone_aabb('root').max.z` for a bone’s initial pose and its own mesh bounds. `q.get_locator_offset('tip',1)` returns a raw locator offset |
| Items and entities | Try `q.is_item_equipped('off_hand')`, `q.is_item_name_any('slot.weapon.mainhand',0,'minecraft:bow')`, `q.equipped_item_any_tag('slot.weapon.mainhand','minecraft:swords')`, `q.hurt_time`, `q.is_riding`, `q.is_on_fire` or `q.is_gliding`. Use Java Edition item IDs and tags. Mob-specific state depends on client synchronization |
| Missing data | The parser recognizes names from the [query index](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/molangreference/examples/molangconcepts/queryfunctions?view=minecraft-bedrock-stable). Client values come from `Molang`, `MolangSnapshot` and `BedrockModel.bindGeometry`. Bedrock component groups, behavior packs, world seeds, some server AI, controller and renderer states are unavailable. Missing numbers evaluate to zero. Use `??` for a fallback. Misspelled names still trigger track fallback |

**Previous pose**　`q.bone_orientation_trs('root').r.y` reads a model-space angle from the previous completed base pass. Use `.t` for translation and `.s` for scale. `q.bone_orientation_matrix('root')[13]` gives Y translation in a column-major matrix. Each playback tracks up to 32 requested bones. Use `??` for the first sample. A repeated draw or locator cannot advance this snapshot. Hidden bones, separate skin joints and stateless item views may have no pose. Decomposing mirrored or singular transforms may lose orientation.

**World and entity data**　Use `q.heightmap(q.position(0),q.position(2))` for world surface height and `q.above_top_solid(x,z)` for Java Edition’s motion-blocking height. `q.relative_block_has_any_tag(0,-1,0,'minecraft:logs')` checks the block below. Each snapshot serves up to 32 positions requested on the previous sample, from loaded chunks only. `q.block_state('axis')` and `q.has_block_state('axis')` read the current position. Frame times use 30 intervals between playback snapshots. `q.average_frame_time(4)` averages the last five. `q.scoreboard('coins') ?? 0` reads from the first 128 synchronized objectives. Armor slots 0–3 run from head to feet. Material and texture queries return Java equipment names. Forge 1.20.1 estimates jumping from upward motion off the ground. Variant IDs, jumping, swing durations and swimming abilities may differ from Bedrock.

**Porting missing values**　Version 1.3.0 recognizes 306 stable query names. 240 have dedicated evaluation or data bindings. Supply missing values in `initialize` or `pre_animation`. For example, `v.query.timer_flag_2=q.anim_time<1;` makes the existing `q.timer_flag_2` key true during the first second. `v.query.get_pack_setting.size=4;` supplies `q.get_pack_setting('size')`. A fallback preserves real zero and false values and stays local to its playback when an arrow reads a rider. Expressions cannot run JavaScript, access files or perform network requests. Full Bedrock behavior packs and animation controllers are outside the model interpreter.

<details>
<summary>66 queries without a direct data source in 1.3.0 (q. omitted)</summary>

```text
block_face can_damage_nearby_mobs cape_flap_amount
client_memory_tier cooldown_time cooldown_time_remaining
effect_emitter_count effect_particle_count equipped_item_is_attachable
eye_target_x_rotation eye_target_y_rotation facing_target_to_range_attack
get_actor_info_id get_level_seed_based_fraction get_pack_setting
had_component_group has_any_leashed_entity_of_type heartbeat_interval
heartbeat_phase is_attached is_attached_to_entity
is_avoiding_block is_avoiding_mobs is_bribed
is_celebrating_special is_cooldown_category is_delayed_attacking
is_emoting is_ghost is_idling
is_jump_goal_jumping is_lingering is_on_screen
is_orphaned is_pack_setting_enabled is_pack_setting_selected
is_persona_or_premium_skin is_ram_attacking is_selected_item
is_stalking item_slot_to_bone_name kinetic_weapon_damage_duration
kinetic_weapon_delay kinetic_weapon_dismount_duration kinetic_weapon_knockback_duration
last_hit_by_player leashed_entity_count life_span
log out_of_control server_memory_tier
shield_blocking_bob skin_id spellcolor
structural_integrity surface_particle_color surface_particle_texture_coordinate
surface_particle_texture_size ticks_since_last_kinetic_weapon_hit time_since_last_vibration_detection
timer_flag_1 timer_flag_2 timer_flag_3
total_emitter_count total_particle_count touch_only_affects_hotbar
```

</details>

#### Missing animations

Search the client log for `animation/texture fallback` and check the resource, clip, bone and channel. Invalid tracks use the rest pose while other tracks continue. If an external clip is invalid, a usable embedded clip with the same name takes precedence. A known clip with unreadable content can display a static pose. Misspelled clip names are still errors. Structural, base texture, geometry and budget checks remain strict. After repeated pack refreshes, stop playback and release caches to verify the atlas count and pixel total return to zero.

If an optional Generic Model glow mask is missing, has the wrong dimensions or fails PNG decoding, the affected material keeps its base color. For invalid frame settings check the values and types of `frame_time` and `frame_order`.

#### LabPBR and third-party shaders {#pbr-study}

Version 1.3.0 adds optional [LabPBR](https://shaderlabs.org/wiki/LabPBR_Material_Standard) support to runtime Generic Model atlases. Players install their own loader and shader pack. Base color and emission still render without them. No server shader dependencies are required.

| Tested game | Loader and renderer | Shader pack |
| --- | --- | --- |
| 26.3 NeoForge | Iris 1.12.3 and Sodium 0.9.4 | Complementary Reimagined r5.10.1 with RP Support set to labPBR |
| 1.20.1 Forge | Oculus 1.8.0 and Embeddium 0.3.31 | Same settings. Older loaders can report unknown variables for newer biomes or lighting effects |

**Generic Models**　Give the textures of a material the same `group` in Blockbench and point faces at `color`. Set `pbr_channel` for each map. Use the width of the base texture and the height of either its full strip or one frame. Single frames repeat across the strip. All channels share UV placement and frame timing. A preset-level `texture` override replaces the project material.

| Channel | Interpretation |
| --- | --- |
| `normal` | OpenGL tangent-space normals for Generic Models. X is preserved and Y is flipped to DirectX convention |
| `height`, `ao` | The red channels of grayscale maps go into normal A and B respectively. White means the highest surface or full visibility. Converted height is at least 1 |
| `mer` | Red ≥ 128 selects generic metal 255. Otherwise dielectric F0 is about 4%. Green becomes emission from 0 to 254. Blue is treated as linear roughness and smoothness is `1 - sqrt(B / 255)` |
| `labpbr_normal`, `labpbr_specular` | These NeigeEngine extensions take precedence over conversion for their respective maps. Supply packed RGBA data for predefined metals, subsurface scattering, custom F0 or preconverted normals. Preserve RGB in transparent pixels |

Bedrock models with ordinary resource textures follow the loader’s rules for sibling `_n.png` and `_s.png` files. The separate `_e.png` pass remains active. Check for overlapping emission. [Material standards](https://shaders.properties/current/how-to/pbr_standards/) vary by shader pack. Verify entity support. The loader and shader pack control lighting, tangents, parallax, reflections and shadows. Some packs ignore optional channels.

**Cost and diagnostics**　The 32 Mi pixel budget counts base, normal and specular layers. If the two extra layers exceed it, only the base atlas is allocated. Three 2048 × 2048 RGBA8 images take about 48 MiB before decoding, reload and driver overhead. Failures fall back per map. Check groups, dimensions and pack settings, then verify that `blockbench-pbr` is true, `blockbench-pbr-loads` increases on first sampling or reload, and `blockbench-pbr-failures` stays at zero. Confirm release after pack or server changes. Validate other loader versions, packs and graphics backends separately.

### Bedrock model complexity limits

On both 26.3 and 1.20.1, each model supports up to 256 bones and 2048 cubes by default. The cube count includes all bones and must be at least one. To load larger models, add either or both options to the **client JVM arguments** in the launcher and restart the client.

| Example argument | Accepted integers | Default |
| --- | --- | --- |
| `-Dneigeengine.bedrock.maxBones=512` | 1–1024 | 256 |
| `-Dneigeengine.bedrock.maxCubes=4096` | 1–8192 | 2048 |

Removing an option or setting an invalid value restores its default independently. Server presets and resource packs cannot raise these local limits. Larger models can increase memory use and rendering cost. The maximum depth stays at 64 levels, with up to 512 locators.

Search the game instance’s `logs/latest.log` for `Bedrock geometry` and the model's resource path. The message `bones=257, limit=256` means the model has one bone too many. The message `cubes=0, minimum=1` means there are no cubes. For `duplicate bone`, check the named bone and its references. Raising the limit cannot fix duplicate names.

## World changes

Coordinates and entity IDs may recur across dimensions. World unload clears models, particles, locator sounds, costumes and [world projections](overlays.md). Replay after arrival if needed. HUDs, bindings, ordinary item rules, resource cache and server connection persist. Server changes start a new session.

Travel between the Overworld and Nether on one backend without reloading. First confirm a fixed model, particles, locator sound, attached model, entity appearance and both projections. Check `neige-effects`, `neige-overlays` and server `overlays` for cleanup. Update variables on the retained HUD, trigger the same preset in the new world and check again after returning. Restore position, game mode and configuration.

`neige-effects.scene-sounds` counts started, unreleased scene sounds including locator audio. `items.costumes` counts temporarily dressed targets. These and `particle-textures` and `particle-pixels` reset to zero on world change. A null audio device verifies start, update and stop only.

### Terrain collision

See the [Bedrock particle collision component](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/particlesreference/particlecomponents/minecraftparticle_motion_collision?view=minecraft-bedrock-stable). Add `minecraft:particle_motion_collision` under particle JSON `components`. Try [bounce](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/bounce.particle.json) and [expire on contact](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/expire.particle.json). Omitting it or setting `enabled` to false keeps analytical motion without querying blocks.

The client simulates individual particles at 20 steps per second against loaded block collision shapes and interpolates between steps. `collision_radius` is a box radius of 0–0.5 blocks. `coefficient_of_restitution` sets bounce speed, `collision_drag` slows on contact and `expire_on_contact` removes particles. Use finite nonnegative values. Initial and rebound speeds are capped at 80 blocks per second and acceleration magnitude at 160. At most four unseen ticks are simulated in a catch-up. Stale particles beyond that are dropped. Particles support only the [listed numeric operations](particles.md). Collision event scripts and collisions with entities are unsupported.

## Extension APIs

Get `NeigeEnginePlugin#getEffects()` on the player's thread. For a recipient `viewer`, call `play(viewer, id)`, `playAt(viewer, id, x, y, z)`, `attach(viewer, id, targetUuid)`, `animate(viewer, id, clip)` or `stop(viewer, id)`. The client resolves UUIDs in the current world. Temporarily invisible targets skip drawing while time advances. Results report acceptance. Confirm actual rendering on the client.

Client add-ons register a unique world type at initialization with `NeigeEngineMod.registerEffectType(type, factory)`. The factory reads a public preset and returns an `EffectAsset` with custom textures, render types, clips and drawing. Draw using extracted matrices, time, camera orientation and resources. Avoid world access and file loading during drawing. Duplicates and built-in overrides raise errors.

See [testing and troubleshooting](testing-and-troubleshooting.md).
