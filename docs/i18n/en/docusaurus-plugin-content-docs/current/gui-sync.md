# GUI variable synchronization

Use `GuiManager.setVariable(player, key, value)` for the active screen and `setOverlayVariable(player, overlayId, key, value)` for a HUD or world panel. Existing `guiManager.setVariable` scripts work. Direct writes to `GuiInstance.variables` do not trigger synchronization.

A hundred writes in one tick to one player's instance produce at most one ordinary full-state update. Last write wins per key. Different keys travel together. Overlays using the same template batch independently.

An unchanged final map can skip automatic transmission, even after intermediate changes. This optimization requires per-frame refresh for the screen and all components, with no inputs, mapped slots or private `sections`. Manual or timed refresh, slots and input sources can still refresh on identical writes. Explicit interaction and post flushes, initial opens and unacknowledged retries remain.

## Update the original screen

If a player reopens the same shop during a price lookup, `setVariable(player, ...)` targets the currently open shop. Use `engine.guiManager().setSessionVariable(player, guiId, sessionId, key, value)` to target the original. The enabled plugin returns a `CompletableFuture<Boolean>`.

Capture the original player, instance ID and session ID before deferring work. Get `gui-instance` from the server action or post `ActionContext`. Use the definition ID for screens and `overlayId` for overlays. An overlay's `guiId()` identifies a potentially shared template.

```java
static CompletableFuture<Boolean> showPrice(GuiManager gui, ActionContext context,
                                             CompletableFuture<String> price) {
    var params = context.getParams();
    if (params == null || !(params.get("gui-instance") instanceof GuiInstance source)) {
        return CompletableFuture.completedFuture(false);
    }
    var player = source.player;
    var guiId = source instanceof GuiOverlaySession overlay ? overlay.overlayId : source.guiId();
    var sessionId = source.sessionId;
    return price.thenCompose(value -> gui.setSessionVariable(player, guiId, sessionId, "price", value));
}
```

Outside an action call `gui.findInstance(player, guiId)` when starting the request. Skip absent instances. Matching screens take precedence over overlays. Use action context to disambiguate. Looking up on completion can select a new session. Scripts reach the manager through `guiManager.getPlugin().guiManager()`.

- Calls on the owner thread complete immediately. Others run on the entity scheduler and recheck instance and connection. Chain asynchronously. Never block tick threads. Completion may run on caller, retirement or disable threads. Reschedule before using Bukkit.
- `true` means accepted, including skipped identical writes. Ordinary updates use the existing protocol without delivery acknowledgment.
- Missing, blank or mismatched IDs, closed or reopened screens, replaced or cross-world overlays, logout, reconnect, transfer, rejected scheduling, player retirement or plugin disable return `false`. Other failures complete exceptionally. Player, key and value must be non-null.

## Ordering

- Owner-thread writes are immediately readable. The first schedules next-tick delivery of current variables and slots. An earlier write in that next tick flushes the previous state first.
- Cross-thread writes capture the session and count toward the tick that executes on the entity scheduler. Folia reads inventory and sends on the owning region.
- Valid interactions and posts flush pending changes first. Slot changes synchronize immediately. Post handlers synchronize writes before replying.
- A player leaving or an instance closing or changing discards the pending reply. Processing can still finish.
- Closing or replacing an instance cancels its client posts and continuations without reporting timeouts. Disconnect cancels all. Live requests retain a 30-second timeout.
- Close, reopen, replacement, removal or logout discards unsent batches. Reload preserves open sessions and updates future opens.
- Ordinary updates keep sequence numbers without a fixed 20-tick resend. An unacknowledged open retains one retry with the session rechecked and fresh variables and slots.

## Verification

Write 100 times each to a screen, HUD and world panel in one entity task. Compare server sequences, actual client counts and final values. Expect one `update` and two `overlay-update` packets. Test clicks, the old retry window, reload, reopen, replacement and close. Confirm updates precede post replies and old requests cannot reach a reopened instance.

`gui-sync.traffic` records encoded bytes and received counts for one key, 100 keys, identical values and reverted values. Expect one packet per instance for each of the first two and zero for the last two. Check identical refreshes with slots, inputs and manual caching. Compare session write results with delivery after delayed posts, overlay replacement and backend switches.
