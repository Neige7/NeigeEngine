# Maps, world markers and health bars

Maps use nearby surface samples, previously explored colors and an optional [town image](image-map.md). Add fixed markers or off-screen arrows and use [navigation](navigation.md) to show walkable routes. For enemy health alone see [mob and boss bars](health-bars.md).

![Terrain and fixed markers on 26.3](../../../../images/map.png)

## Enable and authorize

Edit `plugins/NeigeEngine/maps/example.yml` or add `.yml` or `.yaml` files under `maps/` and its subdirectories. Set `enabled: true`, enter the backend world name, player conditions and marker coordinates, then run `/neigeengine reload`. The [complete example](../../../../../server-plugin/src/main/resources/maps/example.yml) is disabled by default.

After client readiness the server selects the first match by relative file path and declaration order. Map IDs must be unique. Only `WORLD_MAP` clients receive settings. Every 20 ticks the server rechecks world and player conditions, switches to the next match or withdraws the map if none remain. Authorization rules stay server-side. Alignment also requires `neigeengine.map.align`.

| Setting | Meaning |
| --- | --- |
| `world` | Exact backend world name. Omit or leave empty for all worlds |
| `condition` | [Player condition](server-configuration.md#player-conditions) such as `"perm('neigeengine.map')"` with `mapId`. If omitted, legacy `permission` still applies |
| `radius` | Near sampling radius of 8–48 blocks, initially one pixel per column, north up |
| `columns-per-tick` | 16–256 columns per game tick, default 96 |
| `max-zoom` | Maximum blocks per pixel, 1, 2, 4 or 8. Defaults to 1. Other numbers round down to a supported level |
| `image` | Optional [town image and alignment](image-map.md). Transparent or uncovered areas show terrain |
| `disk-cache` | Persist surface colors across sessions, disabled by default. Zoom alone uses session history |
| `cache-version` | Map version starting at 1. Increment after resetting terrain with the same world UUID |
| `markers` | Up to 16 positions with `x`, `y`, `z` and optional `label` up to 32 characters |
| `edge-arrows` | Arrows to known off-screen positions, disabled by default. Hidden mobs are excluded |
| `health-bars` | Visible mob health and absorption, disabled by default |
| `health-range` | Health bar range of 1–48 blocks |
| `health-width`, `health-height` | Foreground size in GUI pixels. Width 12–96, height 3–16, default 36 × 4 |
| `health-texture`, `health-background` | Pack PNGs for foreground and background, such as `minecraft:textures/block/emerald_block.png`. Each falls back independently to solid color |

Use `map: toggle`, `map: show` and `map: hide` in client key or GUI actions. Hiding stops sampling and releases rendering textures. Reopening in the same world keeps zoom and explored terrain. With disk caching off, world changes, revocation, disconnects and configuration reloads clear history. Actions return stop before authorization. Selecting another map or regaining access restores visibility.

Use `map: zoom 4` for four blocks per pixel and `map: zoom 1` to reset. Requests exceeding the server limit fail. With `radius: 24` and `max-zoom: 4`, explored terrain is visible within 96 blocks, while sampling stays within 24. Distant pixels read only matching coordinates. Unknown areas remain blank without loading chunks or borrowing nearby colors.

## Display and performance

The upper-left HUD shows the player in cyan and fixed positions in gold. Loaded chunks supply vanilla surface height and map color. Blank cells are unsampled or unavailable. At radius 24 and 96 columns per tick, the first sweep of 2,401 columns takes up to 26 ticks. A sliding cache identifies pixels by real coordinates and holds up to 97 × 97 columns. Sampling respects the tick budget. One dynamic texture updates only on change, clears on disconnect or revocation and uploads again on refresh.

Labels and bars render in the world layer. Text projects up to 96 blocks. Arrows and map markers require loaded chunks or cached surface columns. Every four ticks, collect up to 32 nearby mobs and prioritize the nearest 8. Exclude self, spectators, invisible, dead and unloaded targets. Skip off-screen and occluded bars. Solid foreground is green and turns red below one quarter. A thin gold line shows absorption. Custom textures are cropped from the left by health fraction.

Each health texture is limited to 256 KiB and 512 × 128 pixels. All mobs share one pair. Including the 97 × 97 map, three RGBA textures use up to 561,924 bytes of pixel data before driver overhead. Missing, invalid or oversized images fall back to solid color. Retry with resource refresh.

## Disk cache

When enabled, `.minecraft/neige-engine/map-cache/` stores sampled 2D surface colors and chunk coordinates. Groups separate server address, player profile UUID, backend port, world UUID and dimension. Files also distinguish map ID, game version, resource version and `cache-version`. Backends behind one proxy should differ by world UUID or port. Normal disconnect preserves files. Revocation or disabling disk caching clears all versions in the current group once the client receives the policy. Other worlds remain intact. Servers without group identifiers cannot use disk caching.

Each map retains the last 256 sampled chunks or 65,536 columns. Each file is at most 264,220 bytes. The directory keeps 24 final files plus a temporary file during writes. Changes are checked every 200 ticks and flushed on hide, disconnect or map switch. One background thread serializes I/O with up to 16 pending jobs. Writes use a temporary file and atomic replacement. Format, identity, length and CRC are checked. Corruption triggers resampling and failed writes leave memory maps usable. Local files are unencrypted and unsuitable as trusted server data.

## Verify

Use a separate map and a test villager. Check sampling limits, projections, bars, invisibility, toggling and revocation. Restore settings and remove test entities. Inspect `neige-effects.map`.

- `active` means authorized and `visible` is the local choice. Check `id`, `frames` and `uploads` for actual display and texture uploads.
- `sampled` counts successful columns. Keep `columns-last-tick` within budget and `cached-columns` at or below `capacity`.
- `map-markers`, `world-markers` and `health-bars` count the last draws. Compare `last-health` and `last-max-health` with screenshots.
- `zoom` is the selected level. `far-pixels` counts history outside sampling radius. Compare `history-columns` with disk-restored `loaded-columns`.
- `cache-status` may be `disabled`, `loading`, `empty`, `loaded` or `read-failed`. `cache-write` and `cache-purge` report writes and cleanup. Check `cache-file` for backend and version separation.
- `edge-arrows`, `health-texture-layers` and `health-texture-fallback` report arrow count, drawn texture layers and fallback.
- With disk disabled, `memory map far pixels` records history before hiding, after reopening and at first zoom after returning across worlds. Expect positive, positive, zero.

## Scope

Distant history covers only the 2D minimap. The client samples received chunks without injecting 3D chunks or saving containers, entities or items. UI permissions control delivery. Validate gameplay separately on the server.
