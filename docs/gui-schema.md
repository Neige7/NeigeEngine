# GUI 配置参考

GUI 是服务端 YAML 定义、客户端绘制的轻量界面。服务端只发送描述和状态，客户端不拥有业务权限。

想直接试一个有截图的按钮示例，先读[第一个菜单](first-menu.md)。下文为字段参考。

## 1. 一个最小 GUI

```yaml
# GUI 的逻辑 ID；同一服务端中应保持唯一。
id: welcome
# 客户端顶部显示的标题。
title: "欢迎"
# GUI 宽度，单位为客户端 GUI 像素。
width: 320
# GUI 高度，单位为客户端 GUI 像素。
height: 180
# 背景颜色，ARGB 整数。
background-color: -1440534528
# 初始变量。
variables:
  # 标签使用 <status> 通过 Evaluator/Node 解析。
  status: "ready"
# GUI 生命周期动作；列表按 NeigeItems 顺序执行。
actions:
  # 打开时执行。
  open:
    - "tell: &a界面已打开"
  # 关闭时执行。
  close:
    - "tell: &7界面已关闭"
# 可选：把该 GUI 注册为原版界面覆盖；覆盖定义会在玩家加入/reload 时单独下发。
# target:
#   # 可选值：tab、esc、inventory、chest、screen。
#   type: inventory
#   # chest/screen 可按标题、简单类名或菜单类名匹配。
#   match: ""
#   # 可选值：contains、exact、regex。
#   match-mode: contains
#   # 多个定义命中时，优先级高者生效。
#   priority: 0
# 可选：控制 Evaluator 缓存失效，而不是控制每帧的实际绘制。
# refresh:
#   # never 只在收到 update/手动失效时重算；tick 每 tick；frame 每帧。
#   # tick-cooldown/frame-cooldown 按对应冷却周期重算。
#   mode: frame
#   # tick-cooldown 的 tick 数。
#   tick-cooldown: 1
#   # frame-cooldown 的帧数。
#   frame-cooldown: 1
# 组件定义，键名就是组件 ID。
components:
  background:
    # 纯色矩形。
    type: texture
    # 相对于 GUI 左上角的 X 坐标。
    x: 0
    # 相对于 GUI 左上角的 Y 坐标。
    y: 0
    # 宽度。
    width: 320
    # 高度。
    height: 180
    # ARGB 颜色。
    color: -1440534528
  message:
    # 文本标签。
    type: label
    # X 坐标。
    x: 16
    # Y 坐标。
    y: 18
    # 使用 <变量名> 解析当前 context/global 中的值。
    text: "状态：<status>"
    # 文本颜色；实现会补充不透明 Alpha。
    color: 16777215
```

文件放在：

```text
plugins/NeigeEngine/gui/welcome.yml
```

文件名只在没有配置 `id` 时作为默认 ID。

## 2. 物品 Tooltip GUI

