# Paper and Folia support

One 26.3 server JAR runs on Paper and Folia. The separate 1.20.1 [Paper build](compatibility-1201.md) has no Folia coverage here. Player work goes to player schedulers. NeigeItems decides action threads.

## 1. Why one JAR works

- GUI logic uses Bukkit and player schedulers. Item, chunk, entity and mining adapters still read vanilla internals. See `platform.ServerAccess` for version boundaries.
- Both platforms share one compiled implementation.
- `plugin.yml` declares `folia-supported: true`.
- Player-specific opening, closing, variable updates and client messages use `Player#getScheduler()`.
- GUI structures and action definitions require no world-wide synchronous state.

## 2. Main call paths

### Client actions

```text
Bukkit plugin message
  → onPluginMessageReceived
  → player.getScheduler().execute(...)
  → GuiManager.handleClientAction
  → NeigeItems Action.eval
```

This enters the player's owning region scheduling context for player and GUI session operations on Folia. Paper runs the same logic through its player scheduler.

### HTTP fixture

Player operations `open`, `close` and `set-variable` under `/fixture` use `onPlayer(...)` to submit to the player scheduler and wait at most 10 seconds. `reload` uses the global scheduler because it loads definitions and may fire PlaceholderAPI registration events. Keep it off the HTTP worker.

### GUI actions

`GuiManager` delegates thread selection to NeigeItems through `canRunInOtherThread`, handler async-safety flags, action list composition and `ActionContext`.

Two examples from the [action reference](action-reference.md) illustrate this distinction.

- `gui-record` registers as async-safe.
- `close` registers as unsafe for asynchronous execution so NeigeItems schedules it appropriately.

## 3. Extension rules

### Recommended

- Verify thread ownership before calling Bukkit APIs for players, entities, worlds or inventories.
- Set async-safe flags accurately on custom NeigeItems actions.
- Let the action system manage thread changes and sequential Future chains.
- Prefer `Player#getScheduler()` for player work.
- Use server plugin APIs and isolate GUI settings from Folia thread internals.

### Avoid

- Unconditionally scheduling every action on the Bukkit global main thread.
- Wrapping all actions in main-thread dispatch to hide thread semantics.
- Accessing players, entities or worlds directly in HTTP workers or Netty callbacks.
- Depending on Paper-only NMS classes.
- Duplicating GUI business logic for Folia.

## 4. Reload thread boundaries

Reload reads files, parses settings and compiles actions. Once applied it resynchronizes relevant definitions and resources with online players. Player and world operations still require their owning schedulers. Avoid direct HTTP worker access. Ordinary windows retain their opening definition. Reopen to test changes.

## 5. Compatibility

Current 26.3 dependencies include the following.

- Paper/Folia 26.3 Bukkit API.
- The NeigeItems API used by the project build.
- Java 25.

On 1.20.1 the backend and client use Java 17 and Velocity still uses Java 25. Spigot and Folia 1.20.1 are unverified.
