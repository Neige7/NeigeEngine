# Screen tint, vignette, blur and transitions

Create `plugins/NeigeEngine/screen-effects/screen.yml` and run `/neigeengine reload`. Trigger `play-effect: danger` from either a client or server Action. Choose one side per trigger. The server sends these effects only to clients advertising `SCREEN_EFFECTS`.

```yaml
# Draw a red damage warning before the vanilla HUD, bright at the center and darker near edges.
danger:
  # Two seconds total including entry and exit.
  duration-ticks: 40
  # Fade in and out.
  transition: fade
  # Enter over four ticks.
  fade-in-ticks: 4
  # Exit over eight ticks.
  fade-out-ticks: 8
  # Translucent red.
  tint: "#70ED1B22"
  # Translucent black vignette.
  vignette: "#88000000"
  # Use vanilla background blur from player settings.
  blur: true
# Curtain expanding vertically from the center.
curtain:
  # One second total.
  duration-ticks: 20
  # Open from the center and close again.
  transition: curtain
  # Opening time.
  fade-in-ticks: 8
  # Closing time.
  fade-out-ticks: 8
  # Stretch a pack PNG to the screen.
  texture: minecraft:textures/block/white_concrete.png
```

Use [built-in post-processing](sky-render.md#post-processing) for grayscale, sepia, inversion, frost, pixelation or ripples on the rendered world. Set `condition` for [player checks](server-configuration.md#player-conditions) such as `"perm('story.memory')"`. `effectId` is available.

## Timing and layers

- A client shows one screen effect at a time. Playback replaces it. `stop-effect: danger` stops only the matching ID. `stop-effect: *` also clears other scenes and the camera.
- Total duration defaults to 40 ticks within 1–1200. Entry defaults to 4, capped at half the total. Exit defaults to 8, capped at the remaining time. Zero for either phase makes it instantaneous.
- `fade` smooths opacity, `wipe` enters left to right and `curtain` expands vertically from the center. Exit reverses the transition. Drawing order is tint, image, vignette. Colors take quoted `#AARRGGBB`, `#RRGGBB` or integer ARGB and default to transparent.
- Vanilla blur affects the entire background at the player's configured strength, independently of mask size or opacity. It skips open menus, loading screens, disabled blur or unavailable shaders. Graphics settings remain unchanged and the vanilla HUD stays readable.

## Assets and verification

Pack PNGs can be up to 4 MiB and 2048 pixels per side. The client generates a 64 × 64 vignette. Missing, invalid or oversized images preserve working layers. Without tint or image the client adds light shading. Refresh rebuilds layers at the current time. Timeout, stop, replacement, configuration reload and disconnect release dedicated textures.

Load temporary presets and keys. Check red vignette, blue missing-image fallback, white curtain and restored view. Inspect `id`, `active`, `progress`, `frames`, `vignette-frames`, `texture-frames` and `blur-frames` in `neige-effects.screen`. Refresh increments `refreshes`. Stop clears `mask-ready` and `texture-ready`. `fallback` and `blur-fallback` explain layer and blur degradation.

## Shader support

Screen effects use Minecraft background blur without arbitrary third-party shader programs. See [six-sided skies and post-processing](sky-render.md).
