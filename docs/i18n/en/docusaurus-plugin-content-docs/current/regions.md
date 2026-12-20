---
pagination_label: "Region events"
---

# Region events

Organize `.yml` and `.yaml` files under `plugins/NeigeEngine/regions/` by world or purpose. Top-level IDs must be unique across all subdirectories. First creation adds [five disabled examples](../../../../../server-plugin/src/main/resources/regions/example.yml) and preserves existing directories. Adjust world and coordinates, set `enabled` to `true` and run `/neigeengine reload`. Definitions and actions stay on the server.

## Overlapping regions

Save this as `regions/town/gates.yml`. Walking into town shows a welcome message. At the gate you leave town before entering the gate. Walking back exits the gate before the town welcome repeats.

```yaml
# Outer region.
town:
  # Case-sensitive Bukkit world name.
  world: world
  # Define a cuboid by two corners.
  type: aabb
  # First corner in integer block coordinates.
  point-a:
    # West boundary.
    x: -32
    # Lowest block.
    y: 60
    # North boundary.
    z: -32
  # Other corner. Both corners and boundaries are included.
  point-b:
    # East boundary.
    x: 32
    # Highest block.
    y: 80
    # South boundary.
    z: 32
  # Higher values win overlaps.
  priority: 1
  # Welcome players on entry.
  enter-actions: "tell: §a欢迎来到城镇"
  # Notify on exit.
  leave-actions: "tell: §7已离开城镇"
# Gate cuboid between opposite corners.
gate:
  # World name.
  world: world
  # Either corner order works.
  from: [2, 75, 32]
  # Other gate corner.
  to: [-2, 60, 30]
  # Take precedence over the town.
  priority: 10
  # Entry and exit actions.
  actions:
    # Server Nashorn can read the region ID.
    enter: "js: player.sendMessage('到达 ' + regionId)"
    # Leave the gate.
    leave: "tell: §7已离开城门"
```

`enabled` defaults to true and `priority` to 0. Each player has one active region. Ties use relative file path then declaration order. X and Z must be within ±30000000.

## Choose a shape

| Example ID | `type` | Coordinates | Bounds |
| --- | --- | --- | --- |
| `spawn` | `aabb` (default) | `x`, `y`, `z` in `point-a` and `point-b` | Cuboid including both corner blocks |
| `arena` | `xz-rect` | `x`, `z` in `point-a` and `point-b` | Full-height rectangle |
| `spring` | `sphere` | `center` with `x`, `y`, `z` plus `radius` | Sphere including its surface |
| `tower` | `cylinder` | `center` with `x`, `z` plus `radius`, `min-y`, `max-y` | Cylinder including lowest and highest blocks |
| `training` | `infinite-cylinder` | `center` with `x`, `z` plus `radius` | Full-height cylinder |

Legacy cuboids support `from` and `to` arrays of three integers. Mixing corner formats rejects reload. Rectangles and cuboids floor coordinates to blocks, including negative values. Centers and positive radii accept decimals. Spherical and circular bounds use exact feet coordinates, so crossings within one block count.

## Triggers and reloads

- A region may declare bounds alone for add-on queries or listeners. `actions.enter` and `actions.leave` accept aliases `enter-actions` and `leave-actions`. Use one spelling per action. `enter-condition` and `leave-condition` gate actions only. Membership and events still update on failure.
- The plugin's NeigeItems manager precompiles actions. Each trigger gets its own context with `player`, `regionId`, `regionWorld`, `regionAction` (`enter`, `leave` or `task`), `guiManager`, `effects` and `schedulers` in server JS.
- Login, movement, teleportation, world changes and respawn use actual server positions. One sample per player tick compares only the final position. Teleporting across town skips its actions. Turning or moving within one region does not replay entry.
- Start the old leave action before new entry. Reevaluate if leaving immediately changes position, connection or configuration. Delays and thread switches follow NeigeItems rules without waiting for the other group's asynchronous result. Regions operate independently of negotiation, so effects requiring client readiness may be unavailable at login.
- A reload preserving world and matching ID updates actions without another entry. Removal, disabling or changed boundaries that alter membership use old settings for exit and new settings for entry. Duplicate IDs or malformed coordinates preserve previous definitions.
- Disconnect or server switch clears the connection and runs the active exit once. Plugin shutdown clears state directly. Offline players cannot receive client effects.

No enabled regions means no player tracking tasks. When enabled, only the player's owning entity thread reads position. Worlds containing only cuboids and rectangles skip same-block queries. Worlds with spheres or cylinders skip unchanged exact positions. The index groups by world and span. Minimum cell size is one chunk and each region occupies at most four cells. Large definitions trigger no chunk loads.

