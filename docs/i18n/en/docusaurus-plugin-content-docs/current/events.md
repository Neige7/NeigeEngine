# Client events

Group listeners by feature in `plugins/NeigeEngine/events/`. Each top-level ID must be unique across subdirectories. Fresh installs include a disabled `example.yml`. Duplicate IDs or invalid fields preserve the previous batch on reload. Only `EVENTS` clients receive listeners.

## Trigger a camera from a key

Save to `events/preview.yml`. Enable `crystal-preview` in `keys/` or change `source` to your binding. Run `neigeengine reload` and press the key.

```yaml
# Unique listener ID.
preview-hint:
  # Initial key press.
  event: key-press
  # Binding ID survives remapping.
  source: crystal-preview
  # First event every twenty ticks.
  throttle-ticks: 20
  # Client action using the focus preset.
  actions:
    - "play-effect: focus"
    - "js: client.record('preview-' + value)"
```

| Event | When | Nashorn `value` |
| --- | --- | --- |
| `ready` | Once after session bindings and listeners load | Empty string |
| `tick` | Every client tick | Tick number as text starting at 1 |
| `key-press`, `key-release` | Initial press or release including release on screen open | Binding ID |
| `key-short`, `key-long` | Short on release, long at `threshold-ticks` | Binding ID |
| `signal` | Matching `client-event: emit` | Payload text or empty string |

Client ActionManager compiles conditions, lists, Nashorn and display actions once. `component` identifies the listener, `action` the event and `value` the trigger string. Variables and global share the key session. There is no current GUI component. Keep `actions` public and handle rewards, permissions and private values server-side.

## Signals and subscriptions

This listener keeps the most recent notification only while subscribed. Use actions on either side. Add-ons can call `plugin.getEffects().event(player, "emit quest 到达目标")` on the observer thread. The result indicates server acceptance.

```yaml
# Quest feedback.
quest-hint:
  # Disable to omit delivery.
  enabled: true
  # Named signal.
  event: signal
  # Match name.
  source: quest
  # Wait for subscription.
  auto-subscribe: false
  # Restart the ten-tick wait on new input.
  debounce-ticks: 10
  # Add two ticks after debounce.
  delay-ticks: 2
  # Treat payload as text.
  actions: "js: client.record('quest-' + value)"
```

| Action | Effect |
| --- | --- |
| `client-event: subscribe quest-hint` | Subscribe once. Repeats preserve timing |
| `client-event: emit quest 到达目标` | Notify matching signal listeners. Text can include spaces |
| `client-event: cancel quest-hint` | Cancel pending and running work, reset throttle and stay subscribed |
| `client-event: unsubscribe quest-hint` | Cancel and unsubscribe. A later subscription receives new events only |

## Timing and cancellation

- `enabled` and `auto-subscribe` default true. Missing `source` matches any binding or signal. `ready` and `tick` reject it.
- All three timers use 0–72000 client ticks, default 0. `throttle-ticks` keeps the first in a window. `debounce-ticks` waits after the last. They are exclusive. Tick events cannot debounce.
- Allow one pending or running action per listener. `delay-ticks` retains the first trigger unless debounce restarts with the last. Busy listeners skip new triggers. Limit 128 listeners per session and signal depth 16.
- `delay: 20` pauses a chain for 20 client ticks. Cancellation skips remaining actions, queued continuations and post callbacks. Return the Future from JS to chain async work. Completed effects remain and independently started threads keep running.
- Only configured actions are delivered. Emit carries a name and text. Reload, transfer and disconnect clear old sessions. New listeners require subscription again.
- `unload-actions` runs synchronous cleanup once per effective subscription ending. See [lifecycle](lifecycle.md).

## Integration tests

Inspect `neige-effects.events`. Add temporary event and key files in isolation. Check keys, server signals, throttle, debounce, delay, asynchronous cancellation, exception isolation and duplicate subscriptions. No old actions should survive reload. Remove test files, reload and verify original counts.

`neige-effects.events.listeners` reports subscribed, pending, running, started, completed, failed, cancelled, throttled, debounced, last-value and error by ID. Throttled includes busy skips. Error exposes only type. Other listeners continue after a failure.

Use the matching Velocity bridge. Debug records packet size and origin. Send 24 numbered signals from one key and verify order. Test separately with other asynchronous PluginMessageEvent handlers.
