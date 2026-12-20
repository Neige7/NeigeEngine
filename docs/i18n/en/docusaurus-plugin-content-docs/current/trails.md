# Trails, block shockwaves and world GIFs

Save `comet`, `impact` and `flare` as YAML under `trails/`, `shockwaves/` and `gifs/` in `plugins/NeigeEngine/`. Run `/neigeengine reload`. Replaying an ID replaces that player's instance. Other viewers are independent. Playback requires `WORLD_MOTION`. Trails with `locator` also require `LOCATOR_TRAILS` (67108864) for both preset delivery and playback.

## Presets

```yaml
# Fading ribbon for a moving entity in trails/.
comet:
  # Keep for up to ten seconds.
  duration-ticks: 200
  # Sample every two ticks.
  sample-ticks: 2
  # Retain points for two seconds.
  lifetime-ticks: 40
  # Break the trail after moving over eight blocks.
  break-distance: 8
  # Width in blocks.
  width: 0.25
  # Raise one block above the feet.
  offset-y: 1
  # Integer ARGB color.
  color: -1
  # Sample texture. Omit for vanilla white concrete.
  texture: minecraft:textures/block/white_concrete.png
```

```yaml
# Lift and drop surface blocks in sequence under shockwaves/.
impact:
  # Radius in blocks.
  radius: 4
  # Maximum lift in blocks.
  height: 0.8
  # Ticks to reach the outer ring.
  travel-ticks: 20
  # Ticks from takeoff to landing per block.
  lift-ticks: 16
  # Tilt at the top of the arc.
  tilt-degrees: 12
  # Maximum downward search distance in blocks.
  ground-search: 8
  # Overall timeout. Ends early when the final block lands.
  duration-ticks: 60
```

```yaml
# Reference the bundled GIF in gifs/.
flare:
  # Namespaced GIF path in the pack.
  texture: neigeengine:media/test.gif
  # Width in blocks.
  width: 2
  # Height in blocks.
  height: 2
  # Loop after the final frame.
  loop: true
  # Pause drawing beyond this camera distance.
  render-range: 64
  # Release after five seconds.
  duration-ticks: 100
```

## GIF orientation

Omit `facing` or use `camera` for a billboard. `fixed` keeps a world orientation. Use `play-effect-at` to place it on a wall, floor or slope. `attach-effect` follows a target while maintaining orientation. Both support `roll`.

The bundled [gifs/example.yml](../../../../../server-plugin/src/main/resources/gifs/example.yml) includes `demo-flare` and `demo-fixed-flare`. Existing directories are preserved. Save this preset in `gifs/sign.yml` and keep only one definition per ID.

```yaml
# Fix orientation in world space as the camera turns.
demo-fixed-flare:
  # Use the bundled GIF.
  texture: neigeengine:media/test.gif
  # Width in blocks.
  width: 2
  # Height in blocks.
  height: 2
  # Fixed orientation. Omit to face the camera.
  facing: fixed
  # Yaw. 0 south, 90 west, 180 north, -90 east.
  yaw: 30
  # Pitch. Positive down, -90 up, 90 down.
  pitch: 15
  # Positive values rotate counterclockwise from the front.
  roll: 20
  # Loop playback.
  loop: true
  # Pause drawing beyond 64 blocks.
  render-range: 64
  # Release after ten seconds.
  duration-ticks: 200
```

Angles use degrees and default to 0. `yaw` and `roll` can exceed one turn. `pitch` accepts -90 to 90 inclusive. Only `facing: fixed` permits `yaw` and `pitch`. Use just `roll` to tilt a billboard. Unsupported modes, nulls, nonfinite values and invalid pitch reject the batch with the file and preset name.

Clients lacking fixed orientation skip those presets and commands. Supply a camera-facing alternative if needed.

## Bone and blade trails

[trails/example.yml](../../../../../server-plugin/src/main/resources/trails/example.yml) already includes `demo-blade`. To keep it separately, use `trails/blade.yml` without duplicating the ID.

```yaml
# Short trail on the weapon bone.
demo-blade:
  # Case-sensitive locator name from the geometry.
  locator: tip
  # Last up to ten seconds.
  duration-ticks: 200
  # Sample every tick to capture fast swings.
  sample-ticks: 1
  # Fade the last eight ticks of points.
  lifetime-ticks: 8
  # Restart on teleport or tip jumps over four blocks.
  break-distance: 4
  # Trail width in blocks.
  width: 0.12
```

