# Six-sided skies and screen post-processing

A skybox replaces the distant view. Post-processing modifies rendered world colors. For tint, vignette or transitions alone see [screen effects](screenfx.md). Test first without third-party shaders.

![Frost filter on 26.3](../../../../images/sky-frost.png)

## Try these settings

Save `compass-sky` under `plugins/NeigeEngine/environments/sky.yml` and `memory` under `plugins/NeigeEngine/screen-effects/memory.yml`, then run `neigeengine reload`. Vanilla concrete textures mark each direction. For custom skies put six images in `plugins/NeigeEngine/resources/assets/neigeengine/sky/`, reference `neigeengine:sky/name.png` and run `neigeengine resources reload`.

```yaml
# Set sky colors by direction in environments/sky.yml.
compass-sky:
  # Hide clouds to inspect directions.
  hide-clouds: true
  # Supply all six directions.
  skybox:
    # East, positive X.
    east: minecraft:textures/block/yellow_concrete.png
    # West, negative X.
    west: minecraft:textures/block/magenta_concrete.png
    # Top, positive Y.
    up: minecraft:textures/block/red_concrete.png
    # Bottom, negative Y.
    down: minecraft:textures/block/cyan_concrete.png
    # South, positive Z.
    south: minecraft:textures/block/lime_concrete.png
    # North, negative Z.
    north: minecraft:textures/block/blue_concrete.png
  # Restore after 20 seconds.
  duration-ticks: 400
```

```yaml
# Define grayscale in screen-effects/memory.yml to play alongside the sky.
memory:
  # Use built-in grayscale.
  shader: grayscale
  # Mix original and processed colors.
  intensity: 0.85
  # Smooth entry and exit.
  transition: fade
  # Fade in over half a second.
  fade-in-ticks: 10
  # Fade out over one second.
  fade-out-ticks: 20
  # Five seconds total.
  duration-ticks: 100
```

Run `play-effect: compass-sky` and `play-effect: memory` from [key or GUI actions](effects.md#presets-and-playback). End early with `stop-effect: memory`, `stop-effect: compass-sky` or one `stop-effect: *`. Both sides support these. Each player has one environment and one screen effect. Playing another of the same type replaces it.

## Server checks and compatibility

Both presets accept optional [player conditions](server-configuration.md#player-conditions) through `condition`. The server filters unauthorized presets, removes scripts and old permission names and rechecks each server playback. Run `neigeengine reload` after changes to update local availability. Client visuals confer no gameplay authorization.

Skyboxes require `ENVIRONMENT` and `SKY_RENDER`. Shading requires `SCREEN_EFFECTS` and `SKY_RENDER` (bit 32768). Older clients can receive original presets without the new fields. Invalid paths, incomplete faces, unknown programs and invalid intensity reject the directory update and preserve previous settings.

## Skybox

Use six equal square PNGs up to 4 MiB and 1024 pixels per side each. Maximum RGBA8 storage is 24 MiB total. Orient lateral faces looking outward from the center. The top edge of the upper image points north, the lower image's top edge south. RGB is used and alpha ignored. Clouds and weather follow [environment settings](environment.md).

The Overworld sky pass samples by camera direction before terrain, entities and UI. Missing faces, unequal sizes, decode errors or shader unavailability discard all six faces and preserve vanilla sky and other environment overrides. Other sky types, water, lava and powder snow retain vanilla behavior.

## Post-processing

Choose a built-in `shader` below. `intensity` must be positive and at most 1, default 1. `fade` changes the blend ratio while `wipe` and `curtain` select the affected area. Combine with [tint, vignette and blur](screenfx.md).

| Name | Effect |
| --- | --- |
| `grayscale` | Luminance grayscale |
| `sepia` | Warm vintage colors from luminance |
| `invert` | Invert RGB |
| `frost` | Soften neighboring pixels and tint edges icy blue |
| `pixelate` | Sample in 9-pixel cells |
| `ripple` | Moving ripples centered on the screen |

The shader copies the world color buffer once and runs one full-screen pass before the HUD without depth writes. Only RGBA8 targets are supported. Temporary textures are limited to 4096 × 2160 pixels, about 34 MiB. Over-budget or unavailable programs skip processing and keep screen layers. Replacement, stop, expiry, server switches and exit release textures. Refresh rebuilds them without changing expiry. Custom GLSL, arbitrary pack programs and external scripts are unsupported. Third-party renderers remain unverified.

## Retest

![Pixelated target on 26.3](../../../../images/sky-pixelate.png)

![Ripple target on Forge 1.20.1](../../../../images/forge-ripple.png)

Compare the baseline, active, stopped and replayed frames. Watch edges from the same camera. Pixelation merges nearby colors and ripples move over time. A single draw count cannot establish a visual change. Test custom textures, missing images, refresh and manifest withdrawal. Check both effects restore independently and old buffers disappear after server changes.
