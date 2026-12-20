# Connection state and listener cleanup

## Receive link events

Declare the NeigeEngine dependency and register a Bukkit listener for `pers.neige.engine.event.ClientLinkEvent`. Use `getPlayer()`, `getStage()` and `getLink()`. This synchronous, non-cancellable event runs on the player's owning thread. `plugin.getEffects().link(player)` returns the current link or null before negotiation or after departure.

```java
@EventHandler
public void onLink(ClientLinkEvent event) {
    if (event.getStage() != ClientLinkEvent.Stage.READY) return;
    if (!event.getLink().supports(ClientCapabilities.EVENTS)) return;
    engine.getEffects().event(event.getPlayer(), "emit quest ready");
}
```

Here `engine` is the current plugin instance. The example signals the quest listener in [client events](events.md). For delayed work save the link and recheck `engine.getEffects().link(player) == saved` on the player's thread before acting. Each negotiation has its own object, including waiting and timeout states. Discard work after reconnect or renegotiation even with identical status, version and capabilities.

| Stage | Trigger | Response |
| --- | --- | --- |
| `RELOAD` | New negotiation replaces an online player's link in `waiting` state after configuration apply, manifest changes or retry after timeout | Cancel old tasks and wait. First connection and failed configuration checks do not emit this |
| `READY` | Valid report and initial configuration sent | Send supported actions. The separate `ready` listener follows client loading |
| `REJECTED` | Current report failed negotiation | Check `event.getLink().status()`. Resource errors and outdated assets may recover within the same round |
| `TIMEOUT` | No valid reply within 400 server ticks, state `no-response` | Check mod and resource loading. Run `/neigeengine resources refresh` when ready to start another round |

Identical resource rejections after client refresh within one round resend `client-status` and preserve the link without repeating notices or `REJECTED`. For minimum resource version 3, reports 2, 2, 3 produce one `REJECTED` then one `READY`.

Timeout, readiness and final rejection invalidate later reports in that round. A new round replaces correlation IDs and cancels timeout checks. Reports for previous players, configurations and stale manifests are invalid. Capabilities describe presentation and interaction support. The server still checks gameplay permissions. See [client protocol](client-protocol.md).

## End client subscriptions

Add `unload-actions` to one listener under `plugins/NeigeEngine/events/`. This example plays a camera on a signal and stops it on unsubscribe.

```yaml
# Reserve the focus camera for this listener.
quest-camera:
  # Listen for local or server signals.
  event: signal
  # Handle quest signals only.
  source: quest
  # Subscribe automatically on session readiness.
  auto-subscribe: true
  # Play the configured camera on trigger.
  actions: "play-effect: focus"
  # Stop it when the subscription ends.
  unload-actions: "stop-effect: focus"
```

- `client-event: cancel quest-camera` cancels active work while retaining the subscription. Use `client-event: unsubscribe quest-camera` to end it.
- Ending a valid subscription cancels waits, delays and asynchronous chains, then runs cleanup once. Repeated unsubscribe, absent subscriptions and compilation failures run no cleanup. Resubscription starts a new cycle.
- Clients compile main and unload actions together. JS syntax errors anywhere, including nested actions, conditions and Evaluators, disable the listener and prevent manual subscription. A valid subscription still unloads once if never triggered or if runtime execution failed.
- Cleanup receives the listener ID as `component`, `unload` as `action` and `unsubscribe`, `reload` or `disconnect` as `value`. Proxy transfers replacing only negotiation use `reload`. Ordinary dimension changes keep subscriptions.
- Use immediate local actions only. Cleanup cannot change subscriptions or emit signals. Unfinished asynchronous steps cancel immediately without crossing sessions. Prior side effects and external threads started by scripts remain outside cancellation.
- Listener settings are public. Clients require both `EVENTS` and `EVENT_UNLOAD` (536870912) for listeners with unload actions. Other listeners in the directory still reach older clients.

## Integration checks

Check stage order, ownership and link identity. `neige-effects.events.unloads` counts successful unloads across sessions by reason. Missing entries mean zero. `failed` counts exceptions and unfinished synchronous cleanup. Compare deltas after unsubscribe, reload and exit. Check for lingering cameras or delayed actions.

This event publishes only the player and current engine negotiation result.
