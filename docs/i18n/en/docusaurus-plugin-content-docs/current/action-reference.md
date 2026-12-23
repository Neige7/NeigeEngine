# Action reference

These are engine additions. The server also supports installed NeigeItems actions. Read [context and scripting](actions-and-scripting.md). Define `actions.server` and `actions.client` separately. Putting playback in both can replay an effect twice.

## Strings

Quote `"action: arguments"` in YAML. Keep one space after the first colon, even for `"client-close: "`. Replace angle-bracket parameters. Square brackets indicate optional arguments. For actual nodes see [expressions](expressions.md).

## Available on both sides

Scene actions affect the current observer. Server calls check player and capabilities. Clients can only use delivered presets. Absolute coordinates belong to the current world. Use the [server API](server-api.md) for other observers, entities or persistent state.

| Syntax | Example and effect |
| --- | --- |
| `play-effect: <ID>` | `play-effect: focus` restarts the [preset](effects.md#presets-and-playback) |
| `play-effect-at: <ID> <x> <y> <z>` | `play-effect-at: impact 12.5 64 -8.5` positions a compatible preset |
| `attach-effect: <ID> [UUID]` | `attach-effect: comet` follows self or the given entity. See [trails](trails.md) |
| `animate-model: <ID> [clip]` | `animate-model: crystal pulse` preserves anchor and expiry. Omit clip to resume state selection |
| `stop-effect: <ID>` | `stop-effect: crystal`. Wildcard `*` stops many. Prefer stopping only your own effects |
| `entity-model: <operation>` | `entity-model: set guardian`. Also `restore`, `hide`, `show`, `animate`, `layer`, `layer-set`, `layer-clear`. See [bones and layers](living-models.md) |
| `costume: <part> <appearance or restore>` | `costume: head crystal-gear` changes [appearance](item-models.md) without writing equipment |
| `costume: <part:name@layer> <appearance or restore> [colors...]` | `costume: head:hat@2 hat ring=FF8844 @r=00FFFF` uses [named slots and local tinting](item-models.md#costume-layers). Remove that layer with `costume: head:hat@2 restore` |
| `block-model: <model or restore> <x> <y> <z> [replace]` | `block-model: crystal 10 65 20 replace` hides the vanilla mesh visually |
| `block-animation: play <x> <y> <z> <clip>` | `block-animation: reset 10 65 20` restores the [default clip](item-models.md#block-coordinates) |
| `camera: <operation>` | `camera: focus look-at 10.5 72 -31.5`. Also `record`, `mark`, `finish`, `edit`, `remove`, `play`, `stop`, `clear`. See [recording and focus](camera.md) |
| `navigate: <x> <y> <z> [radius]` | `navigate: ~8 ~ ~ 1` resolves relative coordinates at trigger time. `navigate: stop` ends early |
| `navigate-style: <style> <x> <y> <z> [radius]` | `navigate-style: guide ~8 ~ ~ 1`. See [navigation styles](navigation.md) |
| `client-event: <operation>` | `client-event: emit quest Arrived`. Use `subscribe`, `unsubscribe` or `cancel` with a subscription ID. See [events](events.md) |
| `js: <expression>` | Each side uses its own bindings and permissions. Boolean `false` stops the current client chain |
| `close` | Server closes current GUI. Client alias for `client-close` |

## Server replies and integrations

| Syntax | Behavior |
| --- | --- |
| `gui-record: button-click` | Record a diagnostic marker for the player |
| `set-output: title Welcome` | Write a post string. First space separates key and value |
| `set-output-int: count 2`, `set-output-long: id 42`, `set-output-double: ratio 0.5` | Write a number. Failed conversion retains the string, so check types |
| `npc-model: citizens 42 set guardian` | Assign NPC model. Undo with `npc-model: citizens 42 restore` |
| `npc-model: mythicmobs <UUID> set guardian` | Find by UUID. Replace the last two arguments with `restore` to undo |
| `cast-skill: mythicmobs FlameStrike` | Request a cast via [optional integrations](integrations.md). Withhold rewards on missing dependencies, denied permission or failure |

Send through declared channels only. Recheck permission, count, price and inventory in the active player session. See [forms](gui-inputs.md#submit-selected-fields).

## Client state

| Syntax | Behavior |
| --- | --- |
| `client-set-variable: hint Selected` | Write `<hint>` locally. Server updates can overwrite it |
| `client-set-global: tab home`, `client-set-global-int: page 2` | Write strings or integers to `global`. Also `client-set-global-long` and `client-set-global-double`. Invalid numbers become zero |
| `client-del-global: tab` | Remove key. Aliases include `set-global`, `set-global-int`, `set-global-long`, `set-global-double` and `del-global` |
| `client-show: info`, `client-hide: info`, `client-toggle: info` | Change visibility |
| `client-set-input: subject New title` | Replace text or omit value to clear. No user edit event |
| `client-set-checked: agree true` | Set the checkbox. Pass `false` to clear it. |
| `client-translate: icon 12 -4` | Set X and Y offsets. Alias `client-move`. Repeated calls replace offsets |
| `client-scale: icon 1.2 1.1` | Scale X and Y. Omit Y for uniform scale |
| `client-rotate: icon 30`, `client-alpha: icon 0.5` | Degrees and opacity. Clear with `client-reset-transform: icon` |
| `client-sound: minecraft:ui.button.click 1 1 70` | Both clients play a local UI sound. Supply the event ID, volume (0–4, default 1), pitch (0.5–2, default 1) and minimum interval for this event in milliseconds (default 0). Unqualified IDs use `neigeengine:`. Missing events and repeats during cooldown are skipped. Scripts can call `client.playSound(id)` or `client.playSound(id, volume, pitch, cooldownMs)`. |
| `client-close`, `client-record: marker` | Close screen or record a diagnostic event |
| `map: toggle` | Also `show`, `hide`, `zoom 4`. Requires [map access](map.md) |
| `delay: 20` | Wait 20 ticks, about a second. Discard callbacks on cancellation |
| `sync`, `async` | Change scheduling context. Unsafe handlers return to the client thread. Lists remain serial |
| `return: done`, `return-weight: 2 done` | Stop with optional label. Weighted form starts with return priority, default 1 |

## Structured client actions

Lists run in order until stopped. Use this as `actions.client.click` targeting `icon`. It enlarges and fades the icon, then resets it. Rapid clicks can start multiple chains. See [cancellation](events.md).

```yaml
# Scale uniformly.
- type: scale
  # Target.
  component: icon
  # Omit y to use x for both axes.
  x: 1.2
# Half opacity.
- "client-alpha: icon 0.5"
# Wait half a second.
- "delay: 10"
# Clear transforms.
- "client-reset-transform: icon"
```

| `type` | Fields and ordering |
| --- | --- |
| `list` | Children under `actions` or a direct YAML list |
| `string`, `raw`, `raw-string` | Provide `key` and `content`. Normal strings expand nodes. Raw passes content unchanged |
| `condition` | Boolean script in `condition`. On success run `async`, `sync`, `actions` in order. Otherwise `deny` |
| `key` | String `key` selects a branch in `actions`. Run `match-action` first on success, otherwise `default-action` |
| `contains` | Test `key` in `elements` for `contains-action` or `default-action` |
| `int-tree`, `double-tree` | Numeric `key` and `action-type` select a threshold in `actions`. Same match and default actions as key. See [evaluators](expressions.md) |
| `weight`, `condition-weight` | Each entry has `weight` and `actions`, optionally `condition` for conditional weights. Draw `amount` positive entries without replacement, default 1. `order: true` restores source order |
| `repeat` | Run `actions` for `repeat` iterations. Zero-based index in `global-id`, default `i` |
| `while` | Test `while` each iteration and run `actions`, then `finally` on exit. Limit 10,000. Set explicit bounds and delays |
| `label` | Run `actions` and absorb a stop matching `label` |
| `post` | Send `input` to the GUI `channel` and run `handler` with `output` after reply. See [forms](../../../../../server-plugin/src/main/resources/gui/input-form.yml) |
| `translate`, `move`, `set-translation` | Target `component` or `id`. Offsets `x` and `y` support nodes |
| `scale`, `set-scale`, `rotate`, `set-rotation`, `alpha`, `set-alpha`, `reset-transform` | Use `x`, `y` for scale, `degrees` for rotation and `alpha` for opacity. Reset needs only the ID |

These fields belong to the client. Check the installed NeigeItems release for server branches. See [source navigation](source-guide.md).
