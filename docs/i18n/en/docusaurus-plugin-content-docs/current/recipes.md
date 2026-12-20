# Configuration recipes

Paths are relative to `plugins/NeigeEngine/`. Back up the originals on a test server. Check referenced IDs and permissions, then run `/neigeengine reload` once per recipe. Examples are installed only when a directory is first created. Follow the links for original files on older installations.

## Guide players through a town gate

Check for `guide` in [`navigations/example.yml`](../../../../../server-plugin/src/main/resources/navigations/example.yml). Choose level ground at Y=64 with the gate at X=0 and a warp at X=12. The server sends the goal on entry. The client routes through chunks it has received.

Save as `regions/arrival.yml`. Adapt the world name, ground level and destination.

```yaml
# Road from gate to destination.
arrival-road:
  # Bukkit world name.
  world: world
  # Box in block coordinates.
  type: aabb
  # First inclusive corner.
  point-a:
    # West edge.
    x: 0
    # Minimum foot height.
    y: 63
    # North edge.
    z: -3
  # Opposite corner.
  point-b:
    # East edge beyond the destination.
    x: 14
    # Maximum foot height.
    y: 67
    # South edge.
    z: 3
  # Start navigation for the entering player.
  enter-actions:
    # Show both cues and stop within one block.
    - "navigate-style: guide 12.5 64 0.5 1"
  # Stop if the player leaves early.
  leave-actions: "navigate: stop"
```

Walk from X=-1 to X=0. If only the direction indicator appears, check support under the goal, headroom and hazards. Exit west and check that the route disappears. Check priorities where [regions](regions.md) overlap. A player has one active goal. Avoid stopping a route after another quest has taken over. See [navigation](navigation.md) for style, range and rerouting limits.

![Line, arrow and 12 m remaining after entering from the west](../../../../images/forge-gate.png)

**Forge 1.20.1** The test shifted both region and target by 72 blocks along Z. Teleporting from X=−0.5 to X=0.5 triggered the 12 m route. Returning west stopped it.

## Share one tooltip across quest items

1. Create `gui/pass-tip.yml` using the [pass tooltip](tooltips.md). Disable the broader example rule when testing this recipe.
2. Define a shared name condition in `item-conditions/travel.yml`.
3. In `tooltips/travel.yml` require matching lore as well.

```yaml
# Shared condition in item-conditions/travel.yml.
travel.pass:
  # Ignore name colors.
  ignore-color: true
  # Match the pass prefix.
  name: "starts: 通行证"
```

```yaml
# Entry in tooltips/travel.yml.
show-town-pass:
  # Existing screen.
  gui: pass-tip
  # Local condition.
  item-condition:
    # Read plain lore.
    ignore-color: true
    # At least one line names the town.
    lore: "contains: 雪城"
  # Require both filters.
  rule: "this && travel.pass"
```

Test two materials with the matching name and lore, then a third item with the same name but no lore. Only the first two should match. Reuse `travel.pass` for [item models](item-models.md). Never authenticate passes by display name.

![Pass tooltip showing name and quantity](../../../../images/forge-tooltip.png)

**Forge 1.20.1** The bold gold name is “通行证 · 旅人”. Switching from paper to a book kept the same 160 × 46 tooltip. Removing the line containing “雪城” excluded the paper.

## Distinguish bosses from mobs

1. Keep `mob` and `layered` from the [health bar example](../../../../../server-plugin/src/main/resources/health-bars/example.yml). Approach a monster named “百管首领”.
2. With a maximum of 200 HP, check x100 at full health and x91 at 181 HP. For ten HP per bar replace `bars` with `health-per-bar: 10`. Never set both.
3. For a model change below half health add `health: "<: 100"` to the [entity appearance example](living-models.md). Check type and test at 100, below 100 and after healing to 100. Adjust for other maximums.

## Require a special pickaxe

Verify placement tracking with [courtyard stone](custom-blocks.md) in an empty area. Check `stone-custom`, `rare-tag` and `crystal` before enabling [`crystal-ore`](../../../../../server-plugin/src/main/resources/custom-blocks/example.yml). Placement and mining have conditions, and the diamond pickaxe needs custom data. Test rejection with a plain tool first. Then mine with an eligible tool and watch cracks, drops, durability and model removal. Read [disable and restore](custom-blocks.md#disable-and-restore) before turning the rule off.

## Preview a scene locally

Enable K in the [key example](effects.md#three-step-preview). Try tapping, holding and switching to chat. Add [sound and sprites](world-media.md) to V. Set the camera with [record and replay](camera.md) and [export a draft](camera-drafts.md). Remove development textures from a separate client to verify [resource delivery](resources.md) before sharing the scene.
