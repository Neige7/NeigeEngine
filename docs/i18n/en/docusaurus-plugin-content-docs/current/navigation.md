# Walking navigation

Each player sees one destination. The top direction bar points toward it with the 3D straight-line distance in blocks below. The player controls movement and view. Navigation never moves or teleports the player.

## Choose a display

Use `navigate-style: guide 120.5 65 -32.5 1` in server actions to guide players through town. A 3D arrow points to the next turn and a cyan line follows the ground around corners and steps. Guidance ends within one block. Use `navigate: stop` to end early.

| Display | Action on either side |
| --- | --- |
| Arrow pointing to the destination | `navigate-style: compass ~8 ~ ~ 1` |
| Glowing ground route alone | `navigate-style: trail ~8 ~ ~ 1` |
| Turn guidance and glowing route | `navigate-style: guide ~8 ~ ~ 1` |
| Original ground arrows and destination beam | `navigate: ~8 ~ ~ 1` |

All styles retain the direction bar even with a replacement hotbar. F1 hides the bar, decorations and replacement hotbar while world arrows remain visible. Without a walking route the bar turns gold and the ground route disappears. If enabled, the nearby arrow points straight to the destination, even beyond 160 blocks. This gives direction without guaranteeing a clear path. The line stays bright in darkness, is hidden by solid walls and emits no block light.

First person places the arrow near the lower center and shrinks it at narrow FOVs. Third person shows it above the player. Attaching the camera to another entity hides it.

![Cyan route and nearby arrow on 26.3](../../../../images/navigation-style-open.png)

See the [gallery](gallery.md) for Forge and third-person views.

### Custom presets

Create `.yml` or `.yaml` files in `plugins/NeigeEngine/navigations/` or subdirectories. Each top-level key is a preset ID. First installation provides [three defaults](../../../../../server-plugin/src/main/resources/navigations/example.yml). Existing directories, including empty ones, are preserved.

```yaml
# Draw a patrol route along the wall and point to the gate.
patrol.gate:
  # Show a 3D arrow near the player.
  arrow: true
  # Use target for the destination (default) or turn for the next corner.
  pointing: target
  # Draw the ground line.
  ground-line: true
```

After reload use `navigate-style: patrol.gate ~8 ~ ~ 1`. Both switches default off. Enable at least one per preset. Only enabled arrows allow `pointing` and `model`. IDs must be unique throughout the directory and use 1–128 UTF-16 units without whitespace or controls. Dots are valid. Quote numeric or boolean IDs. Maximum 128 presets and 64 KiB encoded.

Make a static Bedrock arrow pointing along local +Z. Set `model: my-arrow` alongside `arrow` using an ID in `models/`. The client aligns and scales the static geometry by its endpoints without playing clips. Omit the model for the built-in arrow. Unknown IDs reject reload and preserve previous settings. Missing client assets or textures for valid IDs fall back to the built-in arrow.

### Older clients and add-ons

