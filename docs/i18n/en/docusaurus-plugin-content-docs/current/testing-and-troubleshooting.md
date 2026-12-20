# Testing and troubleshooting

Start with a [manual smoke test](#2-manual-smoke-test) on an isolated server. In issues include game, loader, Java and engine versions, a minimal configuration, reproduction steps and a redacted error summary.

## 1. Automated tests

The repository includes Java tests. [Prepare platform files](getting-started.md#5-build-from-source) and run the Wrapper with JDK 25. Supply game instances, a test database and external integration tools separately.

```bash
./gradlew :common:test
./gradlew :server-plugin:test :client-mod:test
./gradlew :server-1201:test
./gradlew buildBoth
```

| Change | Additional checks |
| --- | --- |
| Settings and conditions | Vary name, style and nested data on the same material. Test [items](item-matching-audit.md) and [health bars](health-bars.md). Invalid references should preserve previous definitions. |
| Input, GUI and slots | Keyboard and mouse, focus, clipping, vanilla interaction, cancellation and counts after reopening and reconnecting |
| Models, cameras and filters | In-game views before, during and after playback and after resource refresh. Check visibility with two observers. |
| Blocks | Placement, wrong tool, denied conditions, interruption and consecutive breaks. Each successful break settles once. |
| Connections | Direct and proxy joins. Verify a new handshake after transfers and no inherited screens, actions, cache selection or permissions. |
| Persistence | Isolated accounts and database. Rejoin, transfer, restart and attempt concurrent writes. |

### Repeat on 1.20.1

Use Java 17, Paper 1.20.1 and Forge 47.4.1. Check [compatibility](compatibility-1201.md) for item JSON, large assets and fragments. Watch for duplicate channel registration after switching. Starting the next dig immediately after a block disappears must preserve the previous acknowledgment. Test 26.3 on both Paper and Folia.

## 2. Manual smoke test

For a regular player try the [travel guide](first-menu.md) without diagnostics. For the bundled [agent-test.yml](../../../../../server-plugin/src/main/resources/gui/agent-test.yml) follow these steps.

1. Start Paper 1.20.1 or Paper or Folia 26.3.
2. Confirm the engine and both dependencies enabled. For steps 7–8 set `control-port: 0` on the isolated server and restart. Expect `NeigeEngine listening on 127.0.0.1:<port>`.
3. Connect with the matching client.
4. Run `/neigeengine open agent-test`.
5. Verify background, text, button, diamond slot and input field.
6. Click the center of `Run NI Nashorn action`. Expect `Status: clicked`. A mask should intercept the leftmost eight pixels.
7. Type synthetic text and check the [local event queue](server-configuration.md#4-local-http-api) for `textbox-js-<value>`. Events include the input.
8. Close the screen and verify `close-js`. Restore `control-port: -1` and restart.

## 3. Common problems

| Symptom | First checks |
| --- | --- |
| K does nothing | [Enable the example](effects.md), close menus, chat and loading screens. Check versions, reload, `neige-effects.bindings` and `last-event`. |
| Invisible model or particles | Resource name, texture, `clip`, `neige-effects.error`, `frames`, `vertices` and target visibility in this world |
| Plugin fails to load | Java, game, JAR location, dependencies, main class and `plugin.yml` |
| `Unsupported class file major version 65` on 1.20.1 | Identify the class and JAR. Verify Java 17 and Paper 1.20.1 support or rebuild your add-on targeting Java 17. |
| Name rule fails on one version | Compare [formatting](compatibility-1201.md#matching-names-and-lore), `ignore-color` and available legacy tags. |
| Variable unresolved or unavailable | Distinguish client nodes, server nodes and PlaceholderAPI. Verify provider, ID conflicts and [version limits](variables.md#reload-and-limits). |
| GUI YAML error | Top-level indentation and `components` and `actions` nesting |
| Unknown GUI | File directly in `plugins/NeigeEngine/gui/`, `id` matching command argument and successful reload |
| Empty screen | YAML logs, `components` map and current mod |
| No screen | [Installation matrix](getting-started.md), matching versions, loader and namespaces |
| Client startup failure | Game, Java, loader and package versions. Exclude duplicates and development JARs. Find the first client exception. |
| Frozen GIF or MP4 | Resource loading, codec, visibility, consecutive frames and recovery after reload |
| Empty slot | `item` must be in the client registry. A server-only ID will not resolve. |
| Button unresponsive | `actions.client.click`, `actions.server.click`, session and component IDs, masks, clipping and server events. Legacy `actions.click` runs on the server. |
| Stale variables | Active player session, correct `setVariable` target and same GUI ID |
| HTTP unavailable | Disabled by default. Enable only in isolation, restart, read `engine-port.txt`, check port conflicts and use `127.0.0.1`. |
| Folia async access | Verify async-safe flags and `Player#getScheduler()`. Avoid moving a whole action chain onto a single main thread. |
| Old screen after reload | Reopen it. Reload retains existing `GuiSession` objects. |

## 4. Read logs in order

`/state` follows `AgentTest` only. For other players correlate events by name and GUI ID.

1. Check that `NeigeEngine` loaded and enabled.
2. Find `gui-reload:<count>`.
3. Find the target in `/state` under `gui.loaded`.
4. Check `gui.active`, `gui.gui` and `gui.session`.
5. Look for `gui-open`, `gui-action`, `gui-variable` and `gui-close` in `/events`.
6. Inspect NeigeItems action exceptions.

Keep accounts, passwords, tokens, API keys and forwarding secrets out of GUI files, results and logs.

## 5. After failure

Record the test ID and step, sanitized backend logs, structured `/health`, `/state` and `/events` results, mod state and exit codes. Close temporary backends, proxy and client or explicitly transfer persistent instances to the same orchestrator. Verify server state and action results alongside screenshots.
