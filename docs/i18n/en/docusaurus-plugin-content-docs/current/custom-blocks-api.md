# Custom block identity API

This experimental API manages real stone placed under [custom block rules](custom-blocks.md). Setting a coordinate display alone leaves identity unchanged. Declare NeigeEngine in `plugin.yml` and compile against the matching server JAR. `NeigeEnginePlugin.getCustomBlocks()` returns the manager or `null` before enable or after disable.

| Method | Result |
| --- | --- |
| `definitionId(block)` | Definition ID at placement. Survives disabling or removing the definition. Ordinary blocks return `null` |
| `instanceId(block)` | UUID for this placement. Replacing the same definition at the same position generates a new one. Ordinary blocks return `null` |
| `unregister(block, expectedInstanceId)` | Remove the marker and return `true` only if the current UUID matches. Stone stays and behaves as ordinary stone. Missing, removed or replaced instances return `false` |

Call all three on the owning thread of an already loaded chunk. Wrong thread, unloaded chunks, corrupted markers or disabled managers throw `IllegalStateException`. The API never forces loads. Identity removal fires no break event, checks no gameplay permission and creates neither drops nor durability loss. Authorize and check protection in your add-on first.

A `true` result confirms server marker removal. Existing viewers lose automatic models at the next chunk synchronization. The result gives no client refresh guarantee. Manual displays remain the caller's responsibility.

## Remove a marker while preserving stone

Run both methods on the target chunk's owning thread. Save world identity, coordinates and the UUID from `capture` when starting. Skip null UUIDs. After delayed work retrieve the loaded block from the original world and coordinates. Pass the saved UUID to `remove` to protect newer placements.

```java
import java.util.UUID;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;
import pers.neige.engine.NeigeEnginePlugin;

final class BlockIdentityExample {
    static UUID capture(Block block) {
        var blocks = JavaPlugin.getPlugin(NeigeEnginePlugin.class).getCustomBlocks();
        return blocks == null ? null : blocks.instanceId(block);
    }

    static boolean remove(Block block, UUID expected) {
        var blocks = JavaPlugin.getPlugin(NeigeEnginePlugin.class).getCustomBlocks();
        return blocks != null && expected != null && blocks.unregister(block, expected);
    }
}
```

On Folia use the target location's `RegionScheduler`. In the callback check `world.isChunkLoaded(x >> 4, z >> 4)` first. Silent stone-to-stone changes by another plugin cannot be distinguished. After authorization and before writing the world, explicitly unregister the original instance. Avoid unregistering in placement events that can still be cancelled.

## Placement and mining boundaries

- Placement uses the event's actual held item. Failed player conditions after a definition match cancel the placement. The engine respects `canBuild()` and protection cancellations. Later cancellation rolls back temporary registration by this UUID. Follow Bukkit conventions and observe only at `MONITOR`.
- Survival checks current rules at both start and settlement. Slot or hand changes, interruption, death, game mode or world changes and exit clear mining state. Completion compares the original world, coordinates, instance, selected slot and item snapshot. Successful reload requires a new start. Failed reload preserves the batch. Missing definitions preserve the marker and deny mining. Restore the definition or use an authorized add-on to remove the marker.
- Creative skips vanilla mining start. The engine accepts only main-hand left clicks allowed by distance, world border and interaction protection. This record applies once to that player, tick, position and original instance. Switching to creative cannot complete old survival progress. Both modes check tool and player conditions at final break. `Player.breakBlock` without the matching start record cannot break marked blocks. Ordinary breaking uses vanilla speed, drops, experience and durability.
- Vanilla can settle interrupted mining late. While previous progress is pending, the same player's new custom stone attempts are temporarily rejected to protect newer instances. Only public `hasDelayedDestroy` state is available, so a different custom stone may also require waiting and restarting.
- Conditions do not run every tick. Brief permission loss restored before settlement or silent tool swaps restored in time can go undetected. See [mining speed](custom-blocks.md#mining-speed) for multipliers and interruptions.
