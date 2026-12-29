# 客户端协议

## 1. 协议定位

1.7.0 在握手中增加布尔字段 `scene-placement-v1`，缺省为关。服务端只向本次连接已声明支持的玩家发送带 `instance` UUID 的 `play-effect` 和 `stop-effect`。实例标识与预设 ID 一起定位[单次播放](effects.md#scene-placement)，独立于原有能力位和普通同名效果。

协议采用“服务端权威、客户端渲染”的模型：

```text
服务端 YAML
    │
    ▼
GuiDefinition / GuiSession
    │  neigeengine:main
    ▼
NeoForge CustomPacketPayload 或 Forge 重组后的 GuiPacket
    │
    ▼
client.gui.GuiScreen + `client.action.ActionManager`
    │  neigeengine:action
    ▼
服务端会话和动作校验
```

服务端插件和客户端 Mod 使用相同的引擎命名空间：

```text
neigeengine:main    服务端 → 客户端 GUI 消息
neigeengine:action  客户端 → 服务端 GUI 动作
```

两套游戏版本在各自连接内使用相同的引擎消息定义。26.3 由 NeoForge 收发自定义载荷，1.20.1 在注册通道后由 Forge 的 `ClientBootstrap` 接收。直连和 Velocity 均以玩家当前后端为准，不转换原版游戏协议。客户端是否支持某项消息看本次协商结果。不要从游戏版本推断能力。

### 1.20.1 经代理切服

Velocity 可以在同一条客户端连接上再次发送登录包。Forge 47.4.1 在上报频道前安装网络过滤器，重复添加 `forge:vanilla_filter` 会抛出异常，中断这一次频道注册。`ConnectionFilterMixin` 只在同一条连接已经有同名、同类过滤器时复用它。新连接照常安装，同名但类型不同的冲突仍会报告。不要在转服时清空管线，也不要用重启客户端来验证切服。

在后端分别观察玩家离开和到达，再检查新的 `client-link`、`client-report` 和一项实际交互。即使玩家已经能走动，仍需核对频道注册是否完成。复现见[测试与排障](testing-and-troubleshooting.md)。

## 2. 消息封装

服务端和客户端共享两个字符串字段和一个二进制字段：

```text
kind
gui-id
data: compact NBT-like compound bytes
```

字符串使用 UTF-8，前面带 VarInt 字节长度；`data` 同样使用 VarInt 长度。`GuiPacket` 对 `data` 字节数组的编解码限制为 8 MiB。这是编解码边界，实际下行仍须满足更小的传输上限，长度非法、NBT 嵌套过深或数据截断会被拒绝。`common` 模块的 `NbtCodec` 还提供 GZIP 辅助方法，后续需要压缩时无需改变 GUI 数据模型。

`GuiData`、`GuiComponentData` 和 `GuiOverlayData` 负责默认值恢复；编码时会省略默认值，例如组件的 `x: 0`、`loop: true`、空 `client-actions` 和普通 GUI 的默认尺寸。配置中的 YAML 注释不会被解析进数据树，服务端动作也不会进入客户端包。

1.20.1 的 `PluginFrames` 允许完整下行消息最多 1 MiB。32766 字节以内直接发送，超过时切分为 24 KiB 的片段，带编号、总长和偏移。按序重组后再交给同一解码器，断开时清空。资源文件会先拆成独立的资源消息。

26.3 客户端侧使用 NeoForge `CustomPacketPayload` 和 `StreamCodec` 注册；服务端侧通过 Bukkit plugin message 收发同一字节体。

## 3. 服务端到客户端

### 按键与场景协商

1. `client-link` 发出新的 revision、服务端版本和预期清单指纹。客户端立即撤销旧会话的按键与场景。手动资源模式用空指纹，自动模式等待指定清单补齐、资源重载完成且加载遮罩消失。迟到的旧重载结果无法确认新清单。
2. `client-report` 带回 revision、协议号 1、三段 Mod 版本、已加载资源的整数版本、清单指纹、失败标志和能力位。按键和场景两位必须同时存在，其他能力按位判断。服务端只接受当前玩家、本次配置和当前清单的回报。回报用于表现层兼容判断，不能替代权限、业务校验或本机设备授权。
3. 服务端拒绝时用 `client-status` 返回原因。成功时 `effect-data` 下发公开预设、按键、改键许可和配置组。随后 `key-input` 带绑定 ID、按下状态和 revision。服务端扩展可用 `plugin.getEffects().link(player)` 查看当前状态。已就绪的会话忽略重复回报。

| 状态 | 处理 |
| --- | --- |
| waiting / no-response | 等待 400 刻超时后会收到 `client-status`。确认 Mod 和资源加载后执行 `/neigeengine resources refresh` 开始新一轮，见[连接状态与监听卸载](lifecycle.md) |
| invalid-version / protocol-mismatch / missing-features / client-outdated | 核对构件版本、协议与能力位 |
| manifest-mismatch / resource-error | 核对资源限流、文件和已加载清单，恢复后刷新 |
| resource-outdated | 更新实际加载的资源包版本后刷新 |
| ready | 已下发按键和场景配置 |

### 基础能力速查

在 `ClientCapabilities` 中查常量。下表为 `capabilities` 的前 24 位。其余七位分列于下文的输入、订阅、语音、自动模型、武器动作和定位器轨迹。询问当前玩家能否使用功能时，先看 `link.ready()`，再用 `link.supports(ClientCapabilities.CAMERA)` 等调用。不要用整值相等判断，也不要把扩展字段的位值传到这个方法。

| 功能 | 常量 | 位值 |
| --- | --- | ---: |
| [按键](key-sequences.md) | `KEYS` | 1 |
| [场景预设](effects.md) | `SCENES` | 2 |
| [玩家改键](key-sequences.md) | `REMAP` | 4 |
| [实体外观](living-models.md) | `ENTITY_MODEL` | 8 |
| [物品外观](item-models.md) | `ITEM_MODELS` | 16 |
| [步行导航](navigation.md) | `NAVIGATION` | 32 |
| [镜头](camera.md) | `CAMERA` | 64 |
| [世界运动与轨迹](trails.md) | `WORLD_MOTION` | 128 |
| [事件](events.md) | `EVENTS` | 256 |
| [世界地图](map.md) | `WORLD_MAP` | 512 |
| [语音](voice.md) | `VOICE` | 1024 |
| [环境](environment.md) | `ENVIRONMENT` | 2048 |
| [屏幕效果](screenfx.md) | `SCREEN_EFFECTS` | 4096 |
| [动画分层](living-models.md) | `ANIMATION_LAYERS` | 8192 |
| [方块模型替换](item-models.md) | `BLOCK_REPLACEMENT` | 16384 |
| [天空与后处理](sky-render.md) | `SKY_RENDER` | 32768 |
| [语音频道](voice.md) | `VOICE_GROUPS` | 65536 |
| [自定义图片地图](image-map.md) | `IMAGE_MAP` | 131072 |
| [GUI血条](health-bars.md) | `HEALTH_GUI` | 262144 |
| [物品组件](item-matching-audit.md) | `ITEM_COMPONENTS` | 524288 |
| [客户端节点](client-nodes.md) | `CLIENT_NODES` | 1048576 |
| [物品匹配表达式](item-matching-audit.md) | `ITEM_RULES` | 2097152 |
| [实体匹配表达式](entity-rules.md) | `ENTITY_RULES` | 4194304 |
| [实体扩展条件](entity-rules.md) | `ENTITY_PREDICATES` | 8388608 |

### 输入、订阅和语音列表

| 能力 | 数值 | 未协商时的处理 |
| --- | --- | --- |
| `GUI_INPUTS` | 134217728 | 原单行单框可打开。需要多个框、多行或 `max-length` 的表单保留原会话并提示更新 |
| `KEY_SEQUENCES` | 268435456 | 跳过鼠标、组合及限时序列。服务端不执行这些绑定 ID |
| `EVENT_UNLOAD` | 536870912 | 整条跳过需要 `unload-actions` 的监听，普通监听照常下发 |
| `VOICE_GROUP_UPDATES` | 1073741824 | 旧端只接收初始名单。服务端仍复核加入和已入组的权限 |

### 扩展能力

协议号为 1。`client-report` 使用 `capabilities` 的 31 个非符号位声明基础能力，使用可选的 `capabilities-extra` 整数字段声明扩展能力。两个字段分别判断，不能合并计算。

| 扩展能力 | 扩展字段内的位值 | 用途 |
| --- | --- | --- |
| `WORLD_GIF_FACING` | 1 | 世界 GIF 固定朝向 |
| `BLOCK_ANIMATION` | 2 | 切换或重置现有方块模型的动作，需同时支持基础能力 `ITEM_MODELS` |
| `CUSTOM_BLOCK_MODELS` | 4 | 按区块同步自定义方块模型，需同时支持 `ITEM_MODELS`，遮罩还需 `BLOCK_REPLACEMENT` |
| `CUSTOM_BLOCK_SPEED` | 8 | 已登记石头的变速采集。独立于物品外观、方块模型和网格替换 |
| `NAVIGATION_STYLES` | 16 | 导航样式目录和指令中的样式 ID，需同时支持基础能力 `NAVIGATION` |
| `COSTUME_LAYERS` | 32 | [自定义时装槽与骨骼染色](item-models.md)，需同时支持基础能力 `ITEM_MODELS` |
| `PLAYER_CONTROLLERS` | 64 | [玩家轮盘动作与远端飞行状态](living-models.md)，需同时支持基础能力 `ENTITY_MODEL` |
| `PLAYER_WEAPON_ACTIONS` | 128 | 玩家武器蓄力、松弦与取消的视觉事件，需同时支持 `WEAPON_ANIMATIONS`、`ENTITY_MODEL`、`ITEM_COMPONENTS` 和 `ITEM_RULES` |

服务端只接受扩展字段的 NBT `INT` 类型，缺失、负数或其他类型均按 0 处理。未知位被忽略，同一正数中已知的位继续有效。基础协商未通过时，扩展能力为 0。未报告扩展字段时仍能使用已协商的基础能力。

附属插件先检查当前连接已就绪并支持 `link.supports(ClientCapabilities.WORLD_MOTION)`，再用 `plugin.getEffects().supportsExtra(player, ClientCapabilities.WORLD_GIF_FACING)` 查询固定朝向。两者都支持才能收到或播放固定动图。扩展查询值必须为正数，同时指定多个位时要求全部受支持。`ClientLink` 保留原四个记录分量、构造和访问器。`link.supports(...)` 只查询原字段，其中 1 表示按键。

扩展能力存放在玩家当前会话中。就绪前、离开后或传入旧玩家对象时，Java 接口 `plugin.getEffects().extraCapabilities(player)` 返回 0，`supportsExtra` 返回 false。两种查询均可异步读取快照。执行玩家操作前，应在玩家所属线程重新确认当前会话。服务端诊断 `/state` 通过 `client-link.capabilities-extra` 展示扩展位，无会话时 `client-link` 为空对象。

### 导航样式

双端启用全部扩展时，扩展值为 255。服务端在玩家就绪且同时支持基础导航和样式时，才会在 `effect-data/effects` 中附上非空的 `navigations`。目录按样式 ID 索引，每项为一个 `COMPOUND`。目录最多 128 项，单独编码最多 64 KiB。

| 字段 | NBT 类型 | 含义 |
| --- | --- | --- |
| `arrow`、`ground-line` | BYTE | 两项均必填，取 0 或 1，至少开启一种指引 |
| `pointing` | STRING | 开启箭头时必填，`target` 指向目标，`turn` 指向转弯点。关闭时省略 |
| `model` | STRING | 可选。开启箭头时可引用同批次的模型预设，省略时使用内置箭头 |

服务端按每位玩家完整的 `effect-data` 消息核对 1 MiB 下行上限，计算时包含消息头。若附加目录后超限，该玩家收到原有消息，本次会话按默认样式导航。每批配置首次出现超限时，服务端会记录警告。可减少下发的预设或样式数量后重载。

两端 Action 都支持 `navigate-style: guide ~8 ~ ~ 2`。服务端附属可在玩家所属线程调用 `plugin.getEffects().navigate(player, "~8 ~ ~ 2", "guide")`。返回 true 表示已发出指令。样式 ID 必须在当前配置中存在，未知 ID 和无效目标不会替换现有路线。停止导航仍用 `navigate: stop` 或原两参数接口。

网络指令始终为 `navigate/effects`，保留字符串 `revision` 和原始目标字符串 `command`。只有指定样式且本次已下发目录时，才增加字符串 `style`。旧端仍收到原来的目标指令。若希望旧端也能触发样式导航，请使用服务端 Action，旧端本地只识别原 `navigate`。

客户端只在当前会话内查找样式。显式提供的样式无效、目录缺失或批次不符时忽略指令。切换世界清除当前路线并保留会话目录。资源刷新重新读取箭头模型，重新协商或离开时同时清除路线和目录。

### 方块模型动作

未声明方块动作能力的客户端可接收普通方块展示，但不会收到切换动作的指令。

服务端向单个观察者发送 `block-animation`，目标为 `effects`。载荷包含当前配置 `revision`、观察者当前世界的 `dimension`、整数坐标 `x`、`y`、`z` 和 `clip`。三个坐标均为 NBT `INT`，其余均为 `STRING`。`clip` 为空字符串表示重置为模型预设动作。缺少字段、类型不符、配置批次或世界不符时忽略。

只操作客户端已加载坐标上的现有模型，不能借此创建模型、加载区块或改变世界。客户端本地 Action 与网络指令共用[坐标动作](item-models.md)处理逻辑。

### 自定义方块模型快照

服务端只向支持自动方块模型的客户端发送快照。手工方块模型和动作分别判断。模型显示不改变原版方块、碰撞和交互。

服务端按观察者发送 `block-model-snapshot`，目标为 `effects`。发送方在 `BlockModelSnapshot.data()` 的结果中附加当前会话的 `revision` 字符串，接收方先验证批次，再用 `BlockModelSnapshot.read(data, dimension)` 检查维度和内容。缺字段、类型错误或任一条目无效时忽略整包，保留原有显示。

| 字段 | NBT 类型 | 含义 |
| --- | --- | --- |
| `dimension` | STRING | 当前世界的维度标识 |
| `chunk-x`、`chunk-z` | INT | 区块坐标，等于绝对方块坐标右移 4 位，负坐标同样适用 |
| `sequence` | LONG | 正序列号。同一会话、维度和区块内只接受比上次更新的值 |
| `entries` | LIST | 至多 128 个 COMPOUND，构成该区块完整的自动模型列表。空列表清除显示并保留最新序列号 |
| `x`、`y`、`z` | INT | 条目的绝对坐标。水平范围为 -30000000 至 29999999，Y 为 -2032 至 2031，双端还需核对当前世界实际高度 |
| `instance-msb`、`instance-lsb` | LONG | 实例 UUID 的高、低 64 位。同一快照中坐标和实例 UUID 均不得重复 |
| `model` | STRING | 模型 ID，长度 1 至 128 个 UTF-16 单元。禁止空白、控制字符、未配对代理项和保留字 `restore` |
| `replace` | BYTE | 0 为叠加，1 为遮罩原版模型 |

快照不能拆成多条独立的同区块更新，后一条会替换前一条。发送前按 `MAX_ENTRIES` 限制条目数，超限时不要发送截断的 NBT。按 32767 字符的合法维度标识、36 字符的会话 UUID 和 128 条最长中文模型 ID 计算，完整消息为 92949 字节，低于 26.3 和 Velocity 默认的 1 MiB 下行上限。

### 按实例采集

速度快照和采集消息的目标都是 `effects`，附加当前会话的 `revision`。服务端不向旧端发送这两种消息。原速石头沿用原版流程。

- `block-speed-snapshot` 使用与模型快照相同的维度、区块、正序列号和条目列表。每条仅含绝对坐标和实例 UUID 两个 LONG 分量，最多 128 条。空表撤回本区块的速度登记，不撤销模型。维度标识限制为 32000 个 ASCII 字符，给上行消息的封装预留空间。
- `block-dig` 传递维度、坐标、实例 UUID、正 LONG `attempt`、非负 INT `step`、STRING `phase` 及 DOUBLE `progress`。新起手分配递增的尝试序号，只有服务端决定步数和进度。客户端只接受当前尝试的响应。
- 客户端以第 0 步 `HOLD` 表达起手意图。服务端还必须收到同一玩家的有效原版起手，随后发送 `START`。服务端以 `PROGRESS` 通知样本步和进度，客户端持续按住时用新收到的步数回复 `HOLD`。满进度时服务端发 `READY`，客户端仍对准且持续按住才回同一步 `FINISH`。提前释放发 `ABORT`。服务端用 `END` 关闭本次尝试，是否真的采集成功由世界状态和原版事件决定。

原版起手和第 0 步 `HOLD` 可以按任一顺序到达。两者最多相隔三个玩家刻，按实际接收刻判断，配对前不计进度。取消或拒绝时若仍有可能收到迟到的起手，服务端会在同一坐标保守拒绝三刻。连续拒绝不会将这个窗口不断延长。

### 实体外观、武器动作和定位器拖尾

支持外观替换的客户端可收到 `entity-model` 消息，包含当前 revision、目标 UUID 和[模型命令](living-models.md)。每次切换配置或离开服务器都会撤销已下发的外观。此通道不接受客户端请求替换其他玩家的外观。

`PLAYER_CONTROLLERS` 复用上述通道。`emote` 接受一个最长 128 字符的动作名，省略名称表示取消。`flight` 接受两个独立的 `0` 或 `1`，分别表示正在飞行和拥有飞行权限。服务器只向已协商基础和扩展能力的观察者发送。两条命令都只影响模型表现。

以下可选能力沿用协议号 1。旧客户端继续使用原有功能。每次新会话通过 `effect-data` 发送当前可用的完整配置，缺少的规则集按空集处理。

| 新能力位 | 还需协商的能力 | 下发内容 |
| --- | --- | --- |
| `ENTITY_MODELS_AUTO`（16777216） | `ENTITY_MODEL`、`ENTITY_RULES`、`ENTITY_PREDICATES` | `entity-models` 和 `model-entity-conditions` |
| `WEAPON_ANIMATIONS`（33554432） | `ENTITY_MODEL`、`ITEM_COMPONENTS`、`ITEM_RULES` | `weapon-animations`，指定骨骼的条目还要求 `ANIMATION_LAYERS` |
| `PLAYER_WEAPON_ACTIONS`（128） | `WEAPON_ANIMATIONS`、`ENTITY_MODEL`、`ITEM_COMPONENTS`、`ITEM_RULES` | `weapon-actions` 和武器动作事件 |
| `LOCATOR_TRAILS`（67108864） | `WORLD_MOTION` | `presets` 中带有 `locator` 的拖尾预设 |

自动外观规则以 `entity-models/` 的条目 ID 为键。每项只传模型预设名 `model`、整数 `priority`、内联 `entity-condition` 与表达式 `rule`，后两项中未配置的字段省略。服务器与血条共用同一批实体条件，`model-entity-conditions` 只携带启用的模型规则引用的条件。自动外观独立于血条能力。优先级范围为 0 到 1024，数值大的优先，同级按 ID 升序选择。手动指定外观优先。最多启用 128 条，规则和所引用的条件合计不超过 128 KiB。

武器动作沿用[物品匹配](item-matching-audit.md)的 `item-condition` 和 `rule`。同一模型按优先级降序下发，同级保留配置顺序。条目包含模型预设名、可选的骨骼名、手别 `main`、`off` 或 `any`，以及 `attack` 或 `use` 动作名。独立的一次性动作规则在 `weapon-actions` 中使用 `strike`、`charge` 和 `release`，可选引用 `strike-trail` 和 `projectile-trail` 轨迹预设。战斗按键、连招和服务端动作仍由服务端执行。

带有 `PLAYER_WEAPON_ACTIONS` 时，服务端在 `effects` 通道向本人及符合条件的跟踪者发送 `weapon-action`。指令包含当前 `revision`、目标玩家 UUID、正序列号 `sequence`、`charge`、`release` 或 `cancel` 阶段、`main` 或 `off` 手别及物品注册 ID。松弦消息可带服务端实际创建的投射物 UUID。客户端只接受当前批次、目标匹配且序号更新的指令。松弦、取消或状态超时会结束蓄力。取消只发给已收到对应蓄力动作的观察者。这些指令只描述外观，不请求或决定射击和伤害。

定位器拖尾沿用 `play-effect` 消息。绑定到指定实体时传入目标 UUID 字段 `target`。缺少定位器拖尾能力时，服务端过滤相应预设并拒绝播放，普通拖尾仍按原能力判断。

### 物品和方块外观

客户端声明 `ITEM_MODELS`（16）后，服务端根据本次连接协商的能力选择一份[外观规则](item-models.md)。同时支持 `ITEM_COMPONENTS`（524288）和 `ITEM_RULES`（2097152）时，`effect-data.item-model-rules` 按配置顺序提供全部启用的规则。每个视角独立选取第一次命中。普通条目的 ID 只用于标识，`this` 表示本条内联条件。

其他支持物品模型的客户端通过 `effect-data.item-models` 接收可兼容的旧材质映射和手动时装。需要新材质判断的旧映射会被过滤。缺少组件能力时，还会过滤依赖组件和无色文本的规则，包括表达式取反或间接引用这些条件的条目。

`costume` 下发 revision、target 和 command。设置时装前，服务端从该连接已下发的列表核对 ID 和装备部位。`block-model` 只需 revision 和含三个整数坐标的 command。两者均为单向表现控制，不改变装备和世界数据。客户端不支持物品模型时不下发对应规则和命令。

声明 `BLOCK_REPLACEMENT`（16384）和 `ITEM_MODELS` 的客户端还接受 `block-model` 的 `<预设> <x> <y> <z> replace`，按当前观察者会话隐藏原版方块网格。保留四段式叠加和 restore 命令，restore 不带 replace。

### 地图、血条和节点

- `WORLD_MAP` 决定是否下发地图。协商 `IMAGE_MAP` 后，`effect-data` 和 `map-data` 可携带图片资源 ID、比例与偏移。图片使用现有资源通道。校准界面与提交共用 `map-align`，结果通过 `map-align-result` 返回。服务端在提交时重新检查权限、玩家、世界、会话与配置文件，写入成功后通过 `map-image` 同步坐标。见[图片地图](image-map.md)。
- 协商 `HEALTH_GUI` 后，`effect-data.health-bars` 提供[头顶与首领血条](health-bars.md)。客户端用实体的同步生命值更新普通 GUI 变量，服务端不接受客户端上报的生命值。
  - 仅支持旧血条的客户端接收能无损转换为名称或类型并集的规则，不下发命名条件。
  - 同时支持 `ENTITY_RULES`时，可携带内联 `entity-condition` 和字符串 `rule`，支持 `names`、`entity-types` 和生命值的 `min`、`max` 范围。
  - 在此基础上支持 `ENTITY_PREDICATES`时，才接收使用 `name`、`entity-type`、`category`、`ignore-color` 或扩展数值表达式的规则。
  - 内联或引用的条件有任意一项不兼容时，整条血条规则跳过，包括取反和短路分支。`effect-data.entity-conditions` 只包含本次实际下发的规则所引用的命名条件。
- 协商 `CLIENT_NODES` 后，`effect-data.client-nodes` 只发送启用的[客户端节点](client-nodes.md)。重载或切服时替换整批节点。服务端的 `papi/` 和 `server-nodes/` 不下发。

### `voice`

只有协商 VOICE（1024）并启用服务端语音时才允许加入。另有 VOICE_GROUPS（65536）时，`effect-data.voice-groups` 仅包含当前玩家可见的频道 ID。[玩家条件](server-configuration.md#玩家条件)和人数上限保留在服务端。加入时和加入后每刻均在玩家所属线程复核条件。未协商频道能力时沿用附近语音。

同时具备 VOICE_GROUP_UPDATES（1073741824）时，每 20 个玩家刻重查频道列表。仅在变化时下发 `voice-groups`，包含本次 `revision` 和完整的 `voice-groups` 复合标签，键为可见频道 ID，值为真。空标签清空自选项。客户端按 ID 保留仍有效的选择，忽略过期会话。频道消失时释放对应授权，恢复后不自动加入。旧端仍在服务端执行逐刻撤权。

语音消息的 guiId 为本次协商 revision，正文为类型字节、两个大端 64 位整数（会籍编号、递增序号）和可选内容。原有 1 到 6 分别表示加入附近、退出、静音、解除静音、音频帧和服务端确认。频道加入使用类型 7，在 17 字节头部后附 1 至 32 字节 ASCII 频道 ID。类型 8 是服务端拒绝或撤回会籍，只有头部。每次加入都以新序号作为会籍编号，切换前先退出。所有音频帧仍为 1600 字节 PCM，不携带可改变目标频道的字段。详见[语音授权与频道](voice.md)。

### `open`

打开或替换当前 GUI：

服务端把界面拆成两部分。静态部分只包含精简后的公开定义，动态部分每次打开时从当前玩家的实例取值。GUI、HUD 和世界投影使用相同的缓存逻辑。

```text
{ id, session, definition-hash, definition?, variables?, slots?, overlay? }
```

加入和 reload 时，服务端在 `interface-data` 中附带 `definition-hashes`。客户端仅确认已在内存中或从 `neige-engine/gui-cache/<SHA-256>.nbt` 读出并校验通过的哈希。服务端尚未收到 `gui-cached` 确认时，打开包带上定义字节。命中时只传哈希和动态部分。内容变化后使用新哈希，损坏的文件不会得到确认。变量、槽位、投影位置和实例 ID 不进入磁盘缓存。背包等原版界面覆盖映射与 tooltip 映射仍随各自的消息发送。

客户端合并两部分后创建 `client.gui.GuiScreen`，并把每个组件的 `client-actions` 编译为客户端动作链。组件 Map 在服务端转换为数组，数组顺序就是客户端的绘制顺序。服务端动作不会下发到这个字段。`canvas` 的 `relative-parts` 和 `scroll` 的 `scrollable-parts` 会展开为数组，子组件通过 `parent` 和带 `$` 的组件 ID 保留层级。

普通 GUI、HUD、世界投影打开时会带上本次实例的 `session`。客户端动作和 post 都回传该字段，服务端核对玩家、界面或投影 ID 及实例。没有实例标识的旧版客户端需要同步更新。相同 ID 重新打开后，旧实例的延迟动作不再作用于新实例。客户端在 30 秒内未收到 post 响应时结束等待并释放请求。

组件没有 `refresh` 标签时继承界面策略。显式配置 `refresh: frame` 会发送一个空的 `refresh` 复合标签，用来覆盖外层的慢刷新策略。

### `update`

更新包发送实例 ID、更新序号、变量和可选的槽位快照。

```text
{
  "session": "...",
  "update-sequence": 1,
  "status": "clicked",
  "clicks": "1"
}
```

客户端替换变量，并重新解析标签、按钮文本和文本框初始表达式。

### `close`

关闭指定 GUI：

```text
{ "session": "..." }
```

只有当前 Screen 的 GUI ID 与消息 GUI ID 一致，且消息带有 session 时 session 也一致，客户端才会关闭该 Screen。没有 session 的旧 close 包按兼容模式处理。

### `tooltip-data`

服务端在玩家加入和 reload 后发送物品提示。新规则按配置顺序写入 `item-rules`，键为条目标识，值包含精简的 `GuiData`、内联 `item-condition` 和表达式 `rule`。命名条件仍从 `conditions` 与 `component-conditions` 读取。此消息可先于能力协商到达，旧客户端忽略整个 `item-rules`，避免将条目标识误作材质。

旧配置继续使用 `mappings` 和 `component-mappings`。旧客户端会用材质的多种名称重复测试，可能让取反条件误命中。依赖单一大写材质名的旧映射改放在 `material-mappings`，仅由支持该判断的客户端加载。

客户端接收时编译新规则，在相应加载器的 `RenderTooltipEvent.Pre` 阶段按顺序选择首个命中项。一次悬停匹配共用同一个物品视图，按需读取名称、描述与组件。新规则均未命中时，才查找旧材质映射和旧 `*` 回退。命中后取消原版提示并复用 GUI 组件树与 Evaluator 绘制。未命中时保留原版提示。消息不包含 YAML 注释或服务端动作，也不建立 GUI 会话或点击协议。

### `interface-data`

服务端在玩家加入和 reload 后发送原版界面覆盖映射。每个映射值是带有 `target` 和 `refresh` 字段的精简 `GuiData`。客户端对 `esc`、`inventory`、`chest` 和 `screen` 监听 `ScreenEvent.Opening` 并替换目标 Screen；`tab` 在 NeoForge GUI layer 中覆盖原版玩家列表。原界面不会把服务端权限交给客户端，客户端只保存用于 Node 查询的只读快照。

chat、furnace、death、loading 保留原版 Screen 并在其绘制后追加装饰。hotbar 仅在快捷栏层绘制后追加信息。组件 values 可含 layout、fill、hover-fill 和 checked-fill。共享模板只在服务端展开。

开启 [`target.replace`](native-gui.md) 时，以上五类的线协议目标类型分别为 `replace-chat`、`replace-furnace`、`replace-death`、`replace-loading`、`replace-hotbar`。旧客户端忽略这些未知目标，其余映射照常匹配。新客户端解码为原类型及替换标记。原生熔炉沿用容器协议，复活按钮沿用原版回调，这两项都无需新增引擎动作包。

### 客户端接收确认

客户端收到 `open`、`hud-open`、`world-open`、`close` 或 `overlay-close` 后，会通过 `neigeengine:action` 回传一个 `kind=ack` 的确认包，数据只包含原消息类型和脱敏后的 session 关联信息。服务端据此停止对应消息的有界重试；未收到确认时最多发送有限次数，仍不会无限重发。`payload-ack:*` 事件和客户端 `neige-network.actions` 可用于区分“服务端未发送”“连接已断开”和“包已发送但客户端处理器未收到”。

### `resource-manifest` / `resource-data`

资源包刷新期间播放器暂停取帧。成功刷新后，下一次绘制会释放旧解码任务和动态纹理，再从新资源包打开媒体。相同路径下的内容变化也会重新加载，不需要关闭 GUI。

资源同步也复用 `neigeengine:main`。服务端发送包含逐文件 SHA-256 和可选包哈希的清单；客户端保留包摘要并以逐文件哈希作最终一致性校验，只回传缺失或哈希不一致的 `resource-request`，因此同一资源不会重复下载。资源数据按 256 KiB 分块发送，客户端校验完整文件哈希后原子写入持久目录，并把 `assets/neigeengine/` 下的文件作为 `neigeengine:` 客户端资源包提供给 GUI 和媒体组件。`resource-limit` 表示自动请求被服务端窗口限流；插件主动 API 不走该限制。Velocity 必须安装 `proxy-plugin` 并注册两个引擎 channel，否则未知 plugin message 可能走延迟 generic 转发，在连续 GUI 流程中造成投递超时。

## 4. 客户端到服务端

客户端动作消息的 `kind` 为 `action`，`data` 是 NBT compound：

```text
{
  "session": "...",
  "component": "action-button",
  "action": "click",
  "value": ""
}
```

文本框示例：

```text
{
  "session": "...",
  "component": "input",
  "action": "change",
  "value": "玩家输入的文本"
}
```

服务端收到后按以下顺序处理：

1. 验证当前玩家有 GUI 会话；
2. 验证消息中的 GUI ID 等于当前会话；
3. 要求 `session` 非空且与当前实例一致；
4. 读取 `component`、`action` 和 `value`；
5. 对特殊动作 `close` 关闭会话；
6. 对带 `slot-interaction=true` 的 `slot` 组件，根据服务端配置重新解析映射目标并处理交互；消息中的 `identifier` 只用于兼容和诊断，不作为权威目标；
7. 查找组件和已编译动作；
8. 通过 NeigeItems 执行动作。

未知 GUI、组件或动作会被忽略，不会让客户端直接执行服务端命令。

### `post` 请求/响应

客户端动作和 Nashorn 都可以通过 `post(channel, input)` 调用服务端处理器。请求使用同一条
`neigeengine:action` 通道，`kind=post`。请求包含唯一 `request-id`、`gui-id`、`session`、通道名和 `input` compound。

```javascript
post("test_channel", { name: "test" }).then(function (output) {
    print(output.result)
})
```

服务端当前 GUI YAML 的 `post` 节点（旧 `handlers` 节点仍兼容）是命名处理器。每个处理器以 NeigeItems
ActionContext 的 `input`、`output` Map 为参数，并额外带有当前 GUI 实例；条件成立执行 `actions`，否则执行 `deny`。动作链
完成后服务端发送 `kind=post-response`，客户端 Future 才会完成。`set-output`、
`set-output-int`、`set-output-long` 和 `set-output-double` 用于写入返回 Map；`<input::key>`
和 `<output::key>` 节点可用于动作文本。

```yaml
# 当前 GUI 的 post 处理器集合。
post:
  # 客户端调用的通道名。
  test_channel:
    # 输入条件。
    condition: 'input.name == "test"'
    # 成功分支。
    actions:
      - 'set-output: result 1'
    # 拒绝分支。
    deny:
      - 'set-output: result 2'
```

## 5. 客户端动作执行

点击按钮、复选框、物品/槽位或其他配置了客户端动作的组件，以及文本框变化、滚动和悬浮事件发生时，客户端先执行该组件的本地动作链，再发送 `neigeengine:action` 消息。客户端动作返回 `false` 时停止本地链，但不会改变服务端消息的权限校验。复选框本地状态和滚动偏移也会在客户端先更新。

本地 ActionManager 调度客户端动作，界面操作在客户端线程执行。两个 Mod 都用独立类加载器加载 `neigeengine-runtime/relocated-nashorn.jar`（改版 Nashorn 15.11.10）。脚本只获得 `client`、GUI ID、组件 ID、动作名、输入值和本地变量快照，不能访问 Bukkit、Player、服务端动作管理器或服务端命令。

客户端状态接口会额外暴露 `client-variables`、`hidden-components` 和 `client-events`，用于自动化测试观察纯客户端变更。这些字段只是客户端状态，不代表服务端已经接受任何业务操作。

## 6. 客户端绘制和输入边界

- GUI 会在屏幕中央绘制。
- `texture` 有 `path` 时加载客户端资源；缺少资源或使用暂不支持的网络/Base64 路径时回退为颜色块。
- `color` 支持纯色和渐变色；`frame` 按 `hz` 循环绘制 `frames`，`gif` 读取资源 GIF 并缓存解码帧，二进制资源仍由客户端资源包提供。
- `label`、`button` 的文本使用 `<key>`/`<var::key>` Evaluator/Node 解析；`${key}` 会按普通文本保留。
- 没有 `identifier` 的 `slot` 只根据客户端物品注册表绘制展示物品，不与玩家背包交互。
- 有 `identifier` 的 `slot` 使用服务端下发的 `slots` 快照显示物品，并支持左键、右键和 Shift 点击；客户端不会直接修改玩家背包或持久化槽位。
- `item` 只根据客户端物品注册表绘制展示物品，不与玩家背包交互。
- `checkbox` 支持本地状态和同组互斥，不会代替服务端权限校验。
- `canvas`/`scroll` 支持嵌套和相对坐标；`scroll` 子组件在视口内裁剪。服务端也接受 数字类型 `0`–`11`，并在协议中规范化为字符串类型。
- `entity` 使用客户端可见的本地玩家、其它可见玩家或客户端创建的原版实体进行预览；`display-name`、朝向、缩放和跟随鼠标均为客户端显示属性。
- `label.image-replacements` 使用 NeigeItems 风格的多字符串搜索，匹配不重叠且长字符串优先；图片仍只从客户端资源加载。
- GUI 的 `refresh` 只控制 Evaluator 缓存失效，绘制仍每帧执行；组件可以单独配置 `never`、`tick`、
  `tick-cooldown`、`frame` 或 `frame-cooldown`，未配置时继承 GUI 策略；`update` 始终强制失效当前缓存。
- 客户端动作 `sync`、`async` 和 `delay` 会改变后续动作的执行调度；动作的 `eval` 始终返回
  `CompletableFuture<ActionResult>`，动作链按 Future 完成顺序串行推进。`client-translate`、
  `client-scale`、`client-rotate`、`client-alpha` 和 `client-reset-transform` 只修改本地组件显示状态。
- `button` 当前处理左键 `click` 和其他鼠标键 `right`。
- 槽位点击消息额外包含 `slot-interaction`、`identifier` 和 `shift` 字段；服务端会在玩家线程/区域线程重新解析槽位并在成功后发送 `update` 的 `slots` 快照。
- 槽位拖拽使用 `action=drag`，并携带 `drag-button` 与 `components` 字符串列表；服务端只接受当前 GUI 中已声明、可交互且能解析的映射槽位，并按左键平均分配或右键逐槽分配游标物品。
- 数字键交换使用 `action=number-key`，并携带 `hotbar-slot`（0 到 8）；服务端在映射槽位与玩家快捷栏之间执行权威交换，不直接信任客户端提供的 identifier。
- [输入组件](gui-inputs.md)各有独立编辑状态，`change` 携带目标组件 ID。多字段表单可在提交时用 `post` 一次上传选定字段。
- [GUI 变量](gui-sync.md)在同刻合并。点击与 post 前刷新当前实例，打开包未确认时按该会话最新状态补发。
- Screen 关闭时发送空组件 ID 的 `close` 动作。
- Tooltip 命中时，客户端使用原版 tooltip 锚点并按屏幕边界自适应位置；`tooltip-*` 与 `tipX/tipY/tipW/tipH` 变量由客户端注入。
- 客户端资源目录为当前 `gameDirectory/neige-engine/resources`，关闭客户端不会删除；`gameDirectory/neige-engine/dev-resources` 是开发者可直接放入文件的目录，执行 `/neigeengine resources refresh` 时会把其中的文件导入 `neigeengine:` 命名空间并重新请求清单。自动同步请求受服务端窗口限流，主动 API 下发不受限。

客户端 Mod 中的 `agentTestStateJson`、`agentTestClick`、`agentTestToggle`、`agentTestScroll`、`agentTestType` 和 `agentTestClose` 仅供自动化测试使用。业务插件请使用公开 API。

## 7. 协议扩展原则

新增消息类型时：

1. 先在服务端定义消息语义和服务端状态转换；
2. 再在客户端增加 payload 处理；
3. 对未知消息保留忽略行为，避免旧客户端因新消息直接崩溃；
4. 客户端提交的数据只能表达意图，权限和最终业务对象必须由服务端确定；
5. 变更字段时同步更新 `common.gui` 数据模型、`GuiPacket`、`GuiPayload`/`GuiActionPayload`、YAML 文档和集成测试。

当前协议没有独立的协议版本字段。若未来要支持多个客户端版本，应在 envelope 或 payload 中增加版本协商，而不是依赖 JAR 文件名猜测。`particle` 和 `map` 类型仍属于后续范围，当前会保留配置但不绘制。
