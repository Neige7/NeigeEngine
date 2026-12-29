# Actions and Nashorn scripts

NeigeItems `BaseActionManager` compiles server actions and `Action.eval(...)` executes them. The mod compiles client actions and honors handler thread requirements. Both use similar strings and `js:` results with separate permissions and bindings. See [action names](action-reference.md) and [expressions](expressions.md).

## 1. Syntax

Both root and component actions can target each side. Open and close run once per lifecycle. Resizing an instance does not repeat open.

```yaml
# Screen lifecycle.
actions:
  # Server.
  server:
    # Record opening.
    open: "gui-record: server-open"
  # Client.
  client:
    # Initialize local state.
    open: "client-set-variable: tab first"
    # Record local close.
    close: "client-record: screen-close"
```

Legacy `actions.open` and `actions.close` still work. Explicit `actions.server` entries win. A component trigger may be a map action. Only client actions travel with a screen. Server events and post handlers stay on the backend. See [form requests and replies](gui-inputs.md#submit-selected-fields).

String shorthand runs server-side.

```yaml
actions:
  click:
    - "tell: &a按钮被点击"
    - "sound: block.note_block.pling 1 1"
```

To run on both sides specify `server` and `client`.

```yaml
actions:
  server:
    click:
      - "gui-record: server-click"
  client:
    click:
      - "client-set-variable: local-status clicked"
      - "js: neigeClientRecord(client, 'client-click'); true"
```

General form

```text
action-id: content
```

NeigeItems resolves the registered handler by ID and parses content with its node rules. Lists run sequentially until a `StopResult`.

## 2. JavaScript actions

Use `js:` under lifecycle entries such as `actions.open` or `actions.close`.

```yaml
actions:
  open:
    - "js: neigeGuiRecord(guiManager, player, 'open-js')"
  close:
    - "gui-record: closed"

components:
  action-button:
    type: button
    actions:
      click:
        - "js: guiManager.record(player, 'button-js'); guiManager.setVariable(player, 'status', 'clicked'); true"
```

| JS result | Interpretation |
| --- | --- |
| `null` | Success, continue |
| `true` | `SUCCESS` |
| `false` | `STOP` |
| `ActionResult` | Use directly |
| `CompletableFuture` | Await completion |
| Other | Success |

## 3. Server GUI context

The engine creates an `ActionContext` with the following bindings.

| Name | Value |
| --- | --- |
| `player` | Current player injected by NeigeItems from the caster |
| `target` | Action caster |
| `gui` | GUI ID |
| `action` | Trigger such as `click`, `change` or `open` |
| `value` | Submitted text, usually empty for buttons |
| `guiManager` | Engine `GuiActionManager` |

Call GUI methods from JS.

```javascript
guiManager.record(player, "marker");
guiManager.setVariable(player, "key", "value");
```

`record` writes to the in-memory event queue. `setVariable` changes the player's current session and sends an `update`.

## 4. Client actions

The client compiles GUI, key and event definitions on receipt. Screens target the current instance. Keys and events have separate local sessions.

| Name | Value |
| --- | --- |
| `client` | Exposed client API |
| `gui` | GUI ID |
| `component` | Triggering component ID |
| `action` | Trigger such as `click` or `change` |
| `value` | Submitted field text, usually empty for buttons |
| `variables` | Client variable snapshot at execution |
| `vars` | Alias of `variables` |
| `global`, `glo` | Values shared within the GUI or key session |
| `input`, `output` | Request and callback data |
| `player`, `target` | Read-only local player, absent before joining |
| `context` | Current gui, componentId, actionId, value, variables, global and client |

`ActionApi` exposes variables, visibility, checked state, field access by ID, translation, scaling, rotation, opacity, `post`, `record` and `close`.

```javascript
client.setVariable("local-status", "clicked");
client.setVisible("local-panel", false);
client.record("local-click");
client.getVariable("local-status");
```

| Action | Example | Effect |
| --- | --- | --- |
| `client-set-variable` | `"client-set-variable: key value"` | Write a local variable |
| `client-show` | `"client-show: component-id"` | Show component |
| `client-hide` | `"client-hide: component-id"` | Hide component |
| `client-toggle` | `"client-toggle: component-id"` | Toggle visibility |
| `client-record` | `"client-record: marker"` | Record a client test event |
| `client-close` | `"client-close: "` | Close the local Screen |

Client code has no access to Bukkit, the server Player, `GuiActionManager` or server commands. The server can independently receive the same event. Local feedback can happen immediately while authorization and persistence remain server-side.

### Client JS compatibility

Actions, evaluators and nodes share restricted Nashorn. Use ES5, `const`, `let`, the built-in library, `client` in actions and `post(...).then(...)` callbacks. Server NeigeItems JS has its own environment.

| Unavailable on the client | Use instead |
| --- | --- |
| `Java.type`, `Packages`, `JavaImporter`, Java package globals | JS strings, arrays, objects, Math and registered actions |
| `load`, `loadWithNewGlobal`, host input, exit helpers and Nashorn-specific syntax | Public configuration or a trusted mod library |
| Raw Minecraft player, screen, script engine or action scope | Read-only player data, `client` methods and `context.componentId`, `context.actionId`, `context.value` |

Lookups use [player node keys](gui-schema.md). `player.get("main-hand")` and `target.get("food-level")` return strings or null for unknown keys. Accessors include `player.health`, `player.getHealth()`, `player.getMaxHealth()`, `player.getX()`, `player.isAlive()`, `player.getName().getString()` and `player.getStringUUID()`. `getScreen()` and `getScope()` do not expose internals.

Connect only to trusted servers and install trusted mods. Nashorn [ClassFilter](https://docs.oracle.com/en/java/javase/11/nashorn/nashorn-java-api.html), `--no-java` and disabled external loading limit type access. They cannot bound CPU, memory or objects exposed by other mods. Keep new APIs minimal.

## 5. Server actions

`GuiActionManager` adds these handlers.

| Action | Example | Effect |
| --- | --- | --- |
| `gui-record` | `"gui-record: button-click"` | Record an event marker |
| `close` | `"close: "` | Close the player's screen |
| `set-output` | `"set-output: result ok"` | Set a string in a post response |
| `set-output-int`, `set-output-long`, `set-output-double` | `"set-output-int: count 2"` | Set typed output. Failed conversions retain the string |

`server-plugin/src/main/resources/JavaScriptLib/lib.js` also provides this wrapper around `guiManager.record(...)`. It returns `true`.

```javascript
neigeGuiRecord(guiManager, player, "marker");
```

Use installed NeigeItems actions including `tell`, `actionbar`, `sound`, `command`, `console`, `condition` and `repeat`. Check handler registrations for async support.

## 6. JS conventions

Use ES5 syntax in the shared ScriptEngine. The only ES6 declarations allowed are `const` and `let`. Avoid `var`, arrows, template literals, destructuring, spread and `for...of`. Isolate local declarations in an IIFE.

```yaml
actions:
  click:
    - >-
      js: (function() {
        const next = "clicked";
        guiManager.setVariable(player, "status", next);
        return true;
      })()
```

A pure expression needs no wrapper.

```yaml
- "js: player.health > 10"
```

## 7. Threads

NeigeItems `Action` flags and `ActionContext` drive server scheduling. `gui-record` is async-safe. `close` requires the appropriate owning thread. Declare the correct safety flag on extensions. Avoid unconditionally scheduling every action or moving an entire Folia chain to a single thread.

Client actions run in context order. Async-safe actions in `async` can run on an executor. Game-dependent handlers return to the client thread. Delays and posts wait for timers and responses without blocking the game thread.

## 8. Compilation and reload

Loading compiles server lifecycle entries (`actions.server.open`, `actions.server.close`, their legacy forms and `open-actions`/`close-actions`), post conditions, allow and deny actions and component handlers. Server reload rebuilds them. It prepares `actions.client` for compilation when the mod receives a new description.

NeigeItems supplies the server script engine. Both client mods load the bundled Nashorn 15.11.10 fork in a separate class loader. A syntax error records a client event and stops the chain. Client scripts have no server privileges.

## 9. Trust boundary

Treat `component`, `action` and `value` as untrusted. The server requires an active player instance, matching GUI or overlay ID and nonempty `session`, a known component and an action registered in its compiled map. Add-ons must still verify permission, state, inventory and amounts.
