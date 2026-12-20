---
pagination_label: "Server configuration and control API"
---

# Server configuration and control API

## 1. Plugin identity

NeigeItems provides actions, conditions, Nashorn and thread flags. MySQLSaferModified persists player slots. Both are required. The entry point is `pers.neige.engine.NeigeEnginePlugin`. PlaceholderAPI, Citizens and MythicMobs are optional. Choose packages in [Getting started](getting-started.md).

### bStats

Since 1.0.3, Paper and Folia 26.3 and Paper 1.20.1 use NeigeItems' bStats library for project `36170`. Each backend registers once at enable time. Configuration reloads leave registration alone. The mod and Velocity do not register.

When enabled, bStats periodically sends a random server identifier, player count, online mode, server name and version, engine version, Java version, OS information and core count. No custom charts, player names, player UUIDs, item data or chat are sent by NeigeEngine.

To opt out set `enabled: false` in the backend's `plugins/bStats/config.yml` and restart. This setting affects all plugins sharing that file. Preserve the other fields and keep this setting out of the engine's `config.yml`. A statistics startup failure leaves the engine available.

## 2. Directory layout

```text
plugins/NeigeEngine.jar
plugins/NeigeEngine/
├── config.yml
├── component-templates/       # Shared components
├── cameras/                   # Cameras and paths
├── models/                    # Skeletal models and animations
├── particles/                 # Bedrock particles
├── sounds/                    # Spatial audio
├── sprites/                   # World sprites and frame sequences
├── trails/                    # Entity trails
├── shockwaves/                # Block shockwaves
├── gifs/                      # Animated images
├── environments/              # Weather, time, fog and skybox
├── screen-effects/            # Tint, blur and post-processing
├── effect-extensions/         # Optional custom client factories, create manually
├── item-models/               # Item, armor and block visuals
├── custom-blocks/             # Stone placement, models, tools, speed and conditions
├── keys/                      # Key bindings
├── tooltips/                  # Tooltip selection
├── events/                    # Client event actions
├── client-nodes/              # Client text and action nodes
├── server-nodes/              # Shared server and NeigeItems nodes
├── papi/                      # Optional PlaceholderAPI variables
├── schedulers/                # Timers, calendar jobs and region clocks
├── navigations/               # Directional arrows and ground lines
├── maps/                      # Terrain, images, markers and health bars
├── entity-conditions/         # Shared conditions for health bars and models
├── entity-models/             # Model selection by entity and priority
├── weapon-animations/         # Held-item animations and bone layers
├── health-bars/               # Mob overhead bars and boss HUDs
├── weapons/                   # Item and input combos
├── regions/                   # Entry and exit by world, boundary and priority
├── voice-groups/              # Opt-in voice channels with access and size limits
├── engine-port.txt            # Test API port when enabled
├── version.txt                # Last completed version check
├── 迁移指导20261219_1/        # Created only for pending migrations
│   ├── README.md              # Agent entry point
│   └── <version>.md            # Guides for versions crossed
├── resources/
│   ├── assets/neigeengine/   # Textures, GIFs and MP4s
│   └── ...                   # Other public files to synchronize
├── item-conditions/           # Named item conditions
│   └── <conditions>.yml
└── gui/
    ├── agent-test.yml
    ├── input-form.yml         # Example installed on first directory creation
    ├── item-tooltip.yml
    └── <your-gui>.yml
```

Put images in [resources/](resources.md) and definitions in the [appropriate effect folders](effects.md). The engine manages version and [migration files](upgrades.md).

### Player conditions

`condition` accepts a NeigeItems JavaScript condition string. Examples include `"perm('example.member')"` and `"player.getLevel() >= 10 && !player.isSneaking()"`. Quote the expression, even `"true"` and `"false"`.

Startup loads NeigeItems' `JavaScriptLib/lib.js` for helpers such as `perm()`, followed by the engine's own library. Conditions compile during configuration loading and read `player` on the owning thread. Keep them cheap and free of side effects.