在插件数据目录的 `tooltips/` 中定义[物品规则](item-matching-audit.md#配置入口)。顶层键只标识条目。悬停时按文件路径和文件内顺序使用首个命中规则的 GUI。

```yaml
# 宝石共用一套提示。
gems:
  # 使用 gui/item-tooltip.yml 绘制。
  gui: item-tooltip
  # 默认命名条件同时接受钻石和绿宝石。
  rule: diamond
```

Tooltip 复用同一套顶层字段和组件树，不需要另写一套组件语法。组件坐标以 tooltip 左上角为原点，客户端首先使用原版 tooltip 计算出的锚点，然后按屏幕边界自动改到左侧或上方，并保留至少 4 像素边距；GUI 尺寸过大时会被限制在屏幕可用范围内。tooltip GUI 不创建 Screen 会话，也不接受服务端点击动作。

客户端会为每次悬浮注入 `tooltip-item`、`tooltip-count`、`tooltip-name`、`tooltip-x`、`tooltip-y`、`tooltip-width`、`tooltip-height`、`screen-width`、`screen-height`，并提供 简写别名 `tipX`、`tipY`、`tipW`、`tipH`。tooltip 组件仍然可以使用客户端 Node、Evaluator、GIF/MP4 等客户端渲染能力；权限、经济、数据库或物品修改必须留在服务端逻辑中。

## 3. 顶层字段

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | 字符串 | 文件名 | GUI 会话 ID；建议显式填写 |
| `title` | 字符串 Evaluator | `id` | 客户端标题栏文本 |
| `title-font` | 字符串 Evaluator | `minecraft:default` | GUI 标题资源字体，不影响正文与原生窗口 |
| `width` | 整数 Evaluator | `320` | GUI 宽度 |
| `height` | 整数 Evaluator | `180` | GUI 高度 |
| `background-color` | 整数 Evaluator | `0xCC202020` | GUI 背景 ARGB 整数 |
| `backdrop` | 布尔值 | `true` | 设为 `false` 省略原版暗幕。Java Surface 仍可否决暗幕。面板填色由 `background-color` 单独控制 |
| `close-key` | 键盘键名 | 空 | 额外关闭键，如 `key.keyboard.e`。仅在普通 GUI 中生效，输入焦点、拖拽和已有按键操作优先 |
| `variables` | 字符串 Map | 空 Map | 会话初始变量 |
| `actions.open` | 动作或动作列表 | 空动作 | 打开后执行 |
| `actions.close` | 动作或动作列表 | 空动作 | 关闭后执行，也可写作 `close-actions` |
| `components` | Map | 空 Map | 组件 ID 到组件定义的映射 |
| `target` | Map/String | 无 | 原版替换可选 tab、esc、inventory、chest、screen。chat、furnace、death、loading、hotbar 默认为只读装饰 |
| `target.replace` | 布尔 | `false` | 为上述五类装饰开启[自定义绘制与交互](native-gui.md)，需要各自的必需组件 |
| `refresh` | Map/String | `frame` | Evaluator 刷新策略；支持 `never`、`tick`、`frame`、`tick-cooldown`、`frame-cooldown` |

`actions.open`、`actions.close` 可以写一个动作字符串，也可以写 YAML 列表。列表按 NeigeItems 的顺序动作规则执行；也可使用扁平键 `open-actions`、`close-actions`。

## 4. 组件字段

### 局部组件模板

公共定义按文件放在 `component-templates/` 目录。每个文件顶层直接写模板 ID。同名时当前 GUI 中的定义优先。参阅[公共按钮](../server-plugin/src/main/resources/component-templates/example.yml)和[完整界面](../server-plugin/src/main/resources/gui/layout-test.yml)。

同一份界面中的重复选项可以写进顶层 `component-templates`。每个模板包含 `root` 和可选的默认参数 `props`。在 `components` 或子组件中通过 `template` 引用。服务端加载 YAML 时先展开模板，再编译动作和计算下发数据。每个实例独立拥有自己的 ID、子组件、变量绑定与动作。

```yaml
# 当前界面的模板库。
component-templates:
  # 复用标题样式。
  heading:
    # 默认参数。
    props:
      # 默认文字。
      title: "任务"
    # 展开后的根组件。
    root:
      # 使用文字组件。
      type: label
      # 标题文字取自参数。
      text: "<prop::title>"
      # 两处标题都使用白色。
      color: 16777215
# 界面中的实际组件。
components:
  # 左侧使用默认标题。
  left-title:
    # 使用标题模板。
    template: heading
    # 左栏横坐标。
    x: 12
  # 右侧独立设置标题。
  right-title:
    # 复用同一模板。
    template: heading
    # 右栏横坐标。
    x: 164
    # 本实例的参数。
    props:
      # 覆盖默认文字。
      title: "奖励"
```

占位符 `<prop::参数名>` 必须独占一个值。数字、布尔和列表保留类型，不进行字符串拼接。实例字段覆盖同名根字段，写了 `actions` 会替换整段动作。模板根使用具体组件，子组件可以再引用其他模板。缺少参数、引用未知模板或出现循环时配置加载报错。每份 GUI 最多展开 4096 个模板实例，最多嵌套 64 层。参数来自配置文件，玩家提供的数据应通过原有变量和节点传递。

### 字段速查

组件的键名是客户端动作回传时使用的 `component` 值。

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `type` | 字符串 | `label` | 组件类型 |
| `x` | 整数 Evaluator | `0` | 相对 GUI 左上角的 X |
| `y` | 整数 Evaluator | `0` | 相对 GUI 左上角的 Y |
| `width` | 整数 Evaluator | `0` | 宽度 |
| `height` | 整数 Evaluator | `0` | 高度 |
| `text` | 字符串 Evaluator | `""` | 标签、按钮或文本框内容 |
| `font` | 字符串 Evaluator | `minecraft:default` | 标签、按钮、复选框和输入框的[资源字体](resource-fonts.md)，缺字逐字符回退 |
| `font-scale` | 浮点数 | `1.0` | 标签、按钮、复选框的字号倍率（0.25～4.0），也可在 `sections.ui-text` 中统一配置 |
| `fit-width` | 布尔值 | `false` | 标签按当前字体测量，超出可见宽度时等比缩小 |
| `max-width` | 整数 | 不限 | 仅用于 `fit-width`。进一步限制文字宽度，不改对齐区域和点击区域 |
| `shadow` | 布尔值 | 客户端默认值 | 标签文字阴影，优先于 `ui-text.default-shadow`，可由逐组件样式覆盖 |
| `align` | 字符串 | 按钮居中，其余靠左 | 水平对齐，可选 left、center、right |
| `wrap` | 布尔 | `false` | 依照字形实际宽度折行 |
| `clip` | 布尔 | `false` | 将文字裁剪在有效宽高内 |
| `color` | 整数 Evaluator | `16777215` | 颜色值 |
| `end-color` | 整数 Evaluator | 与 `color` 相同 | `color` 组件的渐变结束颜色 |
| `path` | 字符串 Evaluator | 空 | `texture`/`frame`/`gif`/`video` 的客户端资源路径；支持 `local<->` 前缀 |
| `frames` | 字符串 Evaluator 列表 | 空 | `frame` 的资源帧列表；`gif` 在无法解析资源时使用该字段 |
| `item` | 字符串 Evaluator | `minecraft:air` | `slot` 使用的物品 ID |
| `count` | 整数 Evaluator | `1` | `slot`/`item` 物品数量 |
| `identifier` | 字符串 Evaluator | 空 | `slot` 映射的服务端槽位；为空时使用静态展示物品 |
| `interact` | 布尔值 Evaluator | `true` | 映射槽位是否接受点击、取放和 Shift 点击 |
| `checked` | 布尔值 Evaluator | `false` | `checkbox` 初始状态 |
| `group` | 字符串 Evaluator | 空 | `checkbox` 互斥组名称 |
| `group-uncheckable` | 布尔值 Evaluator | `true` | 是否允许取消组内最后一个选项 |
| `scroll-step` | 整数 Evaluator | `10` | `scroll` 每次滚轮/测试滚动的像素 |
| `hz` | 整数 Evaluator | `50` | `frame` 帧切换间隔，单位毫秒 |
| `loop` | 布尔值 Evaluator | `true` | `gif`/`video` 播放结束后是否循环 |
| `autoplay` | 布尔值 Evaluator | `true` | `gif`/`video` 打开界面后是否自动播放 |
| `image-replacements` | Map | 空 Map | `label` 中字符串到图片路径或 `{path,width,height}` 的映射 |
| `entity` | 字符串 Evaluator | `self` | `entity` 组件的 `self`、玩家名/UUID 或实体类型 |
| `entity-type` | 字符串 Evaluator | `minecraft:pig` | 无法解析玩家时创建的客户端实体类型 |
| `entity-player` | 字符串 Evaluator | 空 | 指定可见玩家名称；优先于 `entity` |
| `display-name` | 字符串 Evaluator | 空 | 实体预览上方显示的名称 |
| `entity-scale` | 整数 Evaluator | `30` | 实体预览缩放参数 |
| `entity-yaw` / `entity-pitch` | 整数 Evaluator | `0` | 实体初始朝向 |
| `follow-mouse` | 布尔值 Evaluator | `true` | 是否根据鼠标位置调整朝向 |
| `hide-name` | 布尔值 Evaluator | `false` | 是否隐藏 `display-name` |
| `actions` | Map | 空 Map | 简写时由服务端执行，也可用 `server` 和 `client` 分别定义 |

未使用的字段会被忽略。配置项名称使用 kebab-case；组件 ID 可以使用项目约定的短横线命名。

## 5. 当前支持的组件

| 类型 | 客户端行为 | 当前交互 |
| --- | --- | --- |
| `texture` | 绘制客户端资源贴图；无 `path` 时回退为颜色块 | 无 |
| `color` | 绘制纯色或水平渐变颜色块 | 无 |
| `label` | 绘制文本，先做变量替换 | 可配置 `click`/`right`/`middle`/`hover`/`leave` 动作 |
| `button` | 绘制按钮和悬停效果 | 左键 `click`，右键 `right`，可选中键 `middle` |
| `slot` | 绘制物品背景、物品图标和数量；配置 `identifier` 后显示服务端权威物品 | 无映射时仅展示；有映射时支持左键、右键和 Shift 点击 |
| `item` | 独立渲染物品图标和数量 | 可配置点击动作 |
| `checkbox` | 复选框/单选组，支持同组互斥 | 左键切换，发送 `checked`/`cancelled` |
| `frame` | 按 `hz` 循环绘制 `frames` 资源帧 | 无 |
| `gif` / `animated-gif` | 异步解析本地 GIF 的帧、延迟和基本 disposal，再上传为客户端动态纹理；若资源不可解析且配置了 `frames`，按帧列表播放 | 无 |
| `video` / `mp4` | 异步解码本地 H.264 MP4 画面并上传为客户端动态纹理 | 无 |
| `canvas` | 相对坐标组件容器 | 子组件使用 `relative-parts` |
| `scroll` | 有裁剪区域和滚动偏移的组件容器 | 滚轮/测试接口发送 `scroll` |
| `textbox` / `input` / `textarea` | 独立单行或多行输入框 | 编辑触发 `change`，可按 ID 读取、写入和提交 |
| `entity` | 创建玩家/原版实体客户端预览 | 无；实体本身不上传服务端 |

坐标以 GUI 居中后的左上角为原点。`canvas` 与 `scroll` 的子组件 ID 使用 `$` 分隔层级，例如 `list$entry-1`。子组件坐标相对于父容器，`scroll` 子组件会被视口裁剪。

### 只读物品预览

在普通 GUI 中，将以下示例保存为 `gui/item-preview.yml`。服务端把展示副本按对应 Minecraft 版本的物品格式写成压缩 NBT，使用标准 Base64 编码后更新会话变量 `preview`。只发送允许公开的组件。图标上方没有额外点击区，点击穿透到先声明的按钮。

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
    lines: ['点击关闭']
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

- 来源三选一。保留原有材质 `item` 和提示模板中的 `<tooltip-item>`。`inventory-slot` 是本人背包的十进制下标，从 0 开始。`item-stack` 为完整展示栈，最多 16,384 个编码字符。两种新来源同时出现、越界或解码失败时不显示旧物。会话最多缓存 128 项，切换世界后重新解码。
- 新展示字段使用字面量或 `<变量名>`，每帧读取，替换结果不会再次作为节点或脚本执行。布尔值可用 true/false 或 1/0。`when` 默认开启，关闭时隐藏组件和子项。`required: true` 拒绝空栈的展示和点击。正常空格可用 `lines` 提示。
- `item-size`（或 `size`）默认 16，`inset` 默认 0。图标在可用区域内居中，服从滚动裁剪。`draw: false` 只保留底色和提示。`decorations: false` 隐藏原生数量和耐久等装饰。`badge` 独立绘制右下角文字，空字符串隐藏原生数字。完整栈和背包物品用 `count` 也可覆盖角标，只影响显示。材质仍使用数字 `count`。选中时 `mark` 使用 `checked-fill`，优先于 `hover-fill`。
- `show-tooltip` 默认关闭。开启后原版提示追加 `lines` 字符串或列表。已有 NE 匹配规则仍可替换整个提示。手持拖动物品、物品禁止提示或正在绘制提示模板时不再弹出提示。
- 附属在 `RenderTooltipEvent.Pre` 接管提示时，可对当前屏幕调用 `gui.previewTooltipLines(event.getItemStack())`。请直接传入事件中的栈。命中时返回本帧已展开的只读 `List<String>`，没有附加行时返回空列表。栈为空、传入副本、换格、预览失效或提示被禁用时返回 `null`。把返回行作为文字绘制，避免重复解析或再次添加到原版提示。
- `swallow: false` 让下层控件独立响应。预览只执行显式声明的动作，不发槽物品或背包操作。点击时若来源、背包内容或裁剪已变化，等新帧重绘。扩展可用 `GuiScreen.isItemPreviewCurrent(id)` 查询。服务端仍须核对权限和实际物品。旧客户端只理解版本 1 的原字段，使用新来源时请一并更新客户端。

### 槽位映射与交互

`slot` 默认仍是纯客户端展示组件。为它设置非空的 `identifier` 后，服务端会在打开和更新 GUI 时读取对应的真实槽位，客户端只负责显示该快照并提交点击意图；物品数量、权限和最终写入结果始终由服务端决定。

支持的映射形式如下：

| 标识符 | 含义 |
| --- | --- |
| `player_0`–`player_35` | 玩家物品栏索引 |
| `player_main_hand`、`player_off_hand`、`player_current` | 玩家主手、副手、当前选中的快捷栏槽位 |
| `player_head`、`player_chest`、`player_legs`、`player_feet` | 玩家装备栏 |
| `container_0`、`container_1,1` | 当前原版容器的 raw 槽位，或从 1 开始的列、行坐标 |
| `germmod_backpack_0` | 物品栏别名，映射玩家物品栏 |
| `storage:warehouse:0` | NeigeEngine/MySQLSaferModified 持久化容器 `warehouse` 的 0 号槽位 |

左键取放整组、右键取放一件或半组，Shift 点击在玩家物品栏和当前容器/持久化容器之间转移物品。`interact: false` 只保留显示，不接受这些交互。拖拽和数字键换位暂不伪装成普通点击，后续会以独立协议字段实现。

### Evaluator 与 Node

详见[求值器与节点参考](expressions.md)。[动作速查](action-reference.md)列出了组件变换、分支、处理器和回调的写法。

客户端会在加载 GUI 时把顶层尺寸、背景色以及组件的动态字段编译为目标类型的 Evaluator。静态值仍然可以直接写；新配置应使用 `<key>` 或显式 `<var::key>`，其中 `<key>` 会先查当前变量，再查 `context.global`。

```yaml
sections:
  # 可被私有 Node 引用的客户端安全配置。
  greeting:
    # Node 类型。
    type: default
    # 全局值键名。
    key: missing
    # 没有值时返回的文本。
    default: "客户端回退"

components:
  message:
    # 文本组件。
    type: label
    # 使用 JS Evaluator 计算位置。
    x: "js: 10 + 20"
    # 使用 Node 模板计算文本。
    text: "<greeting> / <calculation::2+3_0> / <status> / <var::status>"
    # 使用条件 Evaluator。
    color:
      # Evaluator 类型。
      type: condition
      # 客户端 Nashorn 条件。
      condition: "variables.status == 'ready'"
      # 条件成立的颜色。
      then: "raw: 65280"
      # 条件不成立的颜色。
      else: "raw: 16711680"
```

支持的 Evaluator 配置类型包括 `condition`、`key`、`contains`、`weight`、`condition-weight`、`int-tree`、`double-tree` 和 `list`。字符串形式支持 `raw: value`、`js: expression`；其他带 `<...>` 的字符串按 Node 模板解析。`${...}` 按普通文本保留。读取变量时使用 `<key>` 或 `<var::key>`。

当前客户端 Node 子集包括 `number`、`strings`、`weight`、`chance`、`gaussian`、`calculation`/`fastcalc`、`format`、`gradient`、`join`、`repeat`、`default`、`when` 和 `inherit`，并支持通过顶层 `sections` 使用私有 Node。节点脚本只能访问客户端上下文：`variables`/`vars`、`global`/`glo`、`player`、`gui`、`component`、`action` 和 `value`。Bukkit、PAPI、服务端物品 NBT、数据库等服务端专属对象不会注入客户端脚本；需要权限或业务数据时应由服务端计算后下发变量。

客户端信息 Node：

- `player`（别名 `player-info`）：读取客户端本地玩家的 `name`、`uuid`、坐标、朝向、生命值、饥饿度、经验、游戏模式、维度、能力和状态等信息，例如 `<player::health>`、`<player::game-mode>`。
- `gui`（别名 `screen`）：读取当前 Neige Engine GUI 的 `id`、`title`、尺寸、变量、组件数量、悬停组件、输入框值、滚动位置等信息，例如 `<gui::variable_status>`、`<screen::has-component_scroll-list.entry-three>`。
- `component`：读取指定 GUI 组件的 `type`、父级、局部/屏幕坐标、尺寸、文本、颜色、物品、选中状态、可见性、子组件和滚动状态等信息，例如 `<component::canvas$canvas-label_text>`。
- `original-screen`（别名 `original`、`vanilla-screen`）：读取被覆盖的原版界面快照，例如 `<original-screen::type>`、`<original-screen::title>`、`<original-screen::slot-count>`、`<original-screen::slot-item_0>`、`<original-screen::player-count>`。普通 GUI/HUD 没有原版快照时返回空值。

组件 Node 的即时形式为 `<component::组件key_属性>`。服务端会把 canvas 的 `relative-parts` 和 scroll 的 `scrollable-parts` 展平成 `父级$子级`，因此 `canvas$child` 是标准写法；客户端同时接受 `canvas/child` 和 `canvas.child` 作为等价路径。配置形式使用 `type: component`、`component: ...`、`property: ...`。服务端专属数据不会在客户端伪造，未知或不可用字段返回空值。

Evaluator 的重算由 `refresh` 控制；实际绘制仍然每帧进行。服务端通过 `update` 更新变量时会强制清空当前 GUI 的缓存，因此即使策略为 `never`，服务端状态更新也能立即反映。

### 文本变量

文本字段中的 `<key>` 会按 Evaluator/Node 规则读取当前变量或 `context.global`：

```yaml
text: "玩家：<player-name>"
```

需要明确节点类型时可以写 `text: "玩家：<var::player-name>"`。未匹配的节点会保留原字符串，便于排查配置。

### 字符替换图片

`label` 使用 NeigeItems 所采用的“不重叠、长文本优先”多字符串搜索逻辑，把匹配文本替换为客户端图片：

```yaml
icon-text:
  # 文本组件。
  type: label
  # 组件横坐标。
  x: 20
  # 组件纵坐标。
  y: 20
  # 待绘制文本。
  text: "生命: :heart:"
  # 字符串到资源的替换表。
  image-replacements:
    # 匹配的字符串；重叠时长字符串优先。
    ":heart:":
      # 图片路径；本地客户端资源，不访问网络。
      path: "minecraft:textures/item/diamond.png"
      # 图片宽度。
      width: 16
      # 图片高度。
      height: 16
```

替换图片只影响客户端绘制，不修改服务端物品名称、聊天文本或协议数据。

### 原版界面覆盖

五类界面支持只读装饰，原生交互仍由游戏处理。chat、furnace、death、loading 在原界面顶部绘制，hotbar 在快捷栏上方绘制。按需从 JAR 复制 gui/interface-目标名-test.yml 并改名。与通用目标同时出现时提高装饰的 priority。聊天可通过 original-screen 的 input-focused 查询焦点，熔炉提供 lit、cook-progress、fuel-progress 和原版槽位，快捷栏提供 selected-slot（从 0 开始）、selected-item 和 selected-count。复活和加载需要本次会话已接收配置。未连接服务器时无法加载该服的装饰。

覆盖定义由服务端在玩家加入和 reload 时单独发送。普通 GUI 中的原版槽位通过 `identifier: container_0` 等映射并由服务端重新校验。开启 `target.replace` 的熔炉使用原版容器，每个炉槽的位置见[组件对照表](native-gui.md)。

```yaml
target:
  # 覆盖玩家按 E 打开的背包。
  type: inventory
  # 多个覆盖目标命中时的优先级。
  priority: 10
```

```yaml
target:
  # 覆盖标题包含“奖励”的箱子。
  type: chest
  # 标题、Screen 类名或菜单类名都可参与匹配。
  match: "奖励"
  # 默认是包含匹配。
  match-mode: contains
```

支持 `esc`、`tab`、`inventory`、`chest` 和通用 `screen`。`tab` 由客户端 GUI layer 覆盖；其它类型在 Screen 打开事件中替换原版 Screen。覆盖 GUI 可以使用 `original-screen` Node 读取原界面类型、标题、容器槽位数量、槽位物品和 Tab 玩家数量等只读信息。

### 文本框

文本框的 `text` 是初始值，也支持 `<key>` / `<var::key>` Node 解析。`${...}` 会原样保留。每个输入框按组件 ID 保留独立草稿。`textarea` 支持回车换行、选区和滚动。使用 `<gui::input_组件ID>` 读取当前内容，详见[多输入框与多行编辑](gui-inputs.md)。

### 颜色、贴图、帧和物品

canvas 和 scroll 可以添加 layout。mode 可用 vertical、horizontal 或 grid，指定 cell-width、cell-height、gap-x、gap-y 和 padding。纵向只需单元格高度，横向只需宽度。网格可指定 columns，默认按可用宽度换行。子项 x、y 为格内偏移。隐藏项保留位置。列表滚动时绘制和点击共用同一处裁剪。

color、button 和 checkbox 支持 fill，按钮和复选框支持 hover-fill，复选框另支持 checked-fill。悬停优先，其次为选中，最后为默认。值可以是引号包围的十六进制颜色或包含 shape、color、end-color 的配置。shape 支持 rectangle、rounded、ellipse、circle 和 diamond。radius 控制圆角，border 大于零时绘制轮廓。colors 列表和 frame-ticks 构成循环渐变，每段按每秒 20 刻采样。每个样式最多 256 个颜色关键帧，高于 1024 像素的形状退化为矩形。无样式时沿用原绘制。

```yaml
background:
  # 颜色块或渐变色。
  type: color
  # 渐变起点颜色。
  color: -16711936
  # 渐变终点颜色；删除后为纯色。
  end-color: -65536

logo:
  # 客户端资源贴图。
  type: texture
  # 有命名空间时使用 namespace:path；没有命名空间时使用 neigeengine 资源。
  path: "minecraft:textures/gui/sprites/widget/button.png"

animation:
  # 多帧客户端资源贴图。
  type: frame
  # 帧资源列表。
  frames:
    - "minecraft:textures/block/diamond_block.png"
    - "minecraft:textures/block/gold_block.png"
  # 帧间隔，单位毫秒。
  hz: 100

preview:
  # 独立物品渲染。
  type: item
  # 物品 ID。
  item: minecraft:diamond
  # 物品数量。
  count: 3
```

`gif`/`animated-gif` 使用 Java ImageIO 的 GIF reader 解析本地资源；`video`/`mp4` 使用打包进客户端 Mod 的纯 Java JCodec 解码器，首版支持 H.264 视频画面，不处理音频轨道。JCodec 的 MP4 输入需要可随机访问，因此客户端会把资源流复制到临时文件后再解码，播放结束或界面关闭时清理临时文件。实现对宽高、像素数、GIF 帧数和视频队列设有限制，避免把大型媒体直接压到渲染线程。MP4 支持范围以 JCodec 解码器能力为准，不等同于所有 MP4 编码格式。

媒体路径必须是客户端资源包或 Mod 资源，例如 `neigeengine:media/demo.gif`；资源应放在 Mod JAR 的 `assets/neigeengine/media/` 下（或等价的资源包目录）。不支持 `url<->`、`base64<->`、网络 URL 或包含 `..` 的路径，也不会让客户端自行访问网络。GIF 的帧延迟来自 GIF 元数据，MP4 的帧时长来自视频时间戳；`loop` 和 `autoplay` 均可使用 Evaluator。

首版示例：

```yaml
animated-logo:
  # GIF 动画组件。
  type: gif
  # 本地资源路径。
  path: neigeengine:media/demo.gif
  # 播放结束后循环。
  loop: true
  # 打开界面后自动播放。
  autoplay: true

background-video:
  # MP4 画面组件。
  type: video
  # 本地 H.264 MP4 资源路径。
  path: neigeengine:media/demo.mp4
  # 播放结束后不循环。
  loop: false
  # 打开界面后不自动播放。
  autoplay: false
```

### Checkbox、Canvas 和 Scroll

```yaml
choice:
  # 复选框。
  type: checkbox
  # 初始状态。
  checked: false
  # 同组组件互斥。
  group: choices
  # 双端动作。
  actions:
    server:
      checked:
        - "gui-record: choice-checked"
    client:
      checked:
        - "client-set-variable: client-status selected"

panel:
  # 相对坐标画布。
  type: canvas
  # 画布内组件。
  relative-parts:
    title:
      type: label
      x: 4
      y: 4
      text: "Canvas child"

list:
  # 带裁剪的滚动容器。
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

复选框点击会在客户端先更新本地状态，再向服务端发送 `checked` 或 `cancelled`；滚动只改变客户端视口偏移，服务端收到的 `scroll` 动作仍只能执行已配置的服务端动作。

## 6. 组件动作

### 点击遮挡与穿透

展示组件 `texture`、`color`、`label`、`item`、`entity`、`gif`、`frame` 和 `video` 支持 `swallow`，可用布尔值或客户端 Evaluator。省略时装饰层默认穿透，带动作的组件正常接收点击。显式设为 `true` 时，即使没有动作也会挡住下层组件。显式设为 `false` 时，点击继续传到下层，装饰层自己的点击动作也不会执行。

定义在后面的组件优先命中，隐藏组件和滚动视口外的区域不参与命中。阻挡范围按组件矩形计算，与图片像素的透明度无关。此选项用于引擎内组件，原生文本输入控件仍优先接收输入。遮罩只影响客户端操作，服务端仍需检查权限与物品状态。

```yaml
# 在 components 下排在被遮挡按钮之后。
dialog-mask:
  # 用半透明色块标出锁定区域。
  type: color
  # 与按钮左侧对齐。
  x: 80
  # 与按钮上沿对齐。
  y: 78
  # 覆盖宽度。
  width: 150
  # 覆盖高度。
  height: 22
  # 半透明黑色。
  color: 1073741824
  # 阻止点到后面的按钮。
  swallow: true
```

### 传统服务端动作

```yaml
actions:
  click:
    - "tell: &a按钮被点击"
```

上面的简写等价于以下配置。

```yaml
actions:
  server:
    click:
      - "tell: &a按钮被点击"
```

### 两层动作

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

`server` 由 NeigeItems 在服务端执行，`client` 由玩家安装的 Mod 执行。客户端层适合本地变量、组件显隐和轻量反馈；权限、经济、物品、持久化等逻辑必须放在服务端层。

客户端动作脚本可以使用 `client` API：

```javascript
client.setVariable("local-status", "clicked");
client.setVisible("local-status", false);
client.setChecked("choice", true);
client.record("client-click");
```

客户端内置动作有 `client-set-variable`、`client-set-checked`、`client-show`、`client-hide`、`client-toggle`、`client-sound`、`client-record` 和 `client-close`。

### 按钮

点击时客户端发送：

```json
{"component":"action-button","action":"click","value":""}
```

### 文本框

```yaml
actions:
  change:
    - "js: guiManager.record(player, 'input-' + value); true"
```

文本框每次内容变化都会先运行该组件的客户端 `change` 动作，再提交 `value`。服务端仍应根据当前会话和服务端数据决定是否接受或使用该值。

### 自适应标签与三键

普通 GUI 和 HUD 共用标签布局。使用当前资源包的字形和回退字体测量每一行，按最长行统一缩小，最多放大到指定的 `font-scale`。启用 `wrap` 时先换行。含行内图片的标签按显式换行计算图片和文字的合计宽度。舞台或动画缩放已包含在绘制矩阵里。水平标签只使用屏幕与滚动裁剪区内的宽度，旋转时沿标签本身的轴布局。可用宽度为零时跳过绘制。

普通组件已有左键 `click` 和右键 `right`。只需这两键时沿用原配置。要区分中键，在 `components.<id>.actions.client` 或 `actions.server` 显式声明 `middle`。侧键忽略。Shift 是按下时的状态，不会多触发一次。每次只选一个动作名，客户端和服务端各运行一次已配置的同名动作。若客户端已用 `post` 请求服务端处理，避免在同名服务端动作里重复处理。

将下例保存为 `plugins/NeigeEngine/gui/bookmark.yml`。先确认没有同名文件或重复 ID，修改已有定义前保留原件。示例在普通 GUI 内显示结果，无需脚本或附属插件。仅需左键分支时，保留 `sections` 和 `click`，可去掉 `right`、`middle` 和根级 `post`。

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

**如何求值。** 客户端先把 `<gui::shift>` 解析为字符串 `true` 或 `false`，再查找 `gesture-left-true` 或 `gesture-left-false`。`<gui::button>` 为 `left`、`right` 或 `middle`。这两个节点随本次按下传给回调，在按下上下文之外为空。不要在打开或绘制阶段求这个分支，也不要把外部输入拼成节点名。

**服务端输入。** 普通 `actions.server` 不会自动得到 Shift。客户端 `post.input` 显式传入的字符串可在服务端 NeigeItems 动作中用 `<input::button>`、`<input::shift>` 读取。示例只返回固定的 `ok`。服务端按玩家、活动界面、会话和通道匹配请求。执行有权限要求的操作前，还须验证输入和服务端状态。客户端节点与动作对玩家可见。

**试用与撤销。** 执行 `/neigeengine reload`，关闭旧窗口后由玩家执行 `/neigeengine open bookmark`。先检查透明背景和单行文字，再点击标签。

| 按键 | 单击 | 按住 Shift 单击 |
| --- | --- | --- |
| 左键 | `left/false/0` | `left/true/2` |
| 右键 | `right/false` | `right/true` |
| 中键收到应答后 | `middle/false/ok` | `middle/true/ok` |

侧键应保持文本不变。删除中键绑定后，中键也不应触发右键。按 E 关闭界面，编辑焦点、拖拽和已有按键操作优先。若定义加载失败，检查服务端日志，已加载的有效定义会保留。撤销时关闭窗口，移走新增文件或恢复原件，再执行 `/neigeengine reload`。恢复原件后重新打开核对，移走文件后确认该 ID 无法再打开。

**布局与兼容。** `align`、`wrap`、`clip` 写在组件上。`font-scale` 也可写在 `sections.ui-text.<id>`，垂直对齐用该处的 `valign`。标签阴影按逐组件 `ui-text`、组件 `shadow`、`ui-text.default-shadow` 的优先顺序取值。含非空 `image-replacements` 的标签为兼容旧布局，未启用 `fit-width` 且使用逐组件 `ui-text` 或继承默认阴影时沿用原版绘制默认阴影。需要图文一起缩放并明确控制阴影时，启用 `fit-width` 并指定 `shadow`。

原生槽、编辑框、滚动和复选框保留专用交互。HUD 共用标签测宽，不自动捕获鼠标。Java Surface 继续自行处理输入和暗幕。新字段在协议版本 1 中均可省略。旧客户端忽略新增样式和关闭键，仍可能把中键和侧键发送为 `right`。区分这些操作前请先升级客户端。

### 其他交互

- `button`、`label`、`item`、`slot` 和配置了客户端动作的组件支持 `click`、`right`、`hover`、`leave`。
- `checkbox` 使用 `checked`/`cancelled`，动作值是 `true` 或 `false`。
- `scroll` 使用 `scroll`，动作值是本次滚动的像素增量。

### 关闭

客户端关闭界面时会发送特殊的 `close` 动作。服务端不从组件 `actions` 中查找它，而是直接关闭当前会话并执行顶层 `actions.close`（也可写作 `close-actions`）。

如果组件 ID 为 `close-button`，当前客户端在发送按钮动作后也会立即关闭本地 Screen；服务端仍会收到按钮动作，并可执行配置的动作列表。

## 7. 服务端变量更新

Java 或 Nashorn 可以调用：

```javascript
guiManager.setVariable(player, "status", "clicked");
```

引擎会：

1. 更新服务端当前 `GuiSession` 的变量 Map；
2. 发送 `update` 消息；
3. 客户端替换变量并重新解析标签和文本框内容；
4. 记录 `gui-variable:<player>:<key>=<value>` 事件。

没有当前 GUI 会话时，更新会被忽略。

## 8. 自适应界面、纹理与动效 {#ui-stage}

想看可点击的例子，可以[下载羽翼工坊](gallery.md#wing-atelier)。九个宝石组件使用同一张灰度 PNG，各自用 `tint` 乘色，移入按钮时三颗宝石一起放大。组件的颜色只改变菜单，试穿由按钮的 `costume` 动作完成。

26.3 和 1.20.1 使用同一份配置。以下示例把 320 × 180 的画布等比居中，并显示一条带缓动的进度条。把 `progress` 从 `0.5` 改为 `0.2` 即可观察变化。

```yaml
# 设计宽度。
width: 320
# 设计高度。
height: 180
# 控制当前界面的变量。
variables:
  # 按实际窗口像素等比居中，保留长宽比。
  ne-fit-screen: "true"
  # 取值为 0 到 1 的比例。
  progress: "0.5"
# 按组件 ID 关联样式。
sections:
  # 逐帧更新的数值。
  ui-motion:
    # 可供多个组件共用的通道。
    channels:
      # 平滑过渡到当前进度。
      fill:
        # 使用插值通道。
        type: smooth
        # 读取同名变量。
        source: progress
        # 过渡时间，单位为毫秒。
        duration-ms: 160
  # 贴图裁切与颜色。
  ui-texture:
    # 对应下面的 bar 组件。
    bar:
      # 保留左侧的可见部分。
      clip: left
      # 使用平滑值作为裁切比例。
      progress: "motion:fill"
      # 乘上浅蓝色。
      tint: "#48D6FF"
# 需要绘制的组件。
components:
  # 使用浅色原版纹理演示裁切。
  bar:
    # 贴图组件。
    type: texture
    # 横坐标。
    x: 80
    # 纵坐标。
    y: 82
    # 完整进度宽度。
    width: 160
    # 高度。
    height: 16
    # 原版雪块纹理。
    path: minecraft:textures/block/snow.png
```

### 坐标与文字

`ne-fit-screen` 以物理窗口尺寸计算缩放。调整游戏的 GUI 缩放后，画布和点击位置依旧对齐。根组件 ID 以 `bg-full-` 开头时作为全屏背景绘制。`sections.ui-entity.foot-ratio` 是预览实体脚底距顶部的比例，默认 `0.94`，限制在 `0.5` 到 `1.15`。超出组件的部分会裁掉。文字见[字体缩放](resource-fonts.md#ui-text)，HUD 见[锚点和图层](overlays.md#ui-hud)。

### 纹理和动效

- `sections.ui-texture.<组件 ID>` 支持 `alpha`、`tint`（`"#RRGGBB"`）、`blend`（`normal`、`add`、`screen`）、偏移 `dx`、`dy` 以及绘制尺寸 `exact-width`、`exact-height`。`client-alpha` 与样式透明度相乘。
- `clip` 选择保留的边 `left`、`right`、`top` 或 `bottom`。`radial` 从十二点方向顺时针展开。`progress` 取 0 到 1，`hide-when-zero` 可在零进度时隐藏整张贴图。`progress`、`alpha`、`dx`、`dy` 可写数值、`var:变量名` 或 `motion:通道名`。`show-if` 支持 `&&` 和比较符，例如 `var:enabled && motion:loss > motion:fill`。
- `ui-motion.channels` 中 `smooth` 平滑跟随 `source` 指定的变量。`trail` 按 `mode` 在 `decrease` 或 `increase` 方向延迟追随，反向立即同步。可读 `.active`、`.target`、`.delta`（最近一次变化方向）、`.delta-alpha` 和 `.delta-offset`。`pulse` 在 `condition-var` 为真时按 `period-ms` 在 `min` 和 `max` 间波动，停用时取 `idle`。
- `ui-motion.components.<组件 ID>` 下的 `open`、`hover`、`leave` 使用 `delay-ms`、`duration-ms` 和 `easing`（如 `linear`、`out-cubic`）控制过渡。`open` 可设 `from-alpha`、`to-alpha`、`from-x`、`to-x` 等，支持 `y`、`scale-x` 和 `scale-y`，`hide-after: true` 会在结束后隐藏组件。悬停和离开从当前显示值过渡到 `to-*`，用 `trigger-by` 指定关联组件。装饰位移与缩放不改变布局热区。

### 透明槽位

设置 `variables.ne-slot-frame: "transparent"` 后，可在 `sections.ui-slots` 中配置 `empty-texture`、`filled-texture`、`focus-texture`、`focus-duration-ms`。`groups` 下按组件 ID 的最长匹配前缀覆盖空槽和有物品的底图。`selected-var` 填变量名，变量值 `0` 到 `8` 分别为 `player_0` 到 `player_8` 叠加 `selected-texture`。`identifier: player_held` 只预览主手物品，不接受取放操作。

`hover-sound` 和 `click-sound` 使用[客户端音效事件](action-reference.md#客户端本地状态)，`hover-sound-cooldown-ms` 和 `click-sound-cooldown-ms` 默认分别为 70 和 120 毫秒。

`drop-on-outside` 默认关闭。开启后，普通界面中手持光标物品点击空白区域会触发丢弃。未设 `drop-command` 时左键丢整组、右键丢一个。指定命令后由玩家发送该命令，服务端仍需检查权限和物品。只在测试服使用临时物品验证。

## 9. 常见配置错误

- `title`、`width` 等顶层字段多缩进一级，导致整个 YAML 无法解析。
- `components` 下的组件键没有缩进到 `components` 的子级。
- `actions` 写成字符串以外的复杂结构，但没有按 NeigeItems 动作格式组织。
- `item` 使用客户端不存在的物品 ID；此时物品显示为空。
- 修改后只执行 reload，却没有关闭并重新打开已有 GUI。
