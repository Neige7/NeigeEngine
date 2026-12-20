# Custom blocks

Custom blocks use real stone. Restrict placement, mining and tools, change mining speed or assign an automatic model. For temporary appearances and animations see [block coordinates](item-models.md#block-coordinates).

![Custom crystal ore and vanilla selection outline on Forge 1.20.1](../../../../images/forge-ore.png)

The test ore model replaces the stone mesh while vanilla supplies collision and the selection box.

## Configuration

Add `.yml` or `.yaml` files and optional subdirectories under `plugins/NeigeEngine/custom-blocks/`. First creation writes [example.yml](../../../../../server-plugin/src/main/resources/custom-blocks/example.yml) with both examples disabled. Existing directories, even empty ones, are preserved. Empty directories or entirely disabled definitions register no new blocks.

Try `garden-stone` first. Set `enabled` to `true`, reload, rename stone to “庭院石” on an anvil and place it. This definition ignores name color and adds no mining restrictions. Ordinary stone fails the match. Existing stone in the world stays unregistered.

Top-level block IDs are unique throughout the directory. Use 1–128 characters, including periods, without control characters or surrounding whitespace. Move the ore and garden stone to `ores.yml` and `garden/stone.yaml` if desired. Keep their IDs and remove the original entries. Even disabled IDs must be unique.

| Field | Meaning |
| --- | --- |
| `enabled` | Boolean, enabled by default. `false` skips compilation of item rules and player conditions |
| `carrier` | Required physical block. Currently accepts `STONE`, `stone` or `minecraft:stone` |
| `model` | Optional existing model preset ID. Omit for no automatic model |
| `replace` | Boolean requiring `model`. Default `false` overlays the model. `true` hides the stone mesh |
| `place` | Required. Identify the placed item with `item-condition`, `rule` or both. Add an optional player `condition` |
| `break` | Omit for vanilla mining. If present, supply a tool rule, player condition or speed multiplier |

### Mining speed

`break.speed-multiplier` changes survival mining speed. Add this section alongside `place` to change speed only. If `break` exists, add only the multiplier.

```yaml
  # Change speed but keep vanilla tool requirements.
  break:
    # Double vanilla progress per tick.
    speed-multiplier: 2
```

Use an unquoted finite nonnegative number. Omit or set `1` for normal speed, `0.5` for half and `2` for double. Tools, enchantments and effects still affect base speed. Zero prevents mining even in creative. Positive values allow instant creative breaking subject to tool, player and vanilla protection checks.

Modified speed requires survival clients with completed feature negotiation. The server rejects speed changes for older mods, incomplete negotiation and adventure mode. Normal-speed blocks follow existing rules.

A model is optional. Existing definitions need no edits. Reloading applies updated multipliers to registered blocks too.

While holding attack to mine continuously, ore can disappear before the settlement acknowledgement arrives. Aiming at the next block clears previous cracks and preserves an already sent completion request. Releasing or changing tools before that request cancels unfinished progress. Verify success by block identity, drops and durability. See [troubleshooting](testing-and-troubleshooting.md#repeat-on-1201).

After a cancelled or denied start, immediately retrying the same position can show no progress. Release and wait three player ticks before pressing again. This prevents delayed start messages from the proxy being mistaken for new attempts.

Each chunk synchronizes up to 128 nonstandard-speed instances in coordinate order, including unbreakable stone. Unsynchronized modified-speed stone cannot be mined in survival. Spread it out or reduce the count. This cap is independent of automatic models.

Test protected and unprotected land separately. The engine cancels vanilla mining and starts its own timer at `BlockDamageEvent` priority `HIGHEST`. Later listeners cancelling only that event cannot stop timing. Deny the start earlier or cancel the final `BlockBreakEvent`.

### Automatic models

Capable clients display models from block definitions. `crystal-ore` references the `crystal` [model preset](../../../../../server-plugin/src/main/resources/models/example.yml) and plays its default `spin`. To overlay a spinning crystal on garden stone, add these fields beside `carrier` in `garden-stone`.

```yaml
  # Model preset ID. Its clip selects the default animation.
  model: crystal
  # Overlay the crystal while keeping the stone mesh.
  replace: false
```

Model IDs are case-sensitive, 1–128 characters, with no whitespace or controls. `restore` is reserved. References are validated in the same reload batch, so add presets and blocks together. When removing a preset, remove the corresponding `model` and `replace` together or select a valid replacement. Block definitions cannot set `clip` separately. Older `models/` directories may lack `crystal`. Check before enabling.

Models affect only appearance. Vanilla collision, tool requirements and player checks remain. Definitions without models need no edits. Clients without this capability see stone.

Manual coordinate displays win. Withdrawing one restores the latest registered model if the stone remains. Predicted mining temporarily hides the model. It returns if the server denies mining and restores the block.

### Display limits and diagnosis

- Per viewer and chunk, the server selects the first 128 displayable instances in ascending X, Y, Z order. Later duplicate UUIDs are ignored. Clients without mesh replacement keep vanilla for `replace: true`.
- The client registers at most 4096 candidates. A snapshot exceeding capacity withdraws that chunk's automatic displays until a later snapshot. Manual displays, automatic mobs and automatic blocks share 128 primary model slots in that priority order. Nearer blocks win remaining slots.
- Limits leave identity and mining rights intact. In dense areas reduce models per chunk, then check presets, resources, client version and manual displays at the same position.

### Match order

1. Match actual carrier and placed item. For multiple matches take the first ID in lexicographic order. Test only its `place.condition`. Failure cancels placement without trying another definition or vanilla placement.
2. For registered blocks, look up the stored ID. Tool restrictions reject empty hands even with negation. With only `break.condition`, vanilla tool rules apply. Speed changes preserve protection, drops and durability.
3. Each section has its own [item rules](item-matching-audit.md). `item-condition` is a complete inline condition. `rule` references IDs from `item-conditions/`. With both, evaluate `rule` and refer to the local condition as `this`. Use `!`, `&&`, `||` and parentheses.

The ore uses `stone-custom` in `place.rule`. Its `break.rule` of `this && rare-tag` requires a diamond pickaxe with custom data `neige.tier` set to `rare`. Check [named conditions](../../../../../server-plugin/src/main/resources/item-conditions/example.yml) before enabling. To require only a diamond pickaxe, keep `break.item-condition` and remove `break.rule`.

`condition` uses [NeigeItems Condition](server-configuration.md#player-conditions). Omit it for unrestricted players. The server compiles at load and evaluates current player state with `blockId` set to the definition ID. `perm('mine.crystal.break') && !player.isSneaking()` requires permission and no sneaking. Exceptions deny the operation. Avoid standalone `permission`.

Enabled entries reject unknown fields, explicit nulls, empty conditions, undefined names or player checks that fail to compile. Even `!missing` and `this || missing` reject the batch for an unknown reference. Correct the file and reload. Failure preserves current rules.

## Placed stone

The chunk stores a definition ID and unique placement ID. Chunk unloads and restarts preserve lookup by ID. Reloaded rules apply to existing stone and miners must restart. Survival checks eligibility at start and settlement. Brief permission loss in between can go undetected. Creative left clicks also check tool and player conditions.

A registered stone in a piston move list cancels the entire move. Explosions exclude only registered blocks. Mob changes and environmental destruction firing `BlockDestroyEvent` are protected too. Plugins writing directly to the world must handle markers themselves, especially when replacing stone with stone.

## Disable and restore

- Deleting, renaming or disabling a definition preserves placed identities and protection. Restore the ID and rules and reload to allow mining again.
- An authorized add-on can [unregister the original instance](custom-blocks-api.md) to restore ordinary use. This removes only the marker and leaves the stone in place. Keep other chunk data intact.
- If malformed persistent keys make a chunk's key list unreadable, automatic models pause there. The console reports the world UUID and chunk coordinates once per chunk. Markers and per-block protection remain. Back up the world, repair invalid keys and reload the chunk.
- Uninstalling or downgrading removes protection but may leave markers. Check existing directories and back up worlds and configuration before upgrading. See [upgrades](upgrades.md).