| Directory | Variables | Checked |
| --- | --- | --- |
| [voice-groups](voice.md) | `voiceGroupId` | Channel list delivery, dynamic list every 20 player ticks, join and every tick after joining |
| [maps](map.md) | `mapId` | Initial selection, every 20 ticks and during alignment |
| [environments](environment.md), [screen-effects](screenfx.md) | `effectId` | Configuration sync and server playback |
| [weapons](weapons.md) | `weaponId`, `weaponStep`, `weaponInput`, `weaponHand` | First and subsequent steps |
| [custom-blocks](custom-blocks.md) | `blockId` | After placement-item matching, mining start and completion. [Modified speed](custom-blocks.md#mining-speed) rechecks tool and player each tick. Creative mode checks at completion only. |

Block `place.condition` and `break.condition` are optional. Neither accepts `permission`. Use [model and replace](custom-blocks.md#automatic-models) for registered stone visuals.

Named channels require an explicit access condition. Elsewhere conditions are optional. Where available, `permission` checks `perm('node')`. Both checks must pass if specified. Move permission checks into the expression before removing `permission`. Maps and weapons permit `permission: ""` for unrestricted access.

Invalid types, blank conditions, `null`, bare `condition:` and compilation errors reject a reload. Remove optional fields to disable them. Runtime errors and unsuccessful results deny access. Conditions stay on the server. They cannot replace voice consent, map alignment permission or capability checks.

Optional key `condition`, region `enter-condition` and `leave-condition`, [region task conditions](dynamic-access.md) (`tasks.<id>.condition`) and GUI `post.<channel>.condition` (alias `handlers.<channel>.condition`) also require nonblank, compilable script strings. Unquoted booleans are invalid. Region conditions affect actions only. Membership and timing continue.

### Split configuration by feature

Category directories sit alongside `item-conditions/` and normally start with an `example.yml`. Create `effect-extensions/` only for third-party factories. Put dungeon keys in `keys/dungeon/boss.yml` and models in `models/dungeon/boss.yaml`. Each file can define multiple top-level IDs independent of its name.

- Startup and `/neigeengine reload` recursively read `.yml` and `.yaml` sorted by relative path. `gui/` reads only direct children. An empty folder disables that category. Remove dependent references too. For example `gui/layout-test.yml` uses `neige-choice`.
- IDs must be unique within a tree. File order cannot override them. GUI-local templates take precedence over shared ones and may repeat across screens. Enabled key chords must be unique. Only legacy material mappings normalize `STONE` and `minecraft:stone` as the same tooltip key.
- Validation covers all categories and screens together. Broken YAML or duplicate IDs retain the previously loaded definitions. Fix the reported file and reload.
- [Events](events.md), [client nodes](client-nodes.md) and [maps](map.md) read directories exclusively. Old root files remain untouched.
- Only `component-templates`, `keys`, `tooltips` and `item-models` import old root files. When the directory is absent the original is copied unchanged to `legacy.yml`. An existing directory suppresses imports and defaults. Edit the files inside it after migration.

### `config.yml`

See the [annotated file](../../../../../server-plugin/src/main/resources/config.yml). These are fresh-install defaults.

| Key | Default | Behavior |
| --- | --- | --- |
| `control-port` | `-1` | Negative disables the test API. Bind only to `127.0.0.1`. Positive selects a port. Zero uses the game port plus 1100, minimum 1024. Restart after changes. |
| `prefix` | `neigeengine` | MySQLSaferModified table prefix. Check [existing slots](storage.md) before switching tables. |
| `client.minimum-version` | `"1.0.0"` | Minimum three-part mod version, checked separately from Minecraft. |
| `client.minimum-resource-version` | `0` | Minimum resource version. Zero disables this check. |
| `client.key-profile` | `default` | Use the same binding profile across proxy backends. Allow 1–64 ASCII letters, digits, underscores or hyphens. |
| `resources.auto-sync` | `true` | Send manifests and fetch by digest. Explicit pushes still work when disabled. |
| `resources.auto-window-ms` | `60000` | Per-player automatic request window in milliseconds. |
| `resources.auto-max-bytes` | `8388608` | Maximum automatic bytes per window. See [transfer limits](resources.md). |
| `voice.enabled` | `false` | Allow [voice](voice.md) requests. Listening and speaking each require player consent. |
| `voice.nearby-distance` | `32` | Nearby radius, 1–128 blocks. |
| `voice.max-receivers` | `8` | Recipients per speaker per frame, 1–16. |

When the test API starts it writes a decimal port to `engine-port.txt`.

### GUI loading

Each top-level `.yml` or `.yaml` under `gui/` defines one screen. Use `id` or the filename without its extension. A duplicate, parse error or invalid template aborts the batch. Reload retains previous definitions. On first startup there may be no screens even though the plugin enabled.

Check indentation, template references and duplicate IDs. Run `/neigeengine reload`, confirm success and reopen. A reachable `/health` alone cannot verify loaded configuration.

### Update related files together

Back up `item-conditions/` and `tooltips/` outside the loading tree. Files such as `example-old.yml` still load inside it. Edit both references and reload once. Check a matching item and a nonmatch. On failure fix the first error or restore both and reload.

`config.yml` is reread before directory compilation. Retaining old definitions in memory never restores files on disk.

### `item-conditions/` and `tooltips/`

Named conditions support `material`, `name`, `lore`, `index-lore`, `whole-lore`, `nbt`, `components`, `damage` and `amount`. Combine strings with `any/all/not`. Use uppercase Bukkit materials such as `DIAMOND`.

Tooltip files may contain many arbitrary IDs. [Item rules](item-matching-audit.md#configuration) control selection. Provide a full inline `item-condition`, a `rule` referencing named conditions or both. When both exist, `rule` controls the result and `this` denotes the inline match.

Subdirectories are included. Dots in `ore.rare` and `ore.common` are literal. Duplicates, empty condition keys, null values and malformed YAML reject refresh. Disabled weapons and models can defer item condition validation until enabled.

Update tooltip, model and weapon references before removing a named condition. Keep empty directories to suppress defaults. If existing conditions lack `diamond`, `rare-tag` or `stone-custom`, a newly created `tooltips/` stays empty unless importing a legacy `tooltips.yml`. For a byte-identical bundled `tooltips/example.yml`, only examples with missing dependencies are skipped with a warning. Edited files must resolve every reference.

Dots in `nbt` and `components` keys are literal in named and inline rules. Nest weapon steps structurally and keep dots in step IDs. Use decimal NBT values without SNBT suffixes like `b`, `L` and `f`. Use `equals` for long integer IDs because ordering uses doubles.

```yaml
# Choose a gem tooltip by count.
stacked-gems:
  # GUI ID.
  gui: item-tooltip
  # Local condition.
  item-condition:
    # At least two items.
    amount: ">=: 2"
  # Also require the named diamond condition.
  rule: "this && diamond"
```

On join and reload the plugin sends compact screens and conditions. The client picks the first match in file path and entry order, skipping missing GUIs. Update older mods with the plugin.

Legacy `mappings` or `itemID: GUI-ID` strings remain available after modern rules. Try a material match, then `*`, then vanilla. Missing namespaces default to `minecraft:`. When porting old material-keyed objects, specify the material explicitly in the inline condition.

## 3. Bukkit commands

```text
/neigeengine open [gui-id]
/neigeengine reload
/neigeengine resources reload
/neigeengine map align <map-id>
```

- `/neigeengine` aliases `/neigeengine reload`. It validates GUIs, items, scenes, timers, regions and variables as a batch.
- `/neigeengine resources reload` refreshes resources only. Use a full reload after YAML changes.
- `/neigeengine open <gui-id>` opens a screen for the caller. The default ID is `agent-test`.
- `/neigeengine map align <map-id>` opens [map alignment](image-map.md#align-in-game). Requires `neigeengine.map.align` (OP by default) and map visibility.

The console can reload. Opening screens and aligning maps require a player. Restrict reload and arbitrary open commands externally before granting access. These two commands lack individual built-in permission nodes.

### Client commands

| Command | Purpose |
| --- | --- |
| `/neigeengine keys` or `/neigeengine keys open` | List bindings or open [remapping](key-sequences.md). If empty, check handshake and enabled entries. |
| `/neigeengine keys bind <ID> <key>` or `/neigeengine keys reset <ID>` | Change or reset an editable key. Try `/neigeengine keys bind crystal-preview v`. |
| `/neigeengine camera export <name>` or `/neigeengine camera load <name>` | Save or read a local [camera draft](camera-drafts.md). |
| `/neigeengine resources refresh` | [Refresh locally](resources.md). Changed server files still need a backend reload. |

## 4. Local HTTP API

Disabled by default. This unauthenticated API listens only on `127.0.0.1` for isolated local development and automation. Other local processes can call it. Never proxy it to the internet or target production players.

### `GET /health`

Check startup.

```json
{"ok":true,"service":"NeigeEngine","port":26668}
```

### `GET /state`

Check `ready`, `mysql-safer-started` and `player-online`, then `client-link.status`, both versions, `capabilities` and `capabilities-extra`. Before connection `client-link` can be empty. Inspect `voice`, `overlays`, `tooltips`, `interfaces` and `resources` for their respective subsystems. This excerpt focuses on menus.

```json
{
  "ready": true,
  "engine-version": "1.0.0",
  "server-port": 25568,
  "player-online": true,
  "gui": {
    "active": true,
    "player": "AgentTest",
    "gui": "agent-test",
    "variables": {"status": "opened"},
    "loaded": ["agent-test"]
  }
}
```

`/state` targets the test player `AgentTest` only.

### `GET /events`

Read recent engine events.

```json
{"events":["engine-ready","gui-reload:1","gui-open:AgentTest:agent-test"]}
```

The diagnostic queue retains up to 2,048 entries without durable storage.

### `POST /events/clear`

Clear events with an empty body.

```text
POST /events/clear
```

### `POST /fixture`

Run a server-side test operation.

```json
{"operation":"open","player":"AgentTest","gui":"agent-test"}
```

Pass a flat object of strings. Quote numbers and booleans too. Every operation except `reload` accepts an online `player`, defaulting to `AgentTest`. Calls run on the player or global scheduler with a ten-second wait limit.

| Operation | Additional arguments | Result |
| --- | --- | --- |
| `open` / `close` | Optional `gui` on open, default `agent-test` | Check `gui.active` and session ID |
| `open-chest` | None | Vanilla 27-slot container with two diamonds at index 0 |
| `set-variable` | `key`, `value` | Update and send a window variable |
| `reload` | None | Reload configuration and resources. Check `result` and events |
| `client-policy` | `mode` of `old-mod` or `old-pack` | Temporarily raise minimum version to test rejection |
| `resource-policy` | `mode` of `limited` or `manual` | Set a one-byte limit or disable automatic sync and resend manifest |
| `resource-push` | `path` | Push a file. Verify client cache and digest |
| `open-hud` / `open-world` | `gui`, `overlay-id` and optional placement | Defaults to `overlay-test` and `hud-test` or `world-test` |
| `set-overlay-variable` | `overlay-id`, `key`, `value` | Change an overlay variable |
| `close-overlay` | `overlay-id` | Close one instance while preserving others |
| `set-slot` / `clear-slot` | `container`, `slot`, plus `item` and `amount` when setting | Change a numbered container slot |
| `set-player-slot` | `slot`, `item`, `amount` | Edit test player inventory directly |
| `slot-state` | `container` | Parse `result` again as JSON for a snapshot |
| `match-item-condition` | At least one of `id`, `rule` | Match main hand against both if both supplied |

For world panels specify `entity-id` or `world-x`, `world-y`, `world-z`. Without coordinates, position horizontally along the view by `distance` (default 3), at feet plus 1.5. See [overlay settings](overlays.md) for binding, offsets, orientation, scale, occlusion and lifetime. Policy tests affect the whole backend in memory. Restore with `reload`.

With a diamond in the main hand, test the default condition.

```json
{"operation":"match-item-condition","id":"diamond"}
```

```json
{"ok":true,"operation":"match-item-condition","result":"true"}
```

`ok` indicates execution success. A nonmatch can return HTTP 200 with the string `"false"` in `result`. Parse its value explicitly. Unknown operations, offline players and execution errors return HTTP 500.

## 5. GUI session lifecycle

1. `open` resolves the compiled `GuiDefinition` by ID.
2. Replace any previous session for that player.
3. Create a `GuiSession`, copy initial variables and send `open`.
4. Validate client actions against session, GUI ID and component ID before compiling and running the configured action.
5. `close` runs close actions, removes the session and sends `close`.
6. Disconnect removes the server session.

Reload updates definitions and action caches. Reopen an existing screen to apply changes, or explicitly refresh variables in your code.