## Region tasks

Enable `spring` alone in the [examples](../../../../../server-plugin/src/main/resources/regions/example.yml) for a first heal after 40 player ticks and every 20 thereafter. `training` combines a one-time notice and shared-clock healing. Enable `pulse` in [schedulers/example.yml](../../../../../server-plugin/src/main/resources/schedulers/example.yml) before `training`. `/neigeengine reload` reloads regions and schedulers together. Missing or disabled clocks reject the update.

- Each `tasks.<id>` requires `actions`. `initial-delay` counts player ticks from entry. `period` is the repeat interval. Both default to 0. `period: 0` fires once.
- Optional `condition` runs at every due time on the player's thread. Failure skips that occurrence without pausing or catching up. See [revocation and recovery while stationary](dynamic-access.md).
- With `scheduler`, omit player tick settings. Only clock refreshes after entry trigger the task. The global clock never manipulates players directly. The owning thread checks the sequence each tick and coalesces missed refreshes into one run.
- JS exposes `regionTaskId` and, for clock-driven tasks, `schedulerId`. Leaving, disconnecting or replacing the region stops old tasks. Reloading the same region resets timers under the new rules without repeating entry.

## Global schedulers

`schedulers/` loads `.yml` and `.yaml` recursively with unique IDs. Enabled clocks start after full server startup and can drive region tasks or extensions without `actions`.

| Type | Rules |
| --- | --- |
| `timer` | Positive `interval` in milliseconds, default 1000. Initial `delay` defaults to the interval. Successful reload restarts timing. `repeat` is a positive total count or -1 for unlimited (default) |
| `timer` with `start-time` | Anchor to Unix milliseconds and omit `delay`. Fixed intervals survive reload. Missed occurrences count toward the total and are skipped |
| `cron` | `expression` takes second, minute, hour, day, month, weekday and optional year. `0 0 5 * * ?` runs daily at 05:00. `time-zone` accepts `Asia/Shanghai` or `UTC` and defaults to the server zone. Exclude timer fields |

Clocks use wall time and fire at most once each per server tick. Bukkit `ScheduleRefreshEvent` fires first, then NeigeItems actions start and subscribers receive notifications in order. Actions get `schedulerId`, `schedulerEvent`, `schedulers` and `guiManager` without a player context. Use region tasks or a player scheduler to manipulate players.

Get `NeigeEnginePlugin.getSchedulers()`. `getLastRefreshTime(id)` returns the latest actual timestamp in milliseconds since loading or 0 before the first run. `getNextRefreshTime(id)` returns the next planned time or `Long.MAX_VALUE`. `subscribe(id, callback)` returns a `Runnable`. Call `run()` to cancel this subscription. Same-ID subscriptions survive reload. Cancel when the caller disables. Engine shutdown clears clocks and subscriptions.

## Queries and events

Get `api.regions()` via the [server API](server-api.md). Use `ids()` to enumerate, `find(world, x, y, z)` for the highest priority region and `contains(id, world, x, y, z)` to check one region. Supply the world name. On the player's thread `current(player)` returns the committed ID or null.

Import from `pers.neige.engine.event`. `RegionEvent` is the abstract base for entry and exit. Register concrete events separately. `getWorld()` identifies the region's world, which can differ from the player's current world on exit.

- `RegionLeaveEvent` follows removal and `RegionEnterEvent` follows assignment. Both precede their actions and expose player, world name, region ID and reason `JOIN`, `MOVE`, `WORLD_CHANGE`, `RELOAD` or `QUIT`. Neither cancels movement. Listener-triggered movement or reload prevents stale entry actions.
- `RegionTaskEvent` fires after conditions pass and before actions, with task ID and nullable clock ID. Cancellation skips only this run. One-shot tasks never retry.
- `ScheduleRefreshEvent` runs on the global region thread. Read clocks and counts via `api.schedulers().ids()` and `getExecutionCount(id)`. Cancel with the handle from `subscribe`.

## Verification

The server determines regions. Clients cannot trigger gameplay by submitting coordinates. Repeated sampling or same-region reload must not repeat entry.

Check default disablement, bounds, reversed corners and duplicate fields with all five examples. Verify ordering across overlaps, especially returning to the outer region, world changes, respawn and stationary permission loss.

Global clocks use the server's Log4j `CronExpression` to calculate next runs. Only the highest priority region activates per player.

Create a circular region of radius 0.25 blocks. Move 0.375 blocks east from the center within one block. Check task cancellation on exit and one-shot restart on reentry. Invalid intervals and unknown clocks should reject reload while existing tasks continue.
