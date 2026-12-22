# Persistent slots

NeigeEngine follows the NeigeWarehouse `Supplier + User + StorageImplementation + StorageMapV2` pattern. The plugin owns data models and SQL. MySQLSaferModified schedules loads, periodic and logout saves, and locking.

## Runtime objects

```text
SlotUserManager (MySQLSaferModified Supplier)
└── User (online player)
    └── SlotContainer (named container)
        └── StorageMapV2<Integer, EngineSlot> (slot change tracking)
```

- `EngineSlot` separates a quantity-one `ItemStack` from its logical count. Count changes avoid rewriting serialized metadata.
- Hold the `SlotContainer` write lock for reads and writes to serialize GUI, action and save access.
- `SlotChangeEvent` can cancel or modify the item and amount before writing. `SlotChangedEvent` follows the write.
- `User.exportAllChanges()` exports only `StorageMapV2` changes for a batched MySQL write by `SlotStorage`.

## Database

[`schema/mysql.sql`](../../../../../server-plugin/src/main/resources/schema/mysql.sql) uses the MySQLSaferModified `{prefix}` placeholder. Default `neigeengine` gives table `<prefix>_slot`. The first three fields form the primary key.

- `uuid` is a `BINARY(16)` player UUID.
- `container` matches `[A-Za-z0-9_-]+` with at most 64 characters.
- `slot` is a nonnegative index.
- `item` holds Paper `ItemStack.serializeAsBytes()` data.
- `amount` stores the logical count.

## Lifecycle

1. On join MySQLSaferModified calls `SlotUserManager.loadData` asynchronously.
2. `SlotStorage` reads and deserializes all containers and slots into `User`.
3. Obtain `SlotUserManager.INSTANCE.get(uuid)` and lock the target `SlotContainer`.
4. On logout, periodic save and shutdown MySQLSaferModified calls `saveData`/`cycleSaveData` and manages connections and player locks.
5. NeigeEngine also saves resident users at disable to preserve pending changes during a plugin-only reload.

## Code example

Run on the player thread. Skip unloaded data, reconnections, busy containers and cancellations. Read back the actual amount because listeners can change it.

```java
User user = SlotUserManager.INSTANCE.get(player.getUniqueId());
if (user == null || user.getPlayer() != player) return;
SlotContainer container = user.getSlotContainer("warehouse");
if (!container.tryLock()) return;
try {
    if (!container.setSlot(plugin, 0, new ItemStack(Material.DIAMOND), 32)) return;
    EngineSlot slot = container.getSlot(0);
} finally {
    container.unlock();
}
```

Always lock. Database work can run asynchronously. Schedule GUI, inventory, entity and world operations on the appropriate owner.

## GUI mapping

Map `slot.identifier` to `storage:<container>:<slot>`. The server resolves the active definition, attempts container locks and tracks writes through `StorageMapV2` and MySQLSaferModified. If a save holds the lock the interaction leaves the cursor and target untouched. Record a busy or unchanged result. An old client snapshot cannot confirm success.

## Slot events

Custom screens use their own input protocol. Listen under `pers.neige.engine.event` without simulating Bukkit inventory clicks.

Ordinary left and right presses on mapped slots resolve on release. A single slot gets `click` or `right`. Crossing multiple interactive mapped slots sends one `drag` without first clicking the starting slot. If any target is hidden, disabled or rebound at release, the client cancels the gesture. Shift transfers still run on press. Native container slots keep vanilla input.

1. After session and component checks, `SlotClickEvent` fires once per gesture, even on empty slots. `getClick()` returns LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT or NUMBER_KEY. `getHotbarButton()` returns 0–8 for numbers and -1 otherwise. For drag use `isDrag()`, the button and ordered `getTargets()`.
2. `getTarget()` gives the first component ID, identifier, nullable container, slot, item copy and independent amount. `getCursor()` returns a pre-action copy. `setCancelled(true)` blocks writes and server component actions. Local actions already run remain effective.
3. Each persistent target gets a cancellable `SlotChangeEvent`. One veto rejects the entire drag without touching other slots or cursor. Apply accepted changes together and fire `SlotChangedEvent` per slot. Listeners own any independent writes they make.
4. Accepted operations fire `SlotClickedEvent`. Check `isChanged()`, `getResults()` and `getResultCursor()` before component server actions run. Cancelled, stale or invalid operations get no success event.

Register each concrete event separately. Both extend `SlotInteractionEvent`. Correlate `getGuiId()` and `getSessionId()`. Compare pre-action `SlotSnapshot` entries in `getTargets()` with results. `getItem()` is a nullable copy. Editing it cannot write back. Compare persistent counts via `getAmount()`.

Direct [slot API](server-api.md#slots-and-keys) writes fire persistence events only. Component interactions also support inventory, equipment and vanilla containers. Persistent counts can exceed a stack. Withdrawals respect carry limits.

## Test

On Folia and Paper clear a slot, write diamonds, check quantity, change the count and verify incremental saving. Restart the backend. Reconnect the same running client, check the saved amount, clear the slot and verify deletion. Restart the client only if its mod changes.
