# GUI configuration reference

The server defines screens in YAML and sends descriptions and state. The client handles rendering. Keep gameplay decisions on the server. Try [your first menu](first-menu.md) for a walkthrough with screenshots.

## 1. Minimal GUI

```yaml
# Unique GUI ID.
id: welcome
# Title.
title: "欢迎"
# Width in GUI pixels.
width: 320
# Height in GUI pixels.
height: 180
# ARGB background.
background-color: -1440534528
# Initial variables.
variables:
  # Use <status> in the label.
  status: "ready"
# Lifecycle actions in NeigeItems order.
actions:
  # After opening.
  open:
    - "tell: &a界面已打开"
  # On close.
  close:
    - "tell: &7界面已关闭"
# Optional vanilla override sent at join and reload.
# target:
#   # Choose tab, esc, inventory, chest or screen.
#   type: inventory
#   # Match title, simple class or menu class for chest and screen.
#   match: ""
#   # Use contains, exact or regex.
#   match-mode: contains
#   # Higher priority wins.
#   priority: 0
# Optional evaluator invalidation policy. Drawing still runs every frame.
# refresh:
#   # never waits for updates or invalidation. tick and frame refresh each tick or frame.
#   # Use tick-cooldown or frame-cooldown for periodic evaluation.
#   mode: frame
#   # Ticks between evaluations.
#   tick-cooldown: 1
#   # Frames between evaluations.
#   frame-cooldown: 1
# Component map keyed by ID.
components:
  background:
    # Solid rectangle.
    type: texture
    # X from top left.
    x: 0
    # Y from top left.
    y: 0
    # Width.
    width: 320
    # Height.
    height: 180
    # ARGB color.
    color: -1440534528
  message:
    # Text label.
    type: label
    # X position.
    x: 16
    # Y position.
    y: 18
    # Lookup in context or global.
    text: "状态：<status>"
    # Text color with opaque alpha added.
    color: 16777215
```

Save it here. The filename provides a default if `id` is missing.

```text
plugins/NeigeEngine/gui/welcome.yml
```

## 2. Item tooltips

