# Architecture and data flow

A feature can span four stages. The server authorizes access, the transport sends data visible to that player, the client compiles it into a GUI or scene, and input returns for session checks. See [version selection](compatibility-1201.md) and [source and build guide](source-guide.md).

## Runtime flow

```text
Backend config → Load, compile conditions, validate references → Active definitions
                    ├─ Server actions, persistence, regions, clocks
                    └─ Player negotiation → Manifest and public data → GUI or scene
                                                     ↑                      ↓
                                           Request missing files    Input, selection,
                                                                    rendering, actions
                                                                            ↓
                 Check player, target and session on server ← Events, slot requests, post
```

- Ordinary screens can reuse static definitions. Variables, input, slots and callbacks belong to each session. Reopening the same ID invalidates old requests. World projections have separate instance IDs. See [variable synchronization](gui-sync.md).
- Keys, weapons, maps, channels and effects have separate public data and actions. Distinguish local cache, mounted resources and live instances. Renegotiate on server switch. Clear state tied to old coordinates and entities on world changes.
- Clients can change local variables, presentation and input. The backend rechecks rewards, charges, placement, mining and slot writes. Use [public interfaces](server-api.md) and events for add-ons. Avoid writing internal session or storage fields.

## Compatibility

| Layer | 26.3 | 1.20.1 |
| --- | --- | --- |
| Backend | One Paper/Folia JAR with players and chunks handled on [owning threads](paper-folia.md) | Separate Paper build targeting v1_20_R1 |
| Representation | Vanilla item and chat components, modern rendering and input | Raw NBT, streaming JSON and Forge rendering and input adapters |
| Downstream | NeoForge custom payloads | Legacy plugin message fragments reassembled on the Forge event channel |
| Gameplay | Shared [GuiPacket protocol](client-protocol.md), configuration loaders and client actions | Negotiated capabilities. See [coverage](compatibility-1201.md) for component mappings |

Backend adapters may read vanilla internal types. Check items, chunks, entities and mining on each target version. Velocity registers channels without converting game versions.

## Client code organization

- `client.action` holds action abstractions, contexts, results, managers and scripting runtime.
- `client.action.impl` supplies concrete actions.
- `client.evaluator` exposes Evaluator abstractions, factories and evaluation context.
- `client.evaluator.impl` supplies implementations, including lists in `impl.list`.
- `client.node` holds Node abstractions, registry and recursive dispatch. `NodeResolver` handles registration and resolution corresponding to NeigeItems `BaseActionManager`.
- `client.node.impl` provides one `NodeParser` per concrete node. Configuration uses Maps, inline nodes use escaped underscore arguments, and `NodeSupport` shares numeric, string and regex helpers.
- `common` holds shared GUI, component and overlay models, defaults, NBT-like binary codecs and the `GuiPacket` envelope. Both server and mod bundle its classes.
- `proxy-plugin` registers two Minecraft channels in Velocity without reading or changing payloads.
- `common.resource` handles file and pack manifests, SHA-256 and NBT serialization for resources, external GUI settings and other cached files.

### Node resolution

`ActionManager` owns a `NodeResolver`, registers all client-safe nodes at startup and exposes `registerNode` for add-ons. Individual parsers delegate lookup and recursion control.

1. `NodeResolver` handles `<node::...>`, private `sections`, `<key>` and `<var::key>` variables, section cache and unknown nodes. `${key}` remains literal.
2. Each `NodeParser` handles one node's configuration Map, inline arguments and argument-free form.
3. `inherit` resolves templates with an isolated section cache. `when` temporarily writes `value` only if present and restores the caller's cache on exit.
4. Server-only NBT, PAPI and item lore parsers retain their names on the client and report unsupported events without fabricating data.
