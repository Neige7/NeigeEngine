# Camera focus and keyframes

Use `camera` in either client's or server's Action lists. Each viewer has one active camera and one temporary draft. Focus and playback affect the rendered view only. Player position, facing, interactions and options stay unchanged. Vanilla recalculates the view on the frame after stopping or expiry.

## Focus on a position or moving entity

Add a preset to `plugins/NeigeEngine/cameras/camera.yml` with an ID unique across scene presets.

```yaml
# Share the camera between landmarks and mobs.
look-at:
  # Play for up to ten seconds.
  duration-ticks: 200
  # Blend over four ticks at each end.
  fade-ticks: 4
  # Turn fully toward the target at steady state. Use 0.5 for half the angle.
  focus-strength: 1
  # Vertical offset in blocks above the target's eyes or world position.
  focus-offset-y: 0
```

Add a binding in `plugins/NeigeEngine/keys/camera.yml`. Replace the coordinates, check for key conflicts and run `neigeengine reload`.

```yaml
# Hold G to look at a landmark.
view-landmark:
  # Choose an unused main key.
  key: key.keyboard.g
  # Camera actions.
  actions:
    # Trigger locally without a network round trip.
    client:
      # Use world coordinates.
      press: "camera: focus look-at 10.5 72 -31.5"
      # Release to stop only this preset.
      release: "stop-effect: look-at"
```

Get the manager from `NeigeEnginePlugin#getEffects()` and call it on the viewer's owning thread. Server key scripts in Nashorn also provide `effects`. For a known UUID use `effects.camera(player, "focus look-at " + targetUuid)`. Each frame the client tracks the interpolated eye position in the current world. A target outside tracking range prevents startup. Death or unload ends playback. A true result confirms server acceptance and dispatch only.

Apply focus over an [existing path](effects.md#camera-paths). Path positioning and collision retraction run before turning from the actual camera position. Yaw follows the shorter arc. Vertical targets preserve yaw and coincident points preserve direction. FOV and roll follow the preset. `focus-strength` ranges from 0 to 1 and `focus-offset-y` from -128 to 128. Focus cannot move around walls.

## Record a two-second shot

Add both bindings to `keys/camera.yml`. Press the first to capture the current view, move or turn, then release to set the second point at tick 40. The second binding sets final roll to 12 degrees and plays the draft. For authoring access controls, put these actions under `actions.server` and use `condition`.

```yaml
# Capture one frame on press and one on release.
record-shot:
  # Bind P.
  key: key.keyboard.p
  # Recording actions.
  actions:
    # Keep the draft on this client.
    client:
      # Start a new draft with the actual camera at tick 0.
      press: "camera: record"
      # Capture the last point and finish.
      release: ["camera: mark 40", "camera: finish"]
# Preview the recorded path.
play-shot:
  # Bind O.
  key: key.keyboard.o
  # Editing and playback.
  actions:
    # Use the same client draft.
    client:
      # Play immediately after editing roll.
      press: ["camera: edit 40 roll 12", "camera: play"]
```

| Action on either side | Behavior |
| --- | --- |
| `camera: focus look-at <UUID>` | Focus the given camera preset on a live entity's eyes |
| `camera: focus look-at <x> <y> <z>` | Focus on absolute world coordinates |
| `camera: record` | Replace the draft and record tick 0. Stop playback first |
| `camera: mark` or `camera: mark 40` | Use elapsed client ticks or an explicit tick. Any unoccupied time is valid |
| `camera: finish` | Finish recording and keep all points |
| `camera: edit 40 yaw 90` | Edit x, y, z, yaw, pitch, roll, fov-scale or tick at the specified time |
| `camera: edit 40 tick 60` | Move tick 40 to 60. An occupied destination leaves the original unchanged |
| `camera: remove 60` | Remove the point at tick 60 |
| `camera: play` | Interpolate linearly in time, take shorter yaw and roll arcs and hold the final frame on the last tick |
| `camera: stop` | Stop camera and recording immediately, keeping the draft for replay |
| `camera: clear` | Stop and discard the draft |

Drafts hold up to 512 points at integer ticks 0–71999. Finish recording and keep at least two points to play. Edits and removals require idle recording and playback. After deleting the start, the earliest remaining pose holds until its tick. Absolute coordinates are limited to 30000000. Use degrees, with pitch from -90 to 90 and yaw and roll from -3600 to 3600. Recording divides actual FOV by configured FOV and clamps `fov-scale` to 0.1–2. Playback multiplies current FOV by that factor, preserving dynamic effects such as sprinting.

World changes, server switches, disconnects and configuration resends discard the in-memory draft. Save locally with `/neigeengine camera export intro_1` and [reload it](camera-drafts.md) with `/neigeengine camera load intro_1`. Drafts stay local. Scripted sequences can use `space: world` and `path`. Controls check the session version and require negotiated `CAMERA` support.

## Path timing and hit feedback {#camera-timing}

With the default `timing: ticks`, each [path node](effects.md) uses `tick`. Since 1.7.0, `timing: distance` divides the total duration by segment length and relative endpoint speeds. Adjacent positions must differ. Omit `tick` and optionally set `speed` from 0.15 to 6, default 1. Both modes accept a per-node `fov-offset` from -175 to 175 degrees.

```yaml
# A shot in cameras/travel.yml.
travel:
  # Play for four seconds.
  duration-ticks: 80
  # Allocate time by distance.
  timing: distance
  # Path nodes.
  path:
    # Starting X offset.
    - x: 0
      # Start slowly.
      speed: 0.5
    # Final X offset.
    - x: 4
      # Narrow the field of view.
      fov-offset: -10
```

In `effect-extensions/` define `type: camera-impact` with `match-clip` for the local player's current animation. Set `window-ms` to 50–5000, `duration-ms` to 16–1000 and `pitch` and `roll` to at most 8 degrees in either direction. Each animation accepts one response in its window. Attach a separate `type: animation-hold` to a non-player target to hold its pose for 1–200 milliseconds.

As of 1.9.0 both clients can hold vanilla and replacement models. Vanilla mobs blend back to their current pose over 250 milliseconds after release. Movement, AI and game ticks continue throughout the visual hold.

## Integration checks

Inspect `recording`, `points`, `last-tick`, `playing` and `elapsed` in `neige-effects.camera-editor`. During playback `neige-effects.camera` is `@recording`. When focusing, `focus` is `entity` or `world`, `focus-samples` increments in render callbacks and `target-x`, `target-y`, `target-z` report the frame target. Cross-check game camera position, yaw and pitch independently. Check vanilla view and player position after stopping.

`last-result` uses `ok` for client execution, `rejected` for disallowed state, target or preset, `invalid` for bad arguments, `target-lost` for a lost target and `finished` for natural completion. Client failures stop that action chain. Server actions cannot get synchronous client results.