1. Switch to third person. Trigger `entity-model: set guardian` then `attach-effect: demo-blade` in a key's actions. The default `ring` bone has a `tip` locator. The blade follows its rotation even while stationary. For automatic models, wait for the model to appear first.
2. Use `entity-model: animate slash`. After one swing and the fade, a stationary model keeps one sample. Try `entity-model: layer-set ring slash` to swing only the ring. The trail still follows. Stop with `stop-effect: demo-blade` and restore with `entity-model: restore`.
3. Place a custom locator on the bone to track, such as the blade tip. Use its geometry name. `main-hand` and `off-hand` work only if declared there. Sampling includes model scale, layers, transitions, orientation and offset. Trail `offset-x`, `offset-y` and `offset-z` add world offsets.

Omit `locator` for the entity anchor. Null, blank or non-string values reject reload. The viewer must see the target's [entity model](living-models.md). Missing models or locators draw no trail. Hiding the bone, replacing or removing the model or leaving the world ends playback. Reattach after it returns. Item or hand changes start from the new position without joining the previous swing.

## Actions on either side

Add these strings to GUI or key action lists. Choose one side per trigger to avoid duplicate playback.

| Action | Effect |
| --- | --- |
| `attach-effect: comet` | Track the current player or append a loaded entity UUID |
| `attach-effect: demo-blade` | Track the player's `tip` or append a target mob UUID |
| `attach-effect: impact` | Center on the player's feet at trigger time. The center stays fixed |
| `play-effect-at: impact 12.5 64 -8.5` | Center at the specified coordinates in this world |
| `play-effect: flare` | Show a GIF ahead. Entity and coordinate forms also work |
| `play-effect-at: demo-fixed-flare 12.5 65.5 -8.5` | Place a fixed GIF. Turn the camera or walk sideways to inspect it |
| `stop-effect: comet` | Stop the instance. `*` stops all scenes and the camera |

The Java API uses `EffectManager.play`, `attach`, `playAt` and `stop` with viewer first. Trails require entities. `play-effect` defaults to self. Fixed coordinates do not apply.

## Runtime limits and verification

- Trails sample on game ticks only. Camera motion and frame rate do not add samples. Intervals are 1–20 ticks, retaining at most 128 points. Stationary positions do not accumulate duplicates. Teleport resets the curve. Invisibility, death and world exit stop it. Check `samples`, `frames` and `vertices` in `neige-effects.world.comet`. Movement should yield at least two points and four vertices.
- For `neige-effects.world.demo-blade`, check `locator`, `samples`, `frames`, `vertices` and the drawn endpoint `x/y/z`. Rotation in place draws continuously. After eight still ticks expect one point and zero vertices. Hiding `ring` or stopping removes the entry.
- Shockwaves search down up to 16 blocks within a radius of 1–8. Only loaded ordinary surfaces with full collision qualify. Skip block entities, waterlogged blocks and covered faces. Blocks rise in distance order and return along parabolas. Replaced blocks and unloaded chunks stop submitting. Check `blocks`, `lifted-blocks` and `submitted` and verify unchanged server blocks.
- GIFs use asynchronous decoding, native frame delays and dynamic textures. Configure dimensions, offsets, orientation and looping with original timings. Without looping, hold the last frame until timeout or stop. Limit each world GIF to 600 frames and 16,777,216 pixels across canvas width × height × frame count. Verify `media-status` is `ready`, `sprite-frame` changes and `vertices` is 4.
- Play `demo-flare` and `demo-fixed-flare` together. In `neige-effects.world.<preset>`, `facing` is the mode. `normal-x/y/z` and `right-x/y/z` describe the last drawn plane's front and right directions. Rotate the camera while both `frames` counters advance. The default follows the camera. The fixed normal should stay near `(-0.483, -0.259, 0.837)` and the right vector's Y near `0.330`. Vectors appear only after the first draw and then show the last result. After refresh or returning to range verify `media-status` and increasing `frames` together.
- All three types default to 60 ticks and a maximum visible distance of 128 blocks. Missing assets, targets or ground produce no empty instances. Asynchronous decode failure releases the instance. Check `neige-effects.error` and removal from `world`. Test replay, stop, refresh and server switches.

## Scope

`facing` distinguishes fixed world orientation from the default camera tracking.

Use engine presets, actions and resource packs. Trails sample entities or model locators and cannot infer a vanilla weapon tip. Shockwaves draw surface copies without terrain changes, craters or debris simulation. GIFs load only pack files. Single-axis tracking, image URLs and per-frame script transforms are unsupported.
