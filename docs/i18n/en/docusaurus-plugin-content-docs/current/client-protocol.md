# Client protocol

## 1. Protocol model

The 1.7.0 handshake adds the optional boolean `scene-placement-v1`, defaulting to false. Only connections advertising this feature receive `play-effect` or `stop-effect` with an `instance` UUID. Together with the preset ID it identifies a [single cast](effects.md#scene-placement), independently of existing capability masks and ordinary named effects.

The server holds authoritative state. The client renders it and submits input for validation.

```text
Server YAML
    │
    ▼
GuiDefinition / GuiSession
    │  neigeengine:main
    ▼
NeoForge CustomPacketPayload or GuiPacket reassembled on Forge
    │
    ▼
client.gui.GuiScreen + `client.action.ActionManager`
    │  neigeengine:action
    ▼
Server session and action checks
```

Both sides share the engine namespace.

```text
neigeengine:main    Server → client GUI messages
neigeengine:action  Client → server GUI actions
```

Both game versions use the same engine messages within their own connections. NeoForge carries custom payloads on 26.3. Forge `ClientBootstrap` receives messages after channel registration on 1.20.1. Direct and Velocity connections target the current backend without translating vanilla protocols. Determine capabilities from the current negotiation independently of game version.

### Server transfers through a proxy on 1.20.1

Velocity can send another login packet over the same connection. Forge 47.4.1 installs filters before announcing channels. Adding `forge:vanilla_filter` twice throws and interrupts registration. `ConnectionFilterMixin` reuses only a same-name, same-class filter on that connection. New connections install normally. Same-name conflicts of another type still surface. Keep the pipeline intact and test transfers without restarting the client.

Observe departure and arrival on both backends. Verify a new `client-link`, `client-report` and a real interaction. Movement alone cannot confirm channel registration. See [testing and troubleshooting](testing-and-troubleshooting.md).

## 2. Envelope

Both sides use two strings and one binary field.

```text
kind
gui-id
data: compact NBT-like compound bytes
```

Strings are UTF-8 with a VarInt byte length. `data` also uses a VarInt length. `GuiPacket` limits the encoded and decoded `data` array to 8 MiB. Downstream transport has tighter limits. Invalid lengths, excessive NBT nesting and truncated data are rejected. `common` provides GZIP helpers in `NbtCodec` for compression without changing GUI models.

`GuiData`, `GuiComponentData` and `GuiOverlayData` restore omitted defaults, including `x: 0`, `loop: true`, empty `client-actions` and default screen dimensions. YAML comments never enter the data tree. Server actions stay out of client packets.

On 1.20.1 `PluginFrames` allows up to 1 MiB per complete downstream message. Messages up to 32766 bytes go directly. Larger messages split into 24 KiB fragments with number, total length and offset. Ordered reassembly precedes normal decoding. Disconnect clears fragments. Resource files split into independent resource messages first.

26.3 clients register NeoForge `CustomPacketPayload` and `StreamCodec`. Bukkit plugin messages carry the same bytes on the server.

## 3. Server to client

### Key and effect negotiation

1. `client-link` supplies a new revision, server version and expected manifest fingerprint. Clients immediately withdraw old bindings and scenes. Manual resources use an empty fingerprint. Automatic mode waits for the specified files, completed reload and removal of the loading overlay. Late earlier results cannot confirm the new manifest.
2. `client-report` returns revision, protocol 1, three-part mod version, integer loaded resource version, fingerprint, failure flag and capabilities. Both key and scene bits are required. Other bits are checked separately. Only the current player, configuration and manifest can report. Reports govern presentation compatibility. Permissions, gameplay checks and device consent remain separate.
3. Rejection returns a reason in `client-status`. Success sends public presets, bindings, remap permission and profile in `effect-data`. Subsequent `key-input` carries binding ID, pressed state and revision. Add-ons can inspect `plugin.getEffects().link(player)`. Ready sessions ignore duplicate reports.

| Status | Response |
| --- | --- |
| waiting / no-response | Expect `client-status` at the 400-tick timeout. Check mod and assets, then run `/neigeengine resources refresh` for a new round. See [link lifecycle](lifecycle.md) |
| invalid-version / protocol-mismatch / missing-features / client-outdated | Check build versions, protocol and capability bits |
| manifest-mismatch / resource-error | Check resource rate limits, files and loaded manifest, then refresh after recovery |
| resource-outdated | Update the actual loaded pack version and refresh |
| ready | Bindings and scene definitions have been dispatched |

### Base capabilities

Find these constants in `ClientCapabilities`. The first 24 `capabilities` bits appear below. Seven additional bits cover input, subscriptions, voice updates, automatic models, weapon clips and locator trails. Check `link.ready()` first, then call `link.supports(ClientCapabilities.CAMERA)` or the relevant constant. Avoid whole-mask equality and keep extra bits out of this method.

| Feature | Constant | Bit value |
| --- | --- | --- |
| [Keys](key-sequences.md) | `KEYS` | 1 |
| [Scene presets](effects.md) | `SCENES` | 2 |
| [Remapping](key-sequences.md) | `REMAP` | 4 |
| [Entity models](living-models.md) | `ENTITY_MODEL` | 8 |
| [Item appearances](item-models.md) | `ITEM_MODELS` | 16 |
| [Walking navigation](navigation.md) | `NAVIGATION` | 32 |
| [Camera](camera.md) | `CAMERA` | 64 |
| [World motion and trails](trails.md) | `WORLD_MOTION` | 128 |
| [Events](events.md) | `EVENTS` | 256 |
| [World maps](map.md) | `WORLD_MAP` | 512 |
| [Voice](voice.md) | `VOICE` | 1024 |
| [Environment](environment.md) | `ENVIRONMENT` | 2048 |
| [Screen effects](screenfx.md) | `SCREEN_EFFECTS` | 4096 |
| [Animation layers](living-models.md) | `ANIMATION_LAYERS` | 8192 |
| [Block mesh replacement](item-models.md) | `BLOCK_REPLACEMENT` | 16384 |
| [Skies and post-processing](sky-render.md) | `SKY_RENDER` | 32768 |
| [Voice channels](voice.md) | `VOICE_GROUPS` | 65536 |
| [Image maps](image-map.md) | `IMAGE_MAP` | 131072 |
| [GUI health bars](health-bars.md) | `HEALTH_GUI` | 262144 |
| [Item components](item-matching-audit.md) | `ITEM_COMPONENTS` | 524288 |
| [Client nodes](client-nodes.md) | `CLIENT_NODES` | 1048576 |
| [Item expressions](item-matching-audit.md) | `ITEM_RULES` | 2097152 |
| [Entity expressions](entity-rules.md) | `ENTITY_RULES` | 4194304 |
| [Extended entity predicates](entity-rules.md) | `ENTITY_PREDICATES` | 8388608 |

### Input, subscriptions and voice lists

| Capability | Value | Behavior without negotiation |
| --- | --- | --- |
| `GUI_INPUTS` | 134217728 | A single one-line field works. Forms requiring multiple fields, multiline or `max-length` preserve the old session and prompt for an update |
| `KEY_SEQUENCES` | 268435456 | Skip mouse, combination and timed sequences. The server skips these binding IDs |
| `EVENT_UNLOAD` | 536870912 | Omit entire listeners requiring `unload-actions`. Ordinary listeners still arrive |
| `VOICE_GROUP_UPDATES` | 1073741824 | Receive only the initial list. The server continues checking join and membership permissions |

### Extra capabilities

Protocol 1 uses the 31 non-sign bits of `capabilities` in `client-report` and an optional integer `capabilities-extra`. Test these fields independently.

| Extra capability | Bit in extra field | Purpose |
| --- | --- | --- |
| `WORLD_GIF_FACING` | 1 | Fixed world GIF orientation |
| `BLOCK_ANIMATION` | 2 | Change or reset an existing block model clip. Also requires base `ITEM_MODELS` |
| `CUSTOM_BLOCK_MODELS` | 4 | Synchronize custom block models per chunk. Also requires `ITEM_MODELS` and for masks `BLOCK_REPLACEMENT` |
| `CUSTOM_BLOCK_SPEED` | 8 | Modified mining speed for registered stone, independent of item appearances, models or mesh replacement |
| `NAVIGATION_STYLES` | 16 | Navigation style catalog and command style ID. Also requires base `NAVIGATION` |
| `COSTUME_LAYERS` | 32 | [Named costume layers and bone colors](item-models.md). Also requires base `ITEM_MODELS` |
| `PLAYER_CONTROLLERS` | 64 | [Player emotes and remote flight state](living-models.md). Also requires base `ENTITY_MODEL` |
| `PLAYER_WEAPON_ACTIONS` | 128 | Visual player weapon charge, release and cancel events. Also requires `WEAPON_ANIMATIONS`, `ENTITY_MODEL`, `ITEM_COMPONENTS` and `ITEM_RULES` |

The server accepts only NBT `INT`. Missing, negative or mistyped extra values become 0. Unknown bits are ignored while known bits in a positive mask remain effective. Base negotiation failure clears extras. Missing extras preserve negotiated base features.

For fixed GIFs check readiness and `link.supports(ClientCapabilities.WORLD_MOTION)`, then `plugin.getEffects().supportsExtra(player, ClientCapabilities.WORLD_GIF_FACING)`. Both are required for receipt and playback. Extra queries require a positive mask with every bit supported. `ClientLink` retains the original four record components, constructor and accessors. `link.supports(...)` checks only the base field, where 1 means keys.

Extra flags belong to the current player session. Before readiness, after departure or with a stale player, `plugin.getEffects().extraCapabilities(player)` returns 0 and `supportsExtra` returns false. Both allow asynchronous snapshot reads. Recheck on the player's thread before acting. Server `/state` exposes `client-link.capabilities-extra`. Without a session `client-link` is empty.

### Navigation styles

All current extra bits total 255. A ready player supporting both navigation and styles receives a nonempty `navigations` in `effect-data/effects` when available. Style IDs index `COMPOUND` values. Limit this catalog to 128 entries and 64 KiB encoded independently.

| Field | NBT type | Meaning |
| --- | --- | --- |
| `arrow`, `ground-line` | BYTE | Both required, 0 or 1. Enable at least one |
| `pointing` | STRING | Required with arrows. `target` points to the destination, `turn` to a corner. Omit without arrows |
| `model` | STRING | Optional model preset from the same batch when arrows are enabled. Defaults to built-in |

The complete per-player `effect-data` including headers must fit the 1 MiB downstream cap. If adding the catalog would exceed it, send the original message and use default navigation for that session. The first overflow per batch logs a warning. Reduce presets or styles and reload.

Both sides support `navigate-style: guide ~8 ~ ~ 2`. On the player's thread call `plugin.getEffects().navigate(player, "~8 ~ ~ 2", "guide")`. True confirms dispatch. Unknown styles and invalid destinations preserve existing guidance. Stop via `navigate: stop` or the original two-argument API.

The command remains `navigate/effects` with string `revision` and original destination string `command`. Add string `style` only for a specified style with the catalog delivered this session. Older clients receive the original destination. Use server actions for backward compatibility. Older local actions recognize only `navigate`.

Clients resolve styles within the current session. Invalid explicit styles, missing catalogs or mismatched batches discard the instruction. World changes clear routes but keep catalogs. Asset refresh rereads arrows. Renegotiation or exit clears both.

### Block model animations

Clients without block animation support can receive ordinary block displays but skip clip changes.

The server sends `block-animation` to `effects` for one viewer with current `revision`, current world `dimension`, coordinates `x`, `y`, `z` and `clip`. Coordinates are NBT `INT` and the rest `STRING`. Empty `clip` resets the preset. Missing fields, wrong types or mismatched revision or world discard the message.

Only existing models at loaded client positions can change. Commands cannot create models, load chunks or change the world. Local and network actions share [coordinate handling](item-models.md).

### Custom block model snapshots

Only clients supporting automatic block models receive snapshots. Manual display and animation use separate checks. Display preserves vanilla blocks, collision and interaction.

Send `block-model-snapshot` to `effects` per viewer. Append string `revision` to `BlockModelSnapshot.data()`. Receivers verify revision before `BlockModelSnapshot.read(data, dimension)` checks dimension and contents. Any missing field, wrong type or invalid entry rejects the whole packet and preserves current displays.

| Field | NBT type | Meaning |
| --- | --- | --- |
| `dimension` | STRING | Current world dimension ID |
| `chunk-x`, `chunk-z` | INT | Chunk coordinates equal to absolute block coordinates shifted right 4 bits, including negative values |
| `sequence` | LONG | Positive sequence. Only newer values within the same session, dimension and chunk apply |
| `entries` | LIST | Full automatic model list of up to 128 compounds. An empty list clears the chunk's displays and retains the latest sequence |
| `x`, `y`, `z` | INT | Absolute position. Horizontal -30000000 to 29999999, Y -2032 to 2031. Check actual world height on both sides too |
| `instance-msb`, `instance-lsb` | LONG | High and low 64 bits of the instance UUID. Coordinates and instance UUIDs must each be unique per snapshot |
| `model` | STRING | Model ID of 1–128 UTF-16 units. No whitespace, controls, unpaired surrogates or reserved `restore` |
| `replace` | BYTE | 0 overlays, 1 masks the vanilla mesh |

Never split one chunk into independent snapshot updates. Later updates replace earlier ones. Enforce `MAX_ENTRIES` before sending. Do not truncate NBT. With a legal 32767-character dimension ID, 36-character session UUID and 128 maximum-length Chinese model IDs the complete message is 92949 bytes, below the default 1 MiB limit on 26.3 and Velocity.

### Mining by instance

Speed snapshots and digging messages target `effects` with the current `revision`. Older clients receive neither. Normal-speed stone follows vanilla handling.

- `block-speed-snapshot` uses the same dimension, chunk, positive sequence and entry structure as model snapshots. Each of up to 128 entries carries only absolute coordinates and the two LONG components of an instance UUID. An empty list withdraws speed registrations for that chunk while keeping models. Dimension IDs are limited to 32000 ASCII characters to leave room for upstream framing.
- `block-dig` carries dimension, coordinates, instance UUID, positive LONG `attempt`, nonnegative INT `step`, STRING `phase` and DOUBLE `progress`. Each new start allocates an increasing attempt number. The server decides steps and progress. Clients accept responses only for the current attempt.
- The client signals intent with step 0 `HOLD`. The server also requires a valid vanilla start from that player before sending `START`. `PROGRESS` reports sample step and progress. A held attack replies with `HOLD` at the received step. At full progress the server sends `READY`. If still aiming and holding, the client replies `FINISH` at that step. Early release sends `ABORT`. Server `END` closes the attempt. World state and vanilla events determine success.

The vanilla start and step 0 `HOLD` can arrive in either order within three player ticks by receipt time. Progress starts after pairing. After cancellation or denial the server may reject that coordinate for three ticks if a delayed start is possible. Repeated denial does not keep extending the window.

### Entity appearances, weapon animations and locator trails

Clients supporting replacement can receive `entity-model` with current revision, target UUID and [model command](living-models.md). Configuration changes and disconnects revoke dispatched appearances. This channel takes no client request to change another player's appearance.

`PLAYER_CONTROLLERS` uses this channel. `emote` takes one clip name up to 128 characters. Omitting it cancels the action. `flight` takes two independent `0` or `1` flags for active flight and permission to fly, in that order. The server requires both capabilities before sending either visual command.

These optional capabilities share protocol 1. Older clients retain existing features. Each session receives a complete available configuration in `effect-data`. Missing rule sets are empty.

| New capability | Also required | Data |
| --- | --- | --- |
| `ENTITY_MODELS_AUTO` (16777216) | `ENTITY_MODEL`, `ENTITY_RULES`, `ENTITY_PREDICATES` | `entity-models` and `model-entity-conditions` |
| `WEAPON_ANIMATIONS` (33554432) | `ENTITY_MODEL`, `ITEM_COMPONENTS`, `ITEM_RULES` | `weapon-animations`. Bone entries also require `ANIMATION_LAYERS` |
| `PLAYER_WEAPON_ACTIONS` (128) | `WEAPON_ANIMATIONS`, `ENTITY_MODEL`, `ITEM_COMPONENTS`, `ITEM_RULES` | `weapon-actions` and weapon phase events |
| `LOCATOR_TRAILS` (67108864) | `WORLD_MOTION` | Trail presets with `locator` in `presets` |

Automatic rules use `entity-models/` IDs as keys. Send only preset name `model`, integer `priority` and optional inline `entity-condition` and expression `rule`. The server shares entity conditions with health bars. `model-entity-conditions` includes only those referenced by enabled model rules. Automatic appearances are independent of health bar capability. Higher priority from 0 to 1024 wins, then ascending ID. Manual appearances win overall. Up to 128 enabled rules and referenced conditions together fit within 128 KiB.

Weapon animations reuse `item-condition` and `rule` from [item matching](item-matching-audit.md). Per model, send in descending priority with configuration order for ties. Each entry has a preset name, optional bone, hand `main`, `off` or `any` and `attack` or `use` clip names. Independent one-shot action rules use `strike`, `charge` and `release` in `weapon-actions`, with optional `strike-trail` and `projectile-trail` preset IDs. Combat bindings, combos and server actions remain server-controlled.

With `PLAYER_WEAPON_ACTIONS`, the server sends `weapon-action` to the `effects` channel for the owner and eligible tracking viewers. Each command carries the active `revision`, target player UUID, positive `sequence`, phase `charge`, `release` or `cancel`, hand `main` or `off`, and item registry ID. A release may include the actual server-created projectile UUID. Clients accept only newer commands for the active revision and target. Charge ends on release, cancellation or stale state. Cancellation reaches observers that received the matching charge action. These commands affect appearance only and do not request or decide shots or damage.

Locator trails reuse `play-effect`. Supply UUID field `target` to attach to another entity. Without locator support the server filters these presets and rejects playback. Ordinary trails use the existing capability.

### Item and block appearances

After `ITEM_MODELS` (16) the server selects [appearance rules](item-models.md) by negotiated features. With both `ITEM_COMPONENTS` (524288) and `ITEM_RULES` (2097152), `effect-data.item-model-rules` carries enabled rules in configuration order. Each view picks its first match. Ordinary IDs identify entries and `this` means the local inline condition.

Other item-model clients receive compatible legacy material mappings and manual costumes through `effect-data.item-models`. Legacy mappings requiring newer material tests are filtered. Missing component support also filters component and plain-text checks, including negated and indirect references.

`costume` sends revision, target and command. The server validates ID and equipment slot against that connection's delivered list. `block-model` needs only revision and a command with three integer coordinates. Both are one-way visual controls preserving equipment and world data. Clients without item model support receive neither rules nor commands.

With `BLOCK_REPLACEMENT` (16384) and `ITEM_MODELS`, `block-model` also accepts `<preset> <x> <y> <z> replace` to hide the vanilla mesh for that viewer session. Four-part overlays and restore commands remain available. Omit replace on restore.

### Maps, health bars and nodes

- `WORLD_MAP` enables map delivery. With `IMAGE_MAP`, `effect-data` and `map-data` may include a resource ID, scale and offsets. Images use existing resource transfer. `map-align` handles both opening and submission. `map-align-result` returns the outcome. The server rechecks permissions, player, world, session and configuration file before saving, then synchronizes coordinates through `map-image`. See [image maps](image-map.md).
- With `HEALTH_GUI`, `effect-data.health-bars` supplies [overhead and boss bars](health-bars.md). Synchronized health updates ordinary GUI variables locally. Servers reject client-reported health.
- Legacy bars receive only rules losslessly reducible to unions of names or types. They receive no named conditions.
- `ENTITY_RULES` allows inline `entity-condition`, string `rule`, `names`, `entity-types` and `min` or `max` health limits.
- Additional `ENTITY_PREDICATES` allows `name`, `entity-type`, `category`, `ignore-color` and extended numeric expressions.
- Any incompatible inline or referenced condition skips the entire bar rule, including negated or short-circuited branches. `effect-data.entity-conditions` contains only names referenced by delivered rules.
- With `CLIENT_NODES`, `effect-data.client-nodes` sends enabled [client nodes](client-nodes.md) only. Reload and transfer replace the whole set. Server `papi/` and `server-nodes/` remain private.

### `voice`

Joining requires negotiated `VOICE` (1024) and enabled server voice. With `VOICE_GROUPS` (65536), `effect-data.voice-groups` includes only visible IDs. [Player conditions](server-configuration.md#player-conditions) and capacities remain on the server. Conditions run on the player's thread at join and every joined tick. Clients without channel support use nearby mode.

With `VOICE_GROUP_UPDATES` (1073741824) recheck the list every 20 player ticks. Changes alone send `voice-groups` with the current `revision` and a complete `voice-groups` compound mapping visible IDs to true. An empty compound clears optional choices. Clients keep valid selections by ID and ignore stale sessions. Losing a channel releases consent. Restoring it never rejoins automatically. Older clients still face server-side revocation checks every tick.

Voice `guiId` is the negotiation revision. The body contains a type byte, two big-endian 64-bit integers for membership and increasing sequence, then optional content. Types 1–6 represent nearby join, leave, mute, unmute, audio and server acknowledgement. Type 7 appends a 1–32 byte ASCII channel ID after the 17-byte header. Type 8 is a header-only rejection or revocation. Each join uses a new sequence as membership ID. Leave before switching. All audio frames remain 1600 bytes of PCM with no target-channel field. See [voice consent and channels](voice.md).

### `open`

Opening or replacing a GUI splits a compact public static definition from dynamic data read from the player's instance on each open. Screens, HUDs and world projections share this cache.

```text
{ id, session, definition-hash, definition?, variables?, slots?, overlay? }
```

At join and reload `interface-data` includes `definition-hashes`. The client confirms only hashes verified in memory or read and checked from `neige-engine/gui-cache/<SHA-256>.nbt`. Until `gui-cached` arrives, the open packet includes definition bytes. Cache hits need only the hash and dynamic portion. Changes use a new hash. Corrupt files receive no acknowledgement. Variables, slots, projection positions and instance IDs stay out of disk cache. Vanilla interface overrides and tooltip mappings use separate messages.

The client merges both portions into `client.gui.GuiScreen` and compiles each `client-actions` list. The server converts component Maps to arrays in drawing order and excludes server actions. Canvas `relative-parts` and scroll `scrollable-parts` expand to arrays. `parent` and component IDs containing `$` preserve hierarchy.

Every screen, HUD and world projection opens with an instance `session`. Actions and post echo it. The server checks player, GUI or projection ID and instance. Clients missing instance IDs require an update. Reopening an ID prevents delayed work from reaching the new instance. Unanswered post requests expire after 30 seconds and release their state.

Components without `refresh` inherit the screen policy. Explicit `refresh: frame` sends an empty `refresh` compound overriding a slower parent policy.

### `update`

Updates carry instance ID, sequence, variables and an optional slot snapshot.

```text
{
  "session": "...",
  "update-sequence": 1,
  "status": "clicked",
  "clicks": "1"
}
```

The client replaces variables and reevaluates labels, button text and initial text field expressions.

### `close`

Close a specific GUI with this payload.

```text
{ "session": "..." }
```

The current Screen must have the same GUI ID and, when supplied, the same session. Older sessionless close packets use compatibility handling.

### `tooltip-data`

Server tooltips arrive on join and reload. New rules in `item-rules` use configuration order with entry IDs mapping to compact `GuiData`, inline `item-condition` and expression `rule`. Named conditions come from `conditions` and `component-conditions`. This message can precede negotiation. Older clients ignore the entire `item-rules` section to avoid treating IDs as materials.

Legacy configurations keep `mappings` and `component-mappings`. Older clients may try multiple names for one material, causing unintended negated matches. Mappings requiring one uppercase material name use `material-mappings` for compatible clients only.

The client compiles new rules on receipt and chooses the first match during the loader's `RenderTooltipEvent.Pre`. A hover shares one stack view, lazily reading names, lore and components. Only after all new rules fail does it try legacy material mappings and the old `*` fallback. Matches cancel the vanilla tooltip and render with GUI components and Evaluator. Misses preserve vanilla. This message includes neither YAML comments nor server actions and establishes no screen session or click protocol.

### `interface-data`

At join and reload the server sends vanilla override mappings as compact `GuiData` with `target` and `refresh`. For `esc`, `inventory`, `chest` and `screen` the client replaces the target through `ScreenEvent.Opening`. `tab` overrides the player list in a NeoForge GUI layer. The original screen grants no server privileges. Clients keep a read-only snapshot for Node queries.

`chat`, `furnace`, `death` and `loading` retain the vanilla Screen and append decorations after drawing. `hotbar` appends content after its layer. Component values may include `layout`, `fill`, `hover-fill` and `checked-fill`. Shared templates expand on the server only.

With [`target.replace`](native-gui.md) the wire types become `replace-chat`, `replace-furnace`, `replace-death`, `replace-loading` and `replace-hotbar`. Older clients ignore these unknown targets while other mappings continue. New clients decode original type and replacement flag. Native furnaces reuse container messages and the respawn button uses the vanilla callback. Neither requires a new engine action packet.

### Client acknowledgements

After `open`, `hud-open`, `world-open`, `close` or `overlay-close`, clients send `kind=ack` via `neigeengine:action` with only the original type and sanitized session correlation. This stops bounded retries. Missing acknowledgement allows a limited number of attempts. Compare `payload-ack:*` events and `neige-network.actions` to distinguish unsent messages, disconnections and sent packets that never reached a client handler.

### `resource-manifest` / `resource-data`

Media players pause frame retrieval during pack refresh. After success the next draw releases old decoding tasks and dynamic textures, then reopens media from the new pack. Even same-path edits reload without closing the GUI.

Synchronization uses `neigeengine:main`. The server sends per-file SHA-256 and an optional pack hash. The client retains the pack digest, verifies files individually and sends `resource-request` only for missing or mismatched files. Data travels in 256 KiB chunks. After whole-file verification the client writes atomically to persistent storage and exposes `assets/neigeengine/` as a `neigeengine:` resource pack for GUI and media. `resource-limit` means automatic requests hit the server window. Direct API sends are exempt. Install `proxy-plugin` on Velocity to register both channels. Unknown messages may otherwise use delayed generic forwarding and time out in consecutive GUI flows.

## 4. Client to server

Client messages use `kind=action` with an NBT compound in `data`.

```text
{
  "session": "...",
  "component": "action-button",
  "action": "click",
  "value": ""
}
```

A text field change uses this form.

```text
{
  "session": "...",
  "component": "input",
  "action": "change",
  "value": "Text entered by the player"
}
```

The server validates requests in order.

1. Check that the player has a GUI session.
2. Match GUI ID against the current session.
3. Require a nonempty `session` matching the current instance.
4. Read `component`, `action` and `value`.
5. Handle `close` by closing the session.
6. For a `slot` with `slot-interaction=true`, resolve the mapping again from server settings and process the interaction. The received `identifier` serves compatibility and diagnostics only.
7. Resolve the component and compiled action.
8. Execute through NeigeItems.

Unknown GUIs, components and actions are ignored. Clients cannot execute server commands directly.

### `post` requests and responses

Client actions and Nashorn call server handlers via `post(channel, input)`. A `kind=post` request on `neigeengine:action` includes unique `request-id`, `gui-id`, `session`, channel name and an `input` compound.

```javascript
post("test_channel", { name: "test" }).then(function (output) {
    print(output.result)
})
```

The current GUI YAML defines named handlers under `post` (legacy `handlers` also works). A NeigeItems ActionContext supplies `input` and `output` Maps and the GUI instance. Successful conditions run `actions`, otherwise `deny`. After the chain completes, `kind=post-response` resolves the client Future. Populate the return Map using `set-output`, `set-output-int`, `set-output-long` and `set-output-double`. Use `<input::key>` and `<output::key>` in action text.

```yaml
# Post handlers for this GUI.
post:
  # Channel called by the client.
  test_channel:
    # Check input.
    condition: 'input.name == "test"'
    # Success branch.
    actions:
      - 'set-output: result 1'
    # Denial branch.
    deny:
      - 'set-output: result 2'
```

## 5. Client action execution

Clicks on buttons, checkboxes, items, slots or other components with client actions, plus typing, scrolling and hovering, run the local chain before sending `neigeengine:action`. A `false` result stops the local chain without changing server permission checks. Checkbox state and scrolling offsets also update locally first.

The local ActionManager schedules actions. GUI operations run on the client thread. Both mods load `neigeengine-runtime/relocated-nashorn.jar` (the Nashorn 15.11.10 fork) in a separate class loader. Exposed context includes `client`, GUI ID, component ID, action name, input and a local variable snapshot. It has no Bukkit, Player, server action manager or server commands.

Client diagnostics expose `client-variables`, `hidden-components` and `client-events` for automation. Local state alone cannot establish server acceptance.

## 6. Rendering and input boundaries

- Screens draw centered.
- `texture` loads a client asset from `path` and falls back to a color block for missing assets or unsupported network and Base64 paths.
- `color` supports solids and gradients. `frame` cycles `frames` at `hz`. `gif` decodes and caches frames from pack assets. The client resource pack supplies binary assets.
- `label` and `button` resolve `<key>` and `<var::key>` through Evaluator and Node. `${key}` stays literal.
- A `slot` without `identifier` draws an item from the client registry without inventory access.
- A mapped `slot` displays the server `slots` snapshot and supports left, right and Shift clicks. The client never directly changes inventories or persistent slots.
- `item` draws registry items for display only.
- `checkbox` supports local state and mutually exclusive groups. Server permissions still apply.
- `canvas` and `scroll` nest with relative coordinates. Scroll children clip to the viewport. Server numeric types `0`–`11` normalize to strings on the wire.
- `entity` previews the local player, visible players or client-created vanilla entities. `display-name`, orientation, scale and mouse tracking are local display properties.
- `label.image-replacements` uses NeigeItems-style multi-string matching, preferring longer non-overlapping matches. Images come from client resources only.
- `refresh` controls Evaluator cache invalidation while drawing continues every frame. Components can set `never`, `tick`, `tick-cooldown`, `frame` or `frame-cooldown` or inherit GUI policy. `update` always invalidates the current cache.
- `sync`, `async` and `delay` change subsequent scheduling. `eval` returns `CompletableFuture<ActionResult>` and chains advance in Future completion order. `client-translate`, `client-scale`, `client-rotate`, `client-alpha` and `client-reset-transform` affect local presentation only.
- `button` maps left clicks to `click` and other mouse buttons to `right`.
- Slot clicks include `slot-interaction`, `identifier` and `shift`. The player or region thread resolves the slot again and sends an `update` with `slots` on success.
- Dragging uses `action=drag`, `drag-button` and string list `components`. The server accepts only declared, interactive, resolvable mapped slots in the current GUI. Left drag distributes cursor items evenly and right drag places one per slot.
- Number swaps use `action=number-key` with `hotbar-slot` 0–8. The server resolves and swaps mapped and hotbar slots independently of the submitted identifier.
- [Input components](gui-inputs.md) have independent editing state. `change` carries the target ID. Forms can submit selected fields in one `post`.
- [GUI variables](gui-sync.md) coalesce per tick. Flush the current instance before clicks and post. Unconfirmed open packets retry with the latest session state.
- Screen closure sends `close` with an empty component ID.
- Matching tooltips use vanilla anchors adjusted to screen bounds. The client injects `tooltip-*` and `tipX/tipY/tipW/tipH` variables.
- `gameDirectory/neige-engine/resources` persists after exit. Put local development files under `gameDirectory/neige-engine/dev-resources`. `/neigeengine resources refresh` imports them into `neigeengine:` and requests the manifest again. Server rate windows apply to automatic requests and exclude direct API delivery.

`agentTestStateJson`, `agentTestClick`, `agentTestToggle`, `agentTestScroll`, `agentTestType` and `agentTestClose` are reserved for automation. Use public APIs in add-ons.

## 7. Extending the protocol

When adding messages, coordinate the following steps.

1. Define server semantics and state transitions.
2. Implement client payload handling.
3. Keep ignoring unknown kinds so new messages remain safe for older clients.
4. Treat submitted data as intent. Resolve permissions and final gameplay objects on the server.
5. Update `common.gui` data models, `GuiPacket`, `GuiPayload`/`GuiActionPayload`, YAML documentation and integration tests together when fields change.

The envelope has no independent protocol version field. Negotiate future formats explicitly in the envelope or payload. Avoid inferring support from JAR filenames. The `particle` and `map` GUI component types retain configuration without drawing.
