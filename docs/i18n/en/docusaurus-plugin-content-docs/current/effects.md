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
  "particle_effects": {"0": {"effect": "tip-trail", "locator": "tip"}},
  "sound_effects": {"0.15": {"effect": "chime", "locator": "tip"}}
}
```

`effect` must reference a public preset of the same type. Omitting `locator` uses the model anchor. Events run on client ticks. Time zero fires at startup and each loop. Crossed timestamps fire in order without duplicate render-frame events. Sounds move every tick. Particle position and orientation use the same bone transform per frame. Event clips last 0.05–3600 seconds and support up to 128 events. Damage and item decisions stay on the server.

## Asset formats and limits

Place files under `plugins/NeigeEngine/resources/assets/neigeengine/` and reference `neigeengine:subdirectory/filename`. Run `neigeengine resources reload` to update the manifest. `neigeengine reload` reloads presets and actions, clears active instances and resends bindings. During development try `/neigeengine resources refresh` on the client.

| Format | Supported features | Example |
| --- | --- | --- |
| [Bedrock geometry](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.12.0?view=minecraft-bedrock-stable) | First geometry, bone hierarchy, pivots, rotations, locators, cube origin, size, inflate, box UV and per-face UV with omitted faces or negative uv_size for flipping | [crystal.geo.json](../../../../../client-mod/src/main/resources/assets/neigeengine/models/crystal.geo.json) |
| Skeletal animation | Positive animation_length, boolean loop, linear numeric keyframes in seconds, rotation, position and scale | [crystal.animation.json](../../../../../client-mod/src/main/resources/assets/neigeengine/animations/crystal.animation.json) |
| [Bedrock particle](particles.md) | Instant and steady emission, looping, point, sphere, disc, box, local space, motion, collision, size and tint curves and flipbooks | [sparks.particle.json](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/sparks.particle.json) |

See [tip.particle.json](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/tip.particle.json) for a directional point source. Numeric motion and animation values run no MoLang, JEXL or Aria. Select assets dynamically with NeigeItems conditions or JS branches. Meshes and sorted keyframes are cached per preset. Refresh validates models, animations, locators and active children. Invalid particle groups release. On success, particles restart, models keep elapsed time and one-shot sounds do not replay.

Each client supports 128 primary instances, including up to 16 additional scene instances. Animation children are capped at 32 overall and 16 per parent. Excess events are skipped. Each emitter supports up to 256 particles. Additional instances beyond 128 blocks from the camera skip drawing. [Mob replacements](living-models.md) follow vanilla entity visibility and revert to vanilla on invalid resources.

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
- **Scope**. Reuse a preset for world effects, [entities and attachments](living-models.md), [inventory icons, gear, held items and blocks](item-models.md) or [navigation arrows](navigation.md). There is no standalone Generic Model GUI widget. Use ordinary groups, numeric keys and static PNGs. Weighted skinning, global rotation, quaternion interpolation, PBR and animated textures are unsupported. Scripts, timeline instructions, MoLang and external audio paths are never executed.
- **Troubleshooting**. Search the client log for `Blockbench model` and the resource path. The group and cube limits below apply. Each triangle or quad counts as one face. All faces including cubes share a cap of six times the cube limit. Each project allows up to 16 MiB, 64 levels, 512 locators, 512 clips, 32,768 keys and 131,072 compiled samples. Each preset uses up to 32 PNGs totaling 16 MiB, with an atlas up to 4096 pixels per side and 8,388,608 pixels in area. All live atlases together are capped at 512 textures and 33,554,432 pixels. [Server resource limits](resources.md) also apply.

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

The client simulates individual particles at 20 steps per second against loaded block collision shapes and interpolates between steps. `collision_radius` is a box radius of 0–0.5 blocks. `coefficient_of_restitution` sets bounce speed, `collision_drag` slows on contact and `expire_on_contact` removes particles. Use finite nonnegative values. Initial and rebound speeds are capped at 80 blocks per second and acceleration magnitude at 160. At most four unseen ticks are simulated in a catch-up. Stale particles beyond that are dropped. This subset excludes MoLang, collision event scripts and collisions with entities.

## Extension APIs

Get `NeigeEnginePlugin#getEffects()` on the player's thread. For a recipient `viewer`, call `play(viewer, id)`, `playAt(viewer, id, x, y, z)`, `attach(viewer, id, targetUuid)`, `animate(viewer, id, clip)` or `stop(viewer, id)`. The client resolves UUIDs in the current world. Temporarily invisible targets skip drawing while time advances. Results report acceptance. Confirm actual rendering on the client.

Client add-ons register a unique world type at initialization with `NeigeEngineMod.registerEffectType(type, factory)`. The factory reads a public preset and returns an `EffectAsset` with custom textures, render types, clips and drawing. Draw using extracted matrices, time, camera orientation and resources. Avoid world access and file loading during drawing. Duplicates and built-in overrides raise errors.

See [testing and troubleshooting](testing-and-troubleshooting.md).
