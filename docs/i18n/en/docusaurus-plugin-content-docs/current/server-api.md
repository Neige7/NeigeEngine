# NeigeEngine server API

Add `NeigeEngine` to `depend` in the add-on's `plugin.yml`. Reference the same-version server JAR as `compileOnly` and get `NeigeEngineApi` after enable. When listening for events also add NeigeItems and MySQLSaferModified for their event base classes at compile time. Keep these dependencies out of your JAR.

## Show content to a player

Run on the player's owning thread. Import `pers.neige.engine.NeigeEnginePlugin`. Here `player` is the current player and `destination` a target Location. `EnginePlayer` binds to one login. Retrieve it again after server switches or reconnects. Supply valid locations in the player's world. Use UUIDs for targets in other regions to avoid cross-region reads.

```java
var api = NeigeEnginePlugin.getInstance().getApi();
var view = api.player(player);
var link = view.link();
if (link == null || !link.ready()) return;
if (api.navigationIds().contains("compass")) {
    view.navigate(destination, 1.5, "compass");
}
view.showHud("overlay-test", "quest", 100);
view.setOverlayVariable("quest", "target-name", "Go to the destination");
```

A scene result of `true` means the session accepted dispatch. Assets, distance, unloaded targets and capabilities can prevent drawing. The server decides progress and rewards. Unknown GUI definitions throw an argument exception. Check dynamic IDs with `guiIds()` first.

| Task | Entry points |
| --- | --- |
| Available content | `api.guiIds()`, `presetTypes()`, `itemModelIds()`, `keyIds()` and `navigationIds()` return configuration snapshots. Retrieve again after reload |
| Link and screens | `view.link()`, `open`, `close`, `currentScreen`, `session`, `setVariable` |
| HUDs and world GUIs | `showHud`, `showWorldGui`, `setOverlayVariable`, `overlayIds`, `hideOverlay`. Use distinct instance IDs for simultaneous copies. Anchor to a position or same-region entity with height offset |
| Camera | `focus(preset, location)`, `focus(preset, entityUuid)`, `stopCamera()` |
| Scenes | `play`, `playAt`, `attach`, `animate`, `stop`, `stopAll`. Choose position or attachment by [preset type](effects.md#presets-and-playback). Access checks still apply |
| Entity models | `setModel`, `animateEntity`, `setBoneVisible`, `setLayer`, `clearLayer`, `restoreModel`. Specify a bone, clip, blend ticks, speed and duration |
| Costumes | `costume(uuid, EnginePlayer.CostumeSlot.HEAD, modelId)` supports HEAD, CHEST, LEGS and FEET. Pass null to restore equipment |
| [Costume layers and colors](item-models.md#costume-layers) | Call `plugin.getEffects().costume(viewer, uuid, "head:hat@2 hat ring=FF8844 @r=00FFFF")` on the viewer's owning thread using the NeigeEngine plugin instance. Send `"head:hat@2 restore"` to remove that layer. A return value of `true` confirms dispatch. The client checks the target and resources |
| Blocks | `setBlockModel`, `animateBlock`, `restoreBlock` change only the current view. Use [api.blocks()](custom-blocks-api.md) on the chunk's thread for persistent identities |
| Navigation | `navigate`, `follow`, `stopNavigation` with a Location or target UUID, arrival radius 0.25–32 and null style for the default route |
| Client events | `emit`, `subscribe`, `unsubscribe`, `cancelEvent`. See [client events](events.md) |
| Matching | `api.matchesItem(rule, stack)` reuses item rules. Run `matchesEntity(id, livingEntity)` on the entity's thread or supply an `EntityView`. Enumerate `itemConditionIds()` and `entityConditionIds()` |
| Regions and clocks | `view.region()`, `api.regions()`, `api.schedulers()`. See [region events](regions.md#queries-and-events) |

After asynchronous queries update only the original screen. Capture `view.session(id)` on the owning thread. If non-null, use `view.setSessionVariable(id, session, key, value)` in the callback. Its Future yields `false` for an expired instance. A main screen wins over an overlay of the same ID. See [session writes](gui-sync.md#update-the-original-screen).

## Slots and keys

```java
@EventHandler
public void onSlot(SlotClickEvent event) {
    if (!event.getGuiId().equals("warehouse")) return;
    for (var target : event.getTargets()) {
        if ("vault".equals(target.getContainer()) && !event.getPlayer().hasPermission("vault.use")) {
            event.setCancelled(true);
            return;
        }
    }
}
```

Import events from `pers.neige.engine.event`. Dragging fires one pre-click event. Check every target. See [cancellation, writes and results](storage.md#slot-events). For named containers first check `view.slotsReady()`. Read a copy with `getSlot(container, index)`, write with `setSlot(operator, container, index, item, amount)` and clear with `clearSlot(operator, container, index)`. Use the calling plugin as operator. Successful writes refresh referencing screens and projections. Empty slots return null. Unready data or busy locks throw `IllegalStateException`. Retry on a later player tick without blocking.

`ClientKeyEvent` follows session, cooldown and NeigeItems Condition checks. Inspect `getKeyId()` and `getPhase()` for PRESS, SHORT, LONG and RELEASE. Cancellation blocks the phase's server combo and actions. Cancelling PRESS also discards hold timing. Completed local actions remain.

## Choose an interface

Listen to `SlotChangeEvent` and `SlotChangedEvent` for persistent writes. Subscribe separately to slot click events for clicks. See [third-party API review](extension-guide.md#third-party-api-review) for stability and threading.
