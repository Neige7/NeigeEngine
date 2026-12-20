# Per-player environment effects

Create a YAML file such as `weather.yml` under `plugins/NeigeEngine/environments/`. Each top-level key is a preset with an ID unique across scene types. The effect changes only the viewer's visuals. Other players, server weather, crop growth and world time remain unaffected.

```yaml
# Rain and fog at midnight.
night-rain:
  # Offer only to eligible viewers. Omit for no additional check.
  condition: "perm('story.night-rain')"
  # Lock to midnight. Omit for the natural cycle.
  time: 18000
  # Precipitation type.
  weather: rain
  # Air fog color. Quote the hash sign.
  fog-color: "#234567"
  # Distance in blocks where fog starts thickening.
  fog-start: 4
  # Distance in blocks at full obscurity.
  fog-end: 16
  # Temporarily hide clouds.
  hide-clouds: true
  # Last 15 seconds in client game ticks.
  duration-ticks: 300
```

Use `play-effect: night-rain` and `stop-effect: night-rain` in an existing server or client Action list. On the player's owning thread, plugins can call `plugin.getEffects().play(player, "night-rain")` and `stop(player, "night-rain")` after manager and session readiness. The result reports server acceptance. Verify rendering on the client.

One environment is visible per player. New presets replace the old one. Stopping the old ID leaves its replacement intact. `stop-effect: *` clears all effects. Expiry, world changes, renegotiation, server switches and exit restore the live environment.

![Environment on 26.3](../../../../images/environment.png)

## Values and fallback

- `weather` accepts `inherit` (default), `clear`, `rain` or `snow`. Precipitation keeps vanilla radius, roofs and lighting. Forced rain and snow can cross biomes. Vanilla still handles lightning, audio, snow accumulation and mob behavior.
- Integer `time` ranges from 0 to 23999. Noon is 6000 and midnight 18000. The client samples sun, moon, stars, skylight and colors from the biome and Overworld timeline. Missing timelines use vanilla time. Other sky types retain vanilla time and precipitation.
- `fog-color` is six-digit RGB. `fog-start` requires `fog-end` with 0 ≤ start < end ≤ 512. Start defaults to 0. Fog never extends view distance or loads chunks. Underwater, lava, blindness and other special fog take priority.
- `hide-clouds` defaults to false. `duration-ticks` allows 1–72000, default 60. Supply at least one visual change. Invalid settings preserve the last successful directory load.
- Presets require `ENVIRONMENT` bit 2048. The server checks [player conditions](server-configuration.md#player-conditions) with `effectId` on delivery and each server playback. Scripts and legacy permissions stay private. Local copies update at the next synchronization. Keep gameplay authorization on the server. Environments apply to players only and accept neither coordinates nor entity attachments.

## Verification and compatibility

`neige-effects.environment` reports preset, remaining ticks, real frames, precipitation columns, sun angle, skylight, clouds and fog color and distance. Server bridge `agent-test.environment` reports world time, weather and player overrides.

Both versions use vanilla rendering. See [six-sided skies and post-processing](sky-render.md) for `skybox` directions, assets and compatibility.