Define [item rules](item-matching-audit.md#configuration) in `tooltips/`. Top-level keys identify entries. Hovering selects the first match by file path and entry order.

```yaml
# Shared gem tooltip.
gems:
  # Use gui/item-tooltip.yml.
  gui: item-tooltip
  # Named condition accepts diamonds and emeralds.
  rule: diamond
```

Tooltips reuse the component tree and fields relative to their top left. The client starts at the vanilla anchor, flips left or up near edges and fits oversized panels inside four-pixel margins. Tooltips create no Screen session and accept no server clicks.

Hover supplies `tooltip-item`, `tooltip-count`, `tooltip-name`, `tooltip-x`, `tooltip-y`, `tooltip-width`, `tooltip-height`, `screen-width`, `screen-height` and aliases `tipX`, `tipY`, `tipW`, `tipH`. Client nodes, evaluators and media work here. Keep permissions, currency, inventory and persistence on the server.

## 3. Top-level fields

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `id` | String | Filename | Screen ID. Prefer an explicit value |
| `title` | String Evaluator | `id` | Title bar text |
| `title-font` | String Evaluator | `minecraft:default` | Title font only |
| `width` | Integer Evaluator | `320` | Panel width |
| `height` | Integer Evaluator | `180` | Panel height |
| `background-color` | Integer Evaluator | `0xCC202020` | Background ARGB integer |
| `backdrop` | Boolean | `true` | Set to `false` to skip the vanilla backdrop. A Java surface can still veto it. Panel fill has its own `background-color` |
| `close-key` | Keyboard key | Empty | Additional close key such as `key.keyboard.e` for ordinary GUIs. Focus, drags and built-in key handling take precedence |
| `variables` | String Map | Empty Map | Initial session values |
| `actions.open` | Action or list | None | Run after opening |
| `actions.close` | Action or list | None | Run on close. Alias `close-actions` |
| `components` | Map | Empty Map | Component definitions keyed by ID |
| `target` | Map/String | None | Replace tab, esc, inventory, chest or screen. Chat, furnace, death, loading and hotbar default to decoration |
| `target.replace` | Boolean | `false` | Enable [custom drawing and interaction](native-gui.md) for the five decorations with required components |
| `refresh` | Map/String | `frame` | Evaluation policy. Use `never`, `tick`, `frame`, `tick-cooldown` or `frame-cooldown` |

`actions.open` and `actions.close` accept a string or a list in NeigeItems order. Flat aliases are `open-actions` and `close-actions`.

## 4. Components

### Local templates

Put shared template IDs in `component-templates/`. Local entries take precedence. See [shared button](../../../../../server-plugin/src/main/resources/component-templates/example.yml) and [full screen](../../../../../server-plugin/src/main/resources/gui/layout-test.yml).

Define `root` and optional `props` under each local ID in top-level `component-templates`. Reference with `template` under `components` or a child. Expansion precedes action compilation and packet preparation. Instances have separate IDs, children, bindings and actions.

```yaml
# Local template library.
component-templates:
  # Reusable heading.
  heading:
    # Default properties.
    props:
      # Default caption.
      title: "任务"
    # Root after expansion.
    root:
      # Text component.
      type: label
      # Bind caption to property.
      text: "<prop::title>"
      # White text.
      color: 16777215
# Instances.
components:
  # Left uses defaults.
  left-title:
    # Reference template.
    template: heading
    # Left X.
    x: 12
  # Custom right heading.
  right-title:
    # Same template.
    template: heading
    # Right X.
    x: 164
    # Instance properties.
    props:
      # Override caption.
      title: "奖励"
```

`<prop::name>` must occupy an entire value. Numbers, booleans and lists retain their types. Instance fields replace corresponding root fields, including the entire `actions` section. Use a concrete root component. Children may reference other templates. Missing parameters, unknown templates and cycles reject loading. Limit each GUI to 4,096 expansions and depth 64. Supply props from configuration. Use variables and nodes for player input.

### Field lookup

The component key becomes `component` in client callbacks.

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `type` | String | `label` | Component kind |
| `x` | Integer Evaluator | `0` | X from panel left |
| `y` | Integer Evaluator | `0` | Y from panel top |
| `width` | Integer Evaluator | `0` | Width |
| `height` | Integer Evaluator | `0` | Height |
| `text` | String Evaluator | `""` | Label, button or input content |
| `font` | String Evaluator | `minecraft:default` | [Resource font](resource-fonts.md) for labels, buttons, checkboxes and inputs with per-glyph fallback |
| `font-scale` | Float | `1.0` | Font scale for labels, buttons and checkboxes (0.25–4.0). Also configurable through `sections.ui-text`. |
| `fit-width` | Boolean | `false` | Measure a label with the current font and shrink it uniformly to its visible width |
| `max-width` | Integer | Unlimited | Optional extra limit with `fit-width`. Preserves the alignment box and hit area |
| `shadow` | Boolean | Client default | Label shadow. Overrides `ui-text.default-shadow` and yields to the per-component style |
| `align` | String | Center for buttons, left otherwise | Horizontal alignment. Choose left, center or right |
| `wrap` | Boolean | `false` | Wrap by glyph width |
| `clip` | Boolean | `false` | Clip text to bounds |
| `color` | Integer Evaluator | `16777215` | Color value |
| `end-color` | Integer Evaluator | Same as `color` | Gradient endpoint for `color` |
| `path` | String Evaluator | Empty | Resource for `texture`, `frame`, `gif` or `video`. Supports `local<->` |
| `frames` | String Evaluator list | Empty | Frame assets and fallback for undecodable GIFs |
| `item` | String Evaluator | `minecraft:air` | Slot item ID |
| `count` | Integer Evaluator | `1` | Slot or item quantity |
| `identifier` | String Evaluator | Empty | Server slot. Empty shows a static item |
| `interact` | Boolean Evaluator | `true` | Allow clicks, transfers and Shift-click |
| `checked` | Boolean Evaluator | `false` | Initial checkbox state |
| `group` | String Evaluator | Empty | Exclusive checkbox group |
| `group-uncheckable` | Boolean Evaluator | `true` | Allow clearing the last selection |
| `scroll-step` | Integer Evaluator | `10` | Pixels per wheel or test scroll step |
| `hz` | Integer Evaluator | `50` | Frame interval in milliseconds |
| `loop` | Boolean Evaluator | `true` | Repeat GIF or video |
| `autoplay` | Boolean Evaluator | `true` | Start media on open |
| `image-replacements` | Map | Empty Map | Label strings mapped to paths or `{path,width,height}` |
| `entity` | String Evaluator | `self` | `self`, player name or UUID, or entity type |
| `entity-type` | String Evaluator | `minecraft:pig` | Client entity fallback for unresolved players |
| `entity-player` | String Evaluator | Empty | Visible player name overriding `entity` |
| `display-name` | String Evaluator | Empty | Caption above preview |
| `entity-scale` | Integer Evaluator | `30` | Preview scale |
| `entity-yaw` / `entity-pitch` | Integer Evaluator | `0` | Initial orientation |
| `follow-mouse` | Boolean Evaluator | `true` | Turn toward pointer |
| `hide-name` | Boolean Evaluator | `false` | Hide `display-name` |
| `actions` | Map | Empty Map | Server shorthand or separate `server` and `client` actions |

Unused fields are ignored. Use kebab-case keys and hyphenated component IDs.

## 5. Component types

| Type | Display | Input |
| --- | --- | --- |
| `texture` | Texture or color fallback without `path` | None |
| `color` | Solid or horizontal gradient | None |
| `label` | Text after substitution | `click`, `right`, `middle`, `hover`, `leave` |
| `button` | Button and hover style | Left `click`, right `right`, optional `middle` |
| `slot` | Background, icon and count. Mapped items use server snapshots | Mapped slots allow left, right and Shift-click. Static slots are display-only |
| `item` | Independent icon and count | Optional clicks |
| `checkbox` | Checkbox or exclusive group | Left toggles and sends `checked` or `cancelled` |
| `frame` | Loop over `frames` at interval `hz` | None |
| `gif` / `animated-gif` | Asynchronously decode frames, delays and basic disposal into dynamic textures. Fall back to `frames` | None |
| `video` / `mp4` | Asynchronously decode local H.264 MP4 frames into dynamic textures | None |
| `canvas` | Relative container | Children in `relative-parts` |
| `scroll` | Clipped scrolling container | Wheel and test inputs send `scroll` |
| `textbox` / `input` / `textarea` | Independent single or multiline editors | `change`, read, write and submit by ID |
| `entity` | Client player or entity preview | None. No entity upload |

Coordinates start at the top left of the centered panel. Nested IDs use `$`, as in `list$entry-1`. Positions are relative to parents and clipped by scroll viewports.

### Read-only item previews

Save this example as `gui/item-preview.yml` for a regular GUI. Update the session variable `preview` with standard Base64 of a gzip-compressed item NBT compound for the target Minecraft version. Send only public display components. The icon passes clicks to the button declared underneath it.

```yaml
id: item-preview
width: 144
height: 64
variables:
  preview: ''
  amount: ''
  selected: 'false'
components:
  details:
    type: button
    x: 12
    y: 20
    width: 24
    height: 24
    actions:
      client:
        click:
          - "client-close: "
  icon:
    type: item
    x: 12
    y: 20
    width: 24
    height: 24
    item-stack: '<preview>'
    show-tooltip: true
    swallow: false
    item-size: 20
    inset: 2
    decorations: true
    badge: '<amount>'
    lines: ['Click to close']
    mark: '<selected>'
    checked-fill: '#60FFD060'
    hover-fill: '#38FFFFFF'
  owned:
    type: item
    x: 60
    y: 20
    width: 20
    height: 20
    inventory-slot: 0
    show-tooltip: true
  sample:
    type: item
    x: 108
    y: 20
    width: 20
    height: 20
    item: minecraft:book
    show-tooltip: true
```

- Choose one source. Legacy `item` materials and `<tooltip-item>` templates still work. `inventory-slot` reads the local player's zero-based inventory index. `item-stack` accepts up to 16,384 encoded characters. Conflicting stack sources, invalid slots and malformed packets leave no previous icon. The session cache holds at most 128 entries and resets on a world change.
- Preview fields accept literals and `<variable>` references, read once per substitution without executing the result as nodes or scripts. Flags accept true/false or 1/0. `when` defaults to true and controls the component and its children. `required: true` rejects empty previews and their clicks. Optional empty cells can still show `lines`.
- `item-size` (alias `size`, default 16) fits inside the bounds after `inset` (default 0). Scroll clipping applies. `draw: false` leaves the fill and tooltip. `decorations: false` hides native decoration. `badge` draws independent bottom-right text. An empty badge suppresses the number. On stack and inventory sources `count` also overrides the badge without mutating the stack. On materials it sets the numeric count. `mark` selects `checked-fill` ahead of `hover-fill`.
- `show-tooltip` defaults to false. When enabled, `lines` adds a string or list to the native tooltip. NE rules can still replace the entire tooltip. Carried items, hidden tooltips and tooltip templates suppress nested prompts.
- When replacing a tooltip in `RenderTooltipEvent.Pre`, call `gui.previewTooltipLines(event.getItemStack())` on the active `GuiScreen`. Pass the exact event stack. A match returns the immutable `List<String>` resolved for this frame, possibly empty. An empty stack, a copy, a different cell, a stale preview or a suppressed tooltip returns `null`. Render these strings literally and only in the replacement tooltip.
- `swallow: false` passes input through. Previews only send explicitly declared actions and never perform slot interactions. A change in source, inventory contents or clip blocks stale clicks until repaint. Extensions can query `GuiScreen.isItemPreviewCurrent(id)`. Always validate actions and ownership on the server. Older clients read the original version 1 fields only. Update the client to use the new sources.

### Slot mapping and interaction

Set a nonempty `identifier` on a `slot` to load real items on open and update. The client shows a snapshot and requests clicks. The server decides quantities, permissions and writes.

| Identifier | Target |
| --- | --- |
| `player_0`–`player_35` | Player inventory index |
| `player_main_hand`, `player_off_hand`, `player_current` | Main hand, off hand or selected hotbar slot |
| `player_head`, `player_chest`, `player_legs`, `player_feet` | Armor |
| `container_0`, `container_1,1` | Raw vanilla container index or one-based column and row |
| `germmod_backpack_0` | Inventory alias |
| `storage:warehouse:0` | Slot 0 of persistent NeigeEngine/MySQLSaferModified container `warehouse` |

Left-click transfers a stack. Right-click takes half or places one. Shift-click moves items between inventory and current or persistent container. `interact: false` makes the slot read-only. Dragging and number-key swaps are separate from ordinary clicks.

### Evaluators and nodes

See [expressions](expressions.md) and the [action reference](action-reference.md) for transformations, branches, handlers and callbacks. The client compiles dimensions, background and dynamic fields to typed evaluators on load. Use static values, `<key>` (local then `context.global`) or `<var::key>`.

```yaml
sections:
  # Safe client configuration for a private node.
  greeting:
    # Node type.
    type: default
    # Global key.
    key: missing
    # Fallback text.
    default: "客户端回退"

components:
  message:
    # Label.
    type: label
    # Position via JS.
    x: "js: 10 + 20"
    # Text via node template.
    text: "<greeting> / <calculation::2+3_0> / <status> / <var::status>"
    # Conditional evaluator.
    color:
      # Type.
      type: condition
      # Client Nashorn condition.
      condition: "variables.status == 'ready'"
      # True color.
      then: "raw: 65280"
      # False color.
      else: "raw: 16711680"
```

Types include `condition`, `key`, `contains`, `weight`, `condition-weight`, `int-tree`, `double-tree` and `list`. Use `raw: value`, `js: expression` or `<...>` templates. `${...}` stays literal.

Built-ins include `number`, `strings`, `weight`, `chance`, `gaussian`, `calculation`/`fastcalc`, `format`, `gradient`, `join`, `repeat`, `default`, `when` and `inherit`. Define private nodes under `sections`. Scripts receive `variables`/`vars`, `global`/`glo`, `player`, `gui`, `component`, `action` and `value`. Resolve Bukkit, PAPI, server NBT, permissions and database queries on the server and send the results as variables.

- `player` or `player-info` supplies `name`, `uuid`, position, orientation, health, hunger, XP, mode, dimension, abilities and status. Try `<player::health>` and `<player::game-mode>`.
- `gui` or `screen` reads ID, title, size, variables, counts, hover, input and scrolling. Try `<gui::variable_status>` and `<screen::has-component_scroll-list.entry-three>`.
- `component` reads type, parent, local and screen positions, size, text, color, item, selection, visibility, children and scroll state. Try `<component::canvas$canvas-label_text>`.
- `original-screen` (aliases `original`, `vanilla-screen`) reads a vanilla snapshot. Try `<original-screen::type>`, `<original-screen::title>`, `<original-screen::slot-count>`, `<original-screen::slot-item_0>` or `<original-screen::player-count>`. Without snapshots ordinary GUIs and HUDs return empty.

Use `<component::key_property>`. The server flattens `relative-parts` and `scrollable-parts` to `parent$child`, for example `canvas$child`. The client also accepts `canvas/child` and `canvas.child`. Map form uses `type: component`, `component: ...` and `property: ...`. Unknown or unavailable properties return empty.

`refresh` governs evaluation while rendering continues every frame. Server `update` invalidates the screen cache even under `never`.

### Text variables

Resolve local or global values with `<key>`.

```yaml
text: "玩家：<player-name>"
```

Use `<var::player-name>` for explicit variable lookup. Unmatched nodes remain visible for diagnosis.

### Replace strings with images

A `label` matches the longest nonoverlapping strings first, following NeigeItems.

```yaml
icon-text:
  # Label.
  type: label
  # X.
  x: 20
  # Y.
  y: 20
  # Source text.
  text: "生命: :heart:"
  # Replacement map.
  image-replacements:
    # Longest match wins.
    ":heart:":
      # Local asset only.
      path: "minecraft:textures/item/diamond.png"
      # Image width.
      width: 16
      # Image height.
      height: 16
```

This affects rendering only. Server item names, chat and packet data stay intact.

### Vanilla overrides

Read-only chat, furnace, death and loading decorations draw at the top. Hotbar decorations draw above the bar. Copy and rename `gui/interface-<target>-test.yml` from the JAR. Increase `priority` over a generic target. Read `input-focused` in chat, `lit`, `cook-progress`, `fuel-progress` and slots in furnaces, or zero-based `selected-slot`, `selected-item` and `selected-count` in hotbars. Death and loading require definitions received this session. Server decorations are unavailable offline.

Overrides arrive separately on join and reload. Ordinary mappings like `identifier: container_0` are revalidated by the server. A furnace with `target.replace` retains its vanilla container. See the [component table](native-gui.md).

```yaml
target:
  # Override the inventory opened with E.
  type: inventory
  # Priority among matching targets.
  priority: 10
```

```yaml
target:
  # Match a chest whose title contains the reward text.
  type: chest
  # Title, screen class or menu class.
  match: "奖励"
  # Substring by default.
  match-mode: contains
```

`tab` replaces a GUI layer. `esc`, `inventory`, `chest` and generic `screen` replace a Screen on open. Read the original type, title, slot count, items and tab player count through `original-screen`.

### Text fields

`text` initializes a separate draft per ID. It supports `<key>` and `<var::key>`. `${...}` stays literal. `textarea` supports newlines, selection and scrolling. Read `<gui::input_ID>`. See [forms](gui-inputs.md).

### Layout, colors, textures and media

Add `layout` to canvas or scroll. Choose `vertical`, `horizontal` or `grid` for `mode`. Set `cell-width`, `cell-height`, `gap-x`, `gap-y` and `padding`. Vertical requires only height and horizontal only width. Grid uses `columns` or wraps by available width. Child `x` and `y` offset within cells. Hidden children keep their positions. Rendering and clicks share clipping.

Color, button and checkbox support `fill`. Buttons and checkboxes also take `hover-fill`. Checkboxes take `checked-fill`. Hover wins over checked, then default. Use quoted hex or a map with `shape`, `color` and `end-color`. Shapes include `rectangle`, `rounded`, `ellipse`, `circle` and `diamond`. Set `radius` for corners and positive `border` for outlines. `colors` and `frame-ticks` cycle gradients at 20 ticks per second. Maximum 256 color keys per style. Heights above 1,024 pixels fall back to rectangles. Omitting styles retains standard drawing.

```yaml
background:
  # Color block.
  type: color
  # Start color.
  color: -16711936
  # End color. Omit for solid.
  end-color: -65536

logo:
  # Texture.
  type: texture
  # Use namespace:path or default to neigeengine.
  path: "minecraft:textures/gui/sprites/widget/button.png"

animation:
  # Frame sequence.
  type: frame
  # Frame assets.
  frames:
    - "minecraft:textures/block/diamond_block.png"
    - "minecraft:textures/block/gold_block.png"
  # Interval in milliseconds.
  hz: 100

preview:
  # Standalone item.
  type: item
  # Item ID.
  item: minecraft:diamond
  # Count.
  count: 3
```

GIFs use Java ImageIO. MP4 uses bundled JCodec for supported H.264 video only, without audio. Random access requires a temporary file removed on completion or close. Dimensions, pixels, GIF frames and the video queue are bounded to protect rendering.

Use local mod or pack resources such as `neigeengine:media/demo.gif` under `assets/neigeengine/media/`. Paths reject `url<->`, `base64<->`, network URLs and `..`. GIF metadata and MP4 timestamps control timing. Both `loop` and `autoplay` accept evaluators.

```yaml
animated-logo:
  # GIF.
  type: gif
  # Local path.
  path: neigeengine:media/demo.gif
  # Loop.
  loop: true
  # Start on open.
  autoplay: true

background-video:
  # MP4.
  type: video
  # Local H.264 file.
  path: neigeengine:media/demo.mp4
  # Play once.
  loop: false
  # Wait for playback request.
  autoplay: false
```

### Checkbox, canvas and scroll

```yaml
choice:
  # Checkbox.
  type: checkbox
  # Initial state.
  checked: false
  # Exclusive group.
  group: choices
  # Actions on both sides.
  actions:
    server:
      checked:
        - "gui-record: choice-checked"
    client:
      checked:
        - "client-set-variable: client-status selected"

panel:
  # Relative canvas.
  type: canvas
  # Canvas children.
  relative-parts:
    title:
      type: label
      x: 4
      y: 4
      text: "Canvas child"

list:
  # Clipped scroll container.
  type: scroll
  width: 160
  height: 40
  scrollable-parts:
    row-1:
      type: label
      x: 4
      y: 0
      text: "First"
```

Checkboxes update locally before sending `checked` or `cancelled`. Scrolling moves the local viewport. The server runs only configured `scroll` actions.

## 6. Component actions

### Blocking and passing clicks

`texture`, `color`, `label`, `item`, `entity`, `gif`, `frame` and `video` accept a boolean or evaluator for `swallow`. By default decorations pass clicks through and interactive components receive them. True blocks underlying targets even without an action. False passes through and skips the layer's own click.

Later components win. Hidden and clipped regions cannot receive clicks. Rectangles block even over transparent pixels. Native text controls retain priority. Check permissions and item state on the server.

```yaml
# Place after the covered button.
dialog-mask:
  # Translucent lock overlay.
  type: color
  # Align left.
  x: 80
  # Align top.
  y: 78
  # Width.
  width: 150
  # Height.
  height: 22
  # Translucent black.
  color: 1073741824
  # Block clicks underneath.
  swallow: true
```

### Server shorthand

```yaml
actions:
  click:
    - "tell: &a按钮被点击"
```

This expands to the following.

```yaml
actions:
  server:
    click:
      - "tell: &a按钮被点击"
```

### Separate client and server actions

```yaml
actions:
  server:
    click:
      - "gui-record: server-click"
  client:
    click:
      - "client-set-variable: local-status clicked"
      - "client-hide: local-status"
      - "js: neigeClientRecord(client, 'client-click'); true"
```

NeigeItems runs `server`. The mod runs `client` for local variables, visibility and feedback. Permissions, money, items and persistence belong on the server.

Scripts can use the `client` API.

```javascript
client.setVariable("local-status", "clicked");
client.setVisible("local-status", false);
client.setChecked("choice", true);
client.record("client-click");
```

Built-ins include `client-set-variable`, `client-set-checked`, `client-show`, `client-hide`, `client-toggle`, `client-sound`, `client-record` and `client-close`.

### Button

The client sends this on click.

```json
{"component":"action-button","action":"click","value":""}
```

### Text change

```yaml
actions:
  change:
    - "js: guiManager.record(player, 'input-' + value); true"
```

Each edit runs local `change` before submitting `value`. Validate the session and server data before accepting it.

### Fitted labels and three mouse buttons

GUI and HUD labels use the current resource pack and fallback glyphs. The widest measured line sets a uniform scale capped at `font-scale`. Wrapping runs first when enabled. Lines with inline images use explicit line breaks and include image widths. The current pose already applies stage and animation scale. Horizontal labels use the width inside the screen and scroll clip. Rotated labels keep their own axis. Zero available width skips drawing.

Ordinary controls already support left (`click`) and right (`right`). Keep existing bindings if these suffice. To add middle clicks, bind `middle` explicitly under `components.<id>.actions.client` or `actions.server`. Side buttons are ignored. Shift is sampled on press and never fires a second action. Each press selects one action name and runs each configured layer once. If a client `post` already requests a server operation, avoid repeating it in the matching server action.

Save the following as `plugins/NeigeEngine/gui/bookmark.yml`. Check for duplicate file names and IDs first. Keep a copy of any definition you edit. The example displays results in a regular GUI without scripts or add-ons. For just the left-click branch, keep `sections` and `click` and remove `right`, `middle` and the root `post`.

```yaml
# 界面 ID / Screen ID
id: bookmark
# 关闭原版暗幕 / Skip the vanilla backdrop
backdrop: false
# 让面板透明 / Make the panel transparent
background-color: 0
# 额外关闭键 / Additional close key
close-key: key.keyboard.e
# 会话初值 / Initial session values
variables:
  # 点击前的长文本 / Long text before the first press
  status: "书签 · Mountain trail"
# 本界面的私有节点 / Private nodes for this screen
sections:
  # 先求内层 Shift 值，再查对应键 / Resolve Shift first, then look up the key
  gesture-left: "<gesture-left-<gui::shift>>"
  # Shift 加左键 / Shift + left
  gesture-left-true: "2"
  # 普通左键 / Plain left
  gesture-left-false: "0"
# 本界面的服务端通道 / Server channels for this screen
post:
  # 仅做应答 / Acknowledgement only
  preview:
    # 返回固定文本 / Return a constant string
    actions: ["set-output: result ok"]
# 界面组件 / Screen components
components:
  # 可点击的标签 / Clickable label
  caption:
    # 文字组件 / Text component
    type: label
    # 左边距 / Left offset
    x: 12
    # 上边距 / Top offset
    y: 16
    # 对齐和点击区域宽度 / Alignment and hit width
    width: 110
    # 点击区域高度 / Hit height
    height: 16
    # 显示当前结果 / Show the current result
    text: "<status>"
    # 初始字号倍率 / Requested font scale
    font-scale: 1.25
    # 保持单行 / Keep one line
    wrap: false
    # 超宽时缩小 / Shrink on overflow
    fit-width: true
    # 限制文字宽度 / Limit text width
    max-width: 100
    # 在标签内居中 / Center within the label
    align: center
    # 关闭文字阴影 / Disable the text shadow
    shadow: false
    # 组件动作 / Component actions
    actions:
      # 在客户端选择动作 / Select the action on the client
      client:
        # 左键按 Shift 分支 / Branch on Shift for left clicks
        click: "client-set-variable: status <gui::button>/<gui::shift>/<gesture-left>"
        # 右键只更新本地文本 / Right clicks update local text only
        right: "client-set-variable: status <gui::button>/<gui::shift>"
        # 显式启用中键 / Bind middle explicitly
        middle:
          # 发起一次请求 / Send one request
          - type: post
            # 对应上方的处理器 / Match the handler above
            channel: preview
            # 明确传入本次状态 / Pass this press explicitly
            input:
              # 按钮名称 / Button name
              button: "<gui::button>"
              # 布尔文本 / Boolean string
              shift: "<gui::shift>"
            # 应答后显示原按键和结果 / Show the original press and the reply
            handler: "client-set-variable: status <gui::button>/<gui::shift>/<output::result>"
```

**How the branch works.** The client resolves `<gui::shift>` to the string `true` or `false`, then looks up `gesture-left-true` or `gesture-left-false`. The value of `<gui::button>` is `left`, `right` or `middle`. Both nodes keep the original press in callbacks and are empty outside a press context. Avoid evaluating this branch during open or rendering. Never build node names from external input.

**Server input.** Ordinary `actions.server` bindings do not automatically receive Shift. Server-side NeigeItems actions can read the strings explicitly passed in `post.input` via `<input::button>` and `<input::shift>`. This example returns a constant `ok`. The server matches the player, active GUI, session and channel. Validate input, permissions and server state before performing privileged operations. Players can inspect client nodes and actions.

**Try it and undo it.** Run `/neigeengine reload`, close any old window and run `/neigeengine open bookmark` as a player. Check the transparent background and single line of text, then click the label.

| Button | Click | Shift + click |
| --- | --- | --- |
| Left | `left/false/0` | `left/true/2` |
| Right | `right/false` | `right/true` |
| Middle after the reply | `middle/false/ok` | `middle/true/ok` |

Side buttons should leave the text unchanged. With the middle binding removed, a middle click should never trigger right. Press E to close. Focused editors, dragging and existing key handlers take priority. If loading fails, check the server log. Previously loaded valid GUI definitions stay active. To undo, close the window, move the new file out of the directory or restore the original, then run `/neigeengine reload`. Reopen the restored definition or verify that the removed ID no longer opens.

**Layout and compatibility.** Set `align`, `wrap` and `clip` directly on the component. You can also set `font-scale` under `sections.ui-text.<id>` and use `valign` there for vertical alignment. Label shadow priority is per-ID `ui-text`, component `shadow`, then `ui-text.default-shadow`. Labels with nonempty `image-replacements` preserve legacy drawing defaults for shadows when `fit-width` is off and a per-ID `ui-text` style or inherited default shadow applies. To scale inline images with text and control the shadow explicitly, enable `fit-width` and set `shadow`.

Slots, editors, scrolling and checkboxes keep their dedicated interactions. HUDs share the label layout and do not capture mouse events automatically. Java surfaces retain control of input and the backdrop. The new fields are optional on wire version 1. Older clients ignore the new style and close options and may still send middle or side clicks as `right`. Upgrade clients before relying on the distinction.

### Other interactions

- Buttons, labels, items, slots and components with client actions support `click`, `right`, `hover` and `leave`.
- A checkbox sends `checked` or `cancelled` with `true` or `false`.
- A scroll container sends `scroll` with the pixel delta.

### Close

The special `close` action closes the session and runs top-level `actions.close` or `close-actions` directly. Component ID `close-button` also closes the local Screen immediately after sending its button action. The server still receives that action.

## 7. Server variable updates

Call from Java or Nashorn.

```javascript
guiManager.setVariable(player, "status", "clicked");
```

For an active `GuiSession`, update the server map, send `update`, replace client variables, reevaluate labels and fields and record `gui-variable:<player>:<key>=<value>`. Without a session the update is ignored.

## 8. Adaptive screens, textures and motion {#ui-stage}

[Download the Wing Atelier](gallery.md#wing-atelier) for a working example. Nine gem components use one grayscale PNG and individual `tint` values. Hovering over a button enlarges its three gems together. The tint affects the menu. The button's `costume` actions dress the player.

26.3 and 1.20.1 read the same configuration. This example centers a 320 × 180 canvas and displays a progress bar. Change `progress` from `0.5` to `0.2` to see the transition.

```yaml
# Design width.
width: 320
# Design height.
height: 180
# Per-screen variables.
variables:
  # Fit the physical window while preserving aspect ratio.
  ne-fit-screen: "true"
  # Progress from 0 to 1.
  progress: "0.5"
# Style bindings by component ID.
sections:
  # Frame-driven values.
  ui-motion:
    # Channels shared across components.
    channels:
      # Ease towards the current value.
      fill:
        # Interpolate between values.
        type: smooth
        # Read the progress variable.
        source: progress
        # Time in milliseconds.
        duration-ms: 160
  # Texture clipping and color.
  ui-texture:
    # Match the bar component below.
    bar:
      # Keep the left side visible.
      clip: left
      # Use the interpolated value.
      progress: "motion:fill"
      # Light blue multiplier.
      tint: "#48D6FF"
# Rendered components.
components:
  # Clip a light vanilla texture.
  bar:
    # Image component.
    type: texture
    # Left edge.
    x: 80
    # Top edge.
    y: 82
    # Width at full progress.
    width: 160
    # Bar height.
    height: 16
    # Vanilla snow texture.
    path: minecraft:textures/block/snow.png
```

### Coordinates and text

`ne-fit-screen` uses the physical framebuffer, keeping pointer coordinates aligned when the GUI scale changes. Root components whose IDs start with `bg-full-` draw full-screen backgrounds. `sections.ui-entity.foot-ratio` places the preview entity's feet relative to the top of its box (default `0.94`, clamped to `0.5`–`1.15`). Overflow is clipped. See [font scaling](resource-fonts.md#ui-text) and [HUD anchors](overlays.md#ui-hud).

### Textures and motion

- `sections.ui-texture.<component ID>` accepts `alpha`, `tint` (`"#RRGGBB"`), `blend` (`normal`, `add`, `screen`), offsets `dx`, `dy` and draw sizes `exact-width`, `exact-height`. The renderer multiplies style opacity by `client-alpha`.
- `clip` retains the `left`, `right`, `top` or `bottom` edge. `radial` starts at twelve o'clock and advances clockwise. `progress` ranges from 0 to 1. `hide-when-zero` hides the texture at zero. `progress`, `alpha`, `dx` and `dy` accept numbers, `var:name` or `motion:channel`. `show-if` accepts `&&` and comparisons such as `var:enabled && motion:loss > motion:fill`.
- Under `ui-motion.channels`, `smooth` interpolates the variable named by `source`. `trail` delays movement in the specified `mode` (`decrease` or `increase`) and snaps in the other direction. Read `.active`, `.target`, `.delta` (last direction), `.delta-alpha` and `.delta-offset`. `pulse` cycles between `min` and `max` over `period-ms` while `condition-var` is true, otherwise it returns `idle`.
- Under `ui-motion.components.<component ID>`, configure `open`, `hover` and `leave` with `delay-ms`, `duration-ms` and `easing` (e.g. `linear` or `out-cubic`). `open` accepts `from-alpha`, `to-alpha`, `from-x`, `to-x` and corresponding pairs for `y`, `scale-x` and `scale-y`. `hide-after: true` hides the component when opening finishes. Hover and leave transitions start at the current value and move toward `to-*`. Set `trigger-by` to follow another component. Visual movement and scaling preserve the layout hit area.

### Transparent slots

Set `variables.ne-slot-frame: "transparent"`. In `sections.ui-slots`, set `empty-texture`, `filled-texture`, `focus-texture` and `focus-duration-ms`. Use `groups` to override empty and filled textures by longest matching component ID prefix. `selected-var` names a variable whose value `0` to `8` applies `selected-texture` to `player_0` through `player_8`. `identifier: player_held` previews the main hand and rejects item transfers.

`hover-sound` and `click-sound` use [local sound events](action-reference.md#client-state). `hover-sound-cooldown-ms` and `click-sound-cooldown-ms` default to 70 and 120 milliseconds respectively.

`drop-on-outside` defaults to false. When enabled on a regular screen, clicking empty space with a carried stack drops all items on left click or one on right click. Setting `drop-command` sends that command as the player instead. Enforce permissions and item checks on the server. Test with disposable items on a test server.

## 9. Common mistakes

Check top-level indentation, components nested under `components`, valid NeigeItems action structures and item IDs present on the client. Unknown items appear empty. Close and reopen existing screens after reload.