Server actions translate known styles to ordinary navigation for clients supporting only that mode. Local actions on those clients must use `navigate`. See [message limits and compatibility](client-protocol.md#navigation-styles).

On the player's owning thread call `plugin.getEffects().navigate(viewer, "~8 ~ ~ 1", "guide")` with destination then style ID. Unknown styles and malformed commands return `false` without disrupting guidance. `true` confirms dispatch only. For a valid UUID of an unloaded entity the client ends with `target-missing`. Stop any style with `plugin.getEffects().navigate(viewer, "stop")`.

## Start and stop

Use `navigate` in GUI or key actions on either side. Check permissions or quest state before dispatching server actions. Relative offsets resolve once on receipt from the player's feet along world axes.

| Action | Result |
| --- | --- |
| `navigate: 120.5 65 -32.5` | Go to coordinates and stop within the default 1.5 blocks |
| `navigate: ~8 ~ ~-3 1` | Move the target 8 blocks along positive X and 3 along negative Z with a one-block arrival radius |
| `navigate: entity d4ed5a74-be03-4c5a-99dd-48ed7dd8ab63 2` | Replace the UUID with a loaded entity to follow its feet |
| `navigate: stop` | Stop immediately |

Add-ons can call `plugin.getEffects().navigate(viewer, "~8 ~ ~ 1")` on the player's thread. The response indicates dispatch to the ready session with the current version and `NAVIGATION` bit. Unsupported clients return false. Invalid coordinates or radii preserve guidance. Radius accepts 0.25–32 blocks. New valid requests replace old ones. Target death or unload, player death, world changes, session recreation and exit end guidance.

Arrival changes the client display only. Verify distance and quest state on the player's owning thread before rewards, completion or server commands. The client supplies no trusted quest result.

## Long-distance navigation

Use `navigate-style: guide ~1024 ~ ~ 1` for a destination 1,024 blocks east. On NeoForge 26.3 and Forge 1.20.1, ordinary navigation, ground lines and turn arrows automatically plan in segments when the minimum distance exceeds 160 steps. The destination-only `compass` skips long-distance planning. No preset or server view-distance change is required.

The bearing bar and distance always refer to the real destination. A gold bar with a trail means the client has verified only the current segment. The turn arrow points to the next corner or the end of the segment on a straight stretch. Planning continues as chunks arrive or you approach the planning horizon. Reaching an intermediate point does not end navigation. A gold bar without a trail means there is no verified route to show.

Starting at the player, the client samples potential footholds at 16-block intervals. A* selects a corridor through those regions. A second pass checks every step and can exclude a failed crossing and try a different corridor. When joining legs, the client removes loops between repeated visits to the same foothold.

Each plan looks ahead up to 16 legs, processing at most 48 regions including retries. Each leg can use up to 64 of the 384 fine-search nodes shared across the plan. Unloaded ground is never assumed walkable. Narrow passages, complex elevation changes and distant dead ends may interrupt guidance. The full route may be longer than the shortest possible walk.

## Pathfinding limits

- Local four-way A* allows up to 160 steps including detours. Each search processes at most 384 nodes, counting the start, straight stretches and the destination. The client first checks a shortest route along X and then Z. If blocked, exits on both sides of the corner remain available. A shorter approach to a queued foothold updates its entry. Complex terrain can still exhaust the budget.
- Once it finds a shortest path, the client tries to reduce turns by joining adjacent footholds at the same height that it verified during this search. It accepts an alternative only if the step count stays the same, turns decrease and climbs do not increase. For instance, the line may lead sideways from the start to go around a wall. Routes never cut diagonally across corners. The fewest possible turns are not guaranteed.
- Only loaded terrain is used. No chunk requests are sent. Distance, moving targets and route chunks are checked each tick. Withdrawal or replacement triggers replanning next tick. Failed routes retry every 20 ticks and can recover as players approach or chunks load.
- Every 5 ticks the client checks the current foothold and next 4 steps, rotating through distant sections based on initial length. At the start a change near the end may take up to 75 ticks to detect. Deviation, lost support, target cell changes and obstructions trigger replanning.
- One full-block step up or down is allowed after checking support, body, headroom and stride clearance. Dry vanilla upper slabs work at the level of adjacent full block tops only. No height changes on upper slabs. Waterlogged slabs, lower slabs and stairs are excluded. Overhead blockage hides the line until recalculation.
- Avoid fluid, powder snow, fire, soul fire, sweet berry bushes with `age > 0` and magma block support. Players may leave a newly hazardous starting point. Immunity and other damage are unmodeled. Swimming, climbing, flight and gap crossing are excluded.
- Beyond 128 blocks from the camera, only the ordinary destination beam hides. Known routes remain. The nearby arrow uses player position independently. Passed segments clear after turns. Deviation or target movement withdraws stale lines until replanning. Drawing consumes extracted snapshots without querying blocks on the render thread.

## Tests

On both backends test 65 loaded blocks, an unloaded target at 160, a compass target at 161, hazards and actual arrival after walking around a corner. For a target 1,024 blocks away, withdraw and restore chunks ahead. Check that the trail shortens and extends without changing the command count or destination.

Run `buildAll` with the project Wrapper. Compare small-map shortest distances with independent breadth-first search. Check the node budget, a two-wall detour, turns and climbs, target movement, deviation and chunk recovery. Both backend courses send temporary terrain to one player without changing server blocks.

Inspect `neige-effects.navigation` and start and stop from both sides. Set a target 8 blocks away on flat ground, add a two-block-high wall and check the detour. Walk 3 blocks sideways to trigger replanning, then reach the target. Follow a local entity, move and unload it and switch servers. Verify cleanup.

| Field | Expected |
| --- | --- |
| `status` | `idle` on start or server switch, `active` for a complete route, `partial` for a verified segment, `unreachable` without a route, `arrived` on arrival, `stopped` after stop, `target-missing` on target loss |
| `reason` | `too-far` for excessive minimum distance, `budget` for step or node cap, `unknown` for unloaded terrain, `no-path` for known terrain without a route, otherwise `none` |
| `visits`, `regions` | Total fine-search nodes and coarse regions processed in the last plan. Reuse adds none. Local search uses zero regions |
| `target-x`, `target-y`, `target-z`, `distance` | Current target and distance from player |
| `path-points`, `replans` | Node count and replans excluding the initial search |
| `path`, `drawn-path` | Planned and last submitted cells. With `partial` the last point marks the end of the verified segment. May differ briefly after replanning |
| `frames`, `vertices`, `hud-frames` | World callbacks, latest submitted vertices and direction-bar draws. Each segment arrow and beam uses 8 vertices. Counts reset on stop |
| `frames-total`, `hud-frames-total` | Cumulative world and bar draws. World changes keep totals while clearing targets, paths and current counts. Check later totals for ongoing playback |
| `style` | Style ID, empty for ordinary or inactive navigation |
| `arrow-model`, `arrow-view`, `arrow-tip`, `arrow-tail`, `arrow-target` | Last submitted model, view, world-space tip, tail and pointing target. Built-in ID is `builtin` |
| `line-points`, `line-color` | Drawn line cross-section centers and ARGB color. Each rising or falling edge adds two sections |
| `arrow-frames`, `line-frames` | Separate counters. Use matching `-frames-total` and `-vertices` for submissions and current vertices. Nearby arrows are excluded from ground `drawn-path`. Original `frames` and `vertices` count only ordinary navigation geometry |
