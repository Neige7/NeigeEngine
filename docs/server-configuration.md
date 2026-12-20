# 服务端配置与控制接口

## 1. 插件身份

安装时需要 NeigeItems 和 MySQLSaferModified。前者提供动作、条件、Nashorn 与线程标记，后者管理玩家槽位的持久化。插件主类是 `pers.neige.engine.NeigeEnginePlugin`。PlaceholderAPI、Citizens 和 MythicMobs 按需接入。先按[快速开始](getting-started.md)选择双端构件。

### bStats

从 1.0.3 起，26.3 Paper、Folia 和 1.20.1 Paper 后端复用 NeigeItems 内置的 bStats，项目 ID 为 `36170`。每个后端在插件启用时注册一次，重载引擎配置不会重复注册。客户端 Mod 和 Velocity 插件不注册统计。

启用时，bStats 定期发送服务器的 bStats 随机标识、在线人数、在线模式、服务端名称和版本、引擎版本、Java 版本、操作系统及处理器核心数。NeigeEngine 不添加自定义图表，不上报玩家姓名、玩家 UUID、物品或聊天内容。

如需关闭，在对应后端的 `plugins/bStats/config.yml` 中将 `enabled` 设为 `false` 并重启后端。该文件由使用同一配置的插件共用。保留其他字段，不要把这项写入 NeigeEngine 的 `config.yml`。统计初始化失败时，引擎仍可正常启用。

## 2. 目录结构

```text
plugins/NeigeEngine.jar
plugins/NeigeEngine/
├── config.yml
├── component-templates/       # 多个 GUI 共用的组件模板
├── cameras/                   # 相机和镜头路径
├── models/                    # 骨骼模型与动作
├── particles/                 # 基岩粒子
├── sounds/                    # 空间声音
├── sprites/                   # 世界面片与序列帧
├── trails/                    # 实体轨迹
├── shockwaves/                # 方块震波
├── gifs/                      # 世界动图
├── environments/              # 天气、时间、雾与六面天空
├── screen-effects/            # 屏幕叠色、模糊与世界后处理
├── effect-extensions/         # 可选，仅自定义客户端工厂，按需手建
├── item-models/               # 物品、装备与方块展示
├── custom-blocks/             # 真实石头的放置识别、模型、采集速度、工具与玩家条件
├── keys/                      # 双端按键绑定
├── tooltips/                  # 按物品规则选择提示界面
├── events/                    # 客户端事件与动作
├── client-nodes/              # 客户端文本和动作中的自定义节点
├── server-nodes/              # 服务端动作和 NeigeItems 共用的节点
├── papi/                      # 可选的 PlaceholderAPI 变量
├── schedulers/                # 全局定时器、日历任务和区域共用时钟
├── navigations/               # 方向模型与地面亮线预设
├── maps/                      # 地形和图片地图、标记及地图生命条
├── entity-conditions/         # 血条和外观共用的命名实体条件
├── entity-models/             # 按实体条件和优先级自动选择模型
├── weapon-animations/         # 按手持物品条件选择模型的主动作和骨骼层
├── health-bars/               # 小怪头顶投影和首领 HUD
├── weapons/                   # 按物品条件和输入阶段触发的服务端连续动作
├── regions/                   # 按世界、边界和优先级执行进入与离开动作
├── voice-groups/              # 玩家自愿加入的语音频道，按条件和人数限制
├── engine-port.txt        # 启用测试接口时写入
├── version.txt                # 上次完成启动检查的版本
├── 迁移指导20261219_1/        # 有待处理的迁移事项时才生成
│   ├── README.md              # 交给 Agent 的入口
│   └── <版本号>.md            # 本次跨过的各版本指导
├── resources/
│   ├── assets/neigeengine/   # 可直接用于 texture/GIF/MP4 的资源
│   └── ...                   # 也可存放待同步的配置或其它文件
├── item-conditions/           # 命名物品匹配条件
│   └── <conditions>.yml
└── gui/
    ├── agent-test.yml
    ├── input-form.yml         # 仅在首次创建 gui/ 时安装的多输入示例
    ├── item-tooltip.yml
    └── <your-gui>.yml
```

资源与配置目录的用途不同，贴图放在 [resources/](resources.md)，特效定义按类型放在[对应的目录](effects.md)。版本记录和迁移文件由插件管理，详见[版本升级与迁移指导](upgrades.md)。

### 玩家条件

`condition` 接收 NeigeItems 的 JavaScript 条件字符串。服主可以写 `"perm('example.member')"` 检查权限，也可以写 `"player.getLevel() >= 10 && !player.isSneaking()"` 按玩家状态筛选。用引号包住表达式，包括固定值 `"true"` 和 `"false"`。

引擎启动时先载入 NeigeItems 的 `JavaScriptLib/lib.js`，提供 `perm()` 等标准函数，再载入 NeigeEngine 自己的同名资源。条件在加载配置时预编译，判断时在玩家所属线程读取 `player`。请使用开销小且无副作用的判断。

| 目录 | 可用的业务变量 | 何时检查 |
| --- | --- | --- |
| [voice-groups](voice.md) | `voiceGroupId` | 下发可选频道、动态列表每 20 个玩家刻、加入和加入后的每刻 |
| [maps](map.md) | `mapId` | 首次选择、每 20 刻及校准时 |
| [environments](environment.md)、[screen-effects](screenfx.md) | `effectId` | 向客户端同步配置、服务端发起播放时 |
| [weapons](weapons.md) | `weaponId`、`weaponStep`、`weaponInput`、`weaponHand` | 起手和每个后续步骤 |
| [custom-blocks](custom-blocks.md) | `blockId` | 匹配放置物品后，或采集已登记方块的起手与结算时。[变速采集](custom-blocks.md#采集速度)还会逐刻核对工具和玩家条件。创造模式破坏只在结算时核对条件 |

自定义方块的 `place.condition` 和 `break.condition` 均可省略，均不接受 `permission` 字段。在定义中添加 [model 和 replace](custom-blocks.md#自动显示模型) 可以改变已登记石头的外观。

指定频道必须明确配置访问条件。其余几类可省略条件。`permission` 按等效的 `perm('权限节点')` 校验。两个字段同时存在时必须全部通过。若要改用 `condition`，请先把权限检查并入表达式，再移除 `permission`。地图和武器中的 `permission: ""` 仍表示未限制权限。

错误的字段类型、空白条件和无法编译的脚本会阻止重载。只写 `condition:` 或填写 YAML 的 `null` 也属于空白条件。若要取消可选条件，请删除该字段。`permission` 的空值只在地图和武器中有效。条件运行出错或没有返回成功时拒绝这一次访问。业务条件不能代替玩家的语音同意、地图校准的管理员权限或客户端能力检查。脚本保留在服务端。

按键的 `condition`、区域的 `enter-condition` 和 `leave-condition`、[区域任务的 `tasks.<任务ID>.condition`](dynamic-access.md)、GUI 的 `post.<频道>.condition`（也可写作 `handlers.<频道>.condition`）同样可以省略。若填写，必须使用非空脚本字符串。空白、`null`、未加引号的布尔值或编译失败都会拒绝重载。区域条件只控制对应动作，区域归属和计时保持不变。

### 按功能拆分配置

这些配置目录与 `item-conditions/` 并列。全新安装时各分类有独立的 `example.yml`。可选的 `effect-extensions/` 仅用于第三方工厂。可以将副本按键写进 `keys/dungeon/boss.yml`，对应模型放在 `models/dungeon/boss.yaml`。每个文件可写多个顶层标识，文件名不参与标识。

- 启动或执行 `/neigeengine reload` 时，分类目录递归读取 `.yml` 和 `.yaml`，按相对路径排序。`gui/` 只读取该目录第一层的界面文件。保留空的分类目录可以停用该类全部配置，需同步移除对它们的引用。默认界面 `gui/layout-test.yml` 引用了共享模板 `neige-choice`。
- 同一目录树中的标识必须唯一，不能靠文件排序覆盖。不同 GUI 可以有同名局部模板，当前 GUI 的局部模板优先于共享模板。已启用的按键组合不能重复。物品提示仅在旧材质映射中把 `STONE` 和 `minecraft:stone` 视为同一物品。
- 重载会先检查各类定义及界面。遇到 YAML 损坏、标识冲突等加载错误时，这些定义全部保留上一次的结果。修正后台提示的文件后重载。
- [事件](events.md)、[客户端自定义节点](client-nodes.md)和[地图](map.md)从首版起只读目录。根目录同名文件保留，升级时不会导入。
- 仅 `component-templates`、`keys`、`tooltips`、`item-models` 支持从原同名根文件导入。不存在对应目录时，插件原样复制旧文件为目录内的 `legacy.yml`。已有目录时只加载其中的配置，不补示例或合并旧文件。迁移完成后请编辑目录内的文件。

### `config.yml`

[查看带注释的完整配置](../server-plugin/src/main/resources/config.yml)。下表按全新安装的默认值列出，已有服以自己的文件为准。

| 字段 | 默认值 | 用法 |
| --- | --- | --- |
| `control-port` | `-1` | 负数关闭。仅测试时启用，绑定 `127.0.0.1`。正数指定端口，0 取游戏端口加 1100，且至少 1024。修改后重启 |
| `prefix` | `neigeengine` | MySQLSaferModified 表前缀，修改前核对[已有槽位](storage.md)，避免切到另一组表 |
| `client.minimum-version` | `"1.0.0"` | 三段式引擎客户端最低版本，与游戏版本分开判断 |
| `client.minimum-resource-version` | `0` | 资源版本下限，0 不设限 |
| `client.key-profile` | `default` | 代理内共享改键使用同一个名字，1 至 64 个英文字母、数字、下划线或短横线 |
| `resources.auto-sync` | `true` | 自动发送清单并按摘要补齐，关闭后仍可由插件主动推送 |
| `resources.auto-window-ms` | `60000` | 单个玩家自动请求的统计窗口，毫秒 |
| `resources.auto-max-bytes` | `8388608` | 窗口内自动传输字节上限。见[文件大小与限流](resources.md) |
| `voice.enabled` | `false` | 允许申请[语音](voice.md)，收听和发言仍需玩家分别授权 |
| `voice.nearby-distance` | `32` | 附近语音半径，1 至 128 格 |
| `voice.max-receivers` | `8` | 每帧每个说话人的接收人数上限，1 至 16 |

启用测试接口并启动后，实际端口会写入 `engine-port.txt`。该文件只包含一个十进制端口号。

### GUI 文件加载

插件启动或执行 `reload` 时，会读取 `gui/` 第一层扩展名为 `.yml` 或 `.yaml` 的文件。这里每个文件定义一个界面。

- `id` 字段存在时，使用它作为 GUI ID。
- 没有 `id` 时，使用文件名去掉扩展名作为 GUI ID。
- 定义 ID 重复、YAML 无法解析或模板非法时，中止本批加载。运行中重载失败，旧界面和规则仍然有效。首次启动没有旧定义可用，即使插件已启用，界面也可能全部缺失。
- 先按日志检查文件、缩进、引用的组件模板及重复 ID，修复后执行 `/neigeengine reload`，确认成功再重开界面。不要把 `/health` 可访问当成配置已生效。

### 怎样安全地改一批配置

例如同时修改 `item-conditions/` 的条件和 `tooltips/` 的提示。先把原文件备份到加载目录之外，再改动两端的引用，一次重载。把备份改名为 `example-old.yml` 并留在目录中仍会被读取。重载通过后，用一件符合条件和一件不符合条件的物品检查结果。若重载失败，先修正提示的第一个错误，或同时还原这两份文件再重载。

`config.yml` 在编译各目录之前就会重新读取，磁盘文件也不会因重载失败而自动回退。只收到“保留原配置”时，不应假定磁盘内容已经恢复。

### `item-conditions/` 与 `tooltips/`

命名条件放在 `item-conditions/`，可以按 `material`、`name`、`lore`、`index-lore`、`whole-lore`、`nbt`、`components`、`damage` 和 `amount` 判断。字符串条件支持 `any/all/not` 组合。材质名称使用 Bukkit 大写枚举名，如 `DIAMOND`。

`tooltips/` 每个文件可写多条提示。顶层是任意条目标识，匹配范围完全由[物品规则](item-matching-audit.md#配置入口)决定。填写完整的内联 `item-condition`，或用 `rule` 引用一个或多个命名条件。两者都写时以 `rule` 为准，表达式里的 `this` 代表内联条件。

`item-conditions/` 也会读取子目录。命名条件 ID 内的点号按普通字符处理，`ore.rare` 与 `ore.common` 是两条独立规则。重复 ID、条件中的空键、`null` 值或错误 YAML 会拒绝本次刷新，原定义继续有效。停用的武器和物品模型可以暂不补全物品条件，启用时再校验。

移除命名条件时先处理自定义提示、模型和武器中的引用。保留空目录可避免下次启动重新安装示例。已有 `item-conditions/` 却缺少 `diamond`、`rare-tag`、`stone-custom` 中的任一项时，首次创建 `tooltips/` 会留空，已有旧 `tooltips.yml` 仍会原样导入。若磁盘上的 `tooltips/example.yml` 与当前 JAR 中的文件完全一致，只跳过缺少依赖的示例条目并警告，其他提示继续加载。自行改过的文件仍需补齐全部引用。

命名条件和提示、模型、武器的内联条件都保留 `nbt` 和 `components` 字段名中的点号。武器步骤请按层级编写，点号属于步骤 ID。`nbt` 数字比较按对应类型的十进制文本填写，不带 SNBT 的 `b`、`L`、`f` 等后缀。长整数标识请用 `equals` 精确匹配，大小比较按双精度浮点计算。

```yaml
# 根据数量选择宝石的提示。
stacked-gems:
  # 要使用的 GUI ID。
  gui: item-tooltip
  # 当前条目的内联条件。
  item-condition:
    # 数量至少两个。
    amount: ">=: 2"
  # 除数量外，还须满足已定义的 diamond 命名条件。
  rule: "this && diamond"
```

玩家加入或重载后，插件下发精简的 GUI 和条件。客户端按文件路径、文件内顺序选择首个匹配项，跳过未找到 GUI 的条目。旧 Mod 不识别新规则，需要同步更新。

旧配置可单独保留在原有 `mappings` 包装下，或使用旧的 `物品ID: GUI标识` 字符串简写。客户端在新规则未命中时再尝试旧材质映射，最后检查旧 `*` 回退项，都未命中则保留原版提示。旧材质映射中省略命名空间时按 `minecraft:` 处理。迁移旧的顶层物品 ID 对象时，请在内联条件里明确写出要保留的材质限制。

## 3. Bukkit 命令

```text
/neigeengine open [gui-id]
/neigeengine reload
/neigeengine resources reload
/neigeengine map align <地图 ID>
```

- `/neigeengine` 等同于 `/neigeengine reload`。重载时会校验 GUI、物品规则、场景、时钟、区域和变量。若其中一项校验失败，这批定义保留上一次成功加载的版本。
- `/neigeengine resources reload` 只刷新资源。若还修改了 YAML 定义，使用完整重载。
- `/neigeengine open <gui-id>` 为执行命令的玩家打开 GUI，省略 ID 时使用 `agent-test`。
- `/neigeengine map align <地图 ID>` 打开[图片地图校准界面](image-map.md#在游戏里校准)。玩家需要 `neigeengine.map.align` 权限，默认只有 OP 拥有。校准时仍需符合该地图的显示条件。

控制台可以执行重载。打开 GUI 和校准地图需要玩家。开放给多人前请在外部限制普通玩家使用重载和打开任意 GUI 的命令，这两项目前没有独立的内置权限节点。

### 玩家在安装 Mod 的客户端执行

| 命令 | 用途 |
| --- | --- |
| `/neigeengine keys` / `/neigeengine keys open` | 查看绑定列表或打开[改键页](key-sequences.md)。尚未收到配置时先检查握手与启用的条目 |
| `/neigeengine keys bind <ID> <键>` / `/neigeengine keys reset <ID>` | 更改或重置可编辑绑定。例 `/neigeengine keys bind crystal-preview v` |
| `/neigeengine camera export <名称>` / `/neigeengine camera load <名称>` | 在本机写入或读取[镜头草稿](camera-drafts.md) |
| `/neigeengine resources refresh` | 在本机[刷新资源](resources.md)。修改服务端资源后仍需在服务端重载 |

## 4. 本地 HTTP 接口

这些接口默认关闭，仅供同机开发与自动化测试使用，固定监听 `127.0.0.1`，没有身份认证。同一台机器上的其他进程也能调用它们。请勿反向代理到外网，也不要在生产玩家身上运行测试操作。

### `GET /health`

检查引擎是否已启动：

```json
{"ok":true,"service":"NeigeEngine","port":26668}
```

### `GET /state`

先看 `ready`、`mysql-safer-started` 和 `player-online`。玩家上线后继续检查 `client-link.status`、双端版本、`capabilities` 和 `capabilities-extra`。建立连接前 `client-link` 可能为空对象。`voice`、`overlays`、`tooltips`、`interfaces` 和 `resources` 分别反映语音、投影、自定义提示、原版界面映射和资源状态。以下仅摘录与菜单有关的字段。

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

`/state` 当前针对自动测试玩家名 `AgentTest`，不是通用玩家查询接口。

### `GET /events`

读取最近的引擎事件，例如：

```json
{"events":["engine-ready","gui-reload:1","gui-open:AgentTest:agent-test"]}
```

事件队列最多保留 2048 条。它用于诊断和测试断言，不是持久化审计日志。

### `POST /events/clear`

清空事件队列。请求体为空即可：

```text
POST /events/clear
```

### `POST /fixture`

提供测试用的服务端操作：

```json
{"operation":"open","player":"AgentTest","gui":"agent-test"}
```

请求体只接受扁平的字符串字段。数值和布尔值也要加双引号。除 `reload` 外均可指定在线玩家 `player`，缺省为 `AgentTest`。调用会在对应的玩家调度器或全局调度器上执行，等待上限为 10 秒。

| 操作 | 除玩家外的参数 | 观察结果 |
| --- | --- | --- |
| `open` / `close` | 打开时可传 `gui`，默认 `agent-test` | 打开或关闭当前 GUI，检查 `gui.active` 及会话 ID |
| `open-chest` | 无 | 打开 27 格原版容器，第 0 格有两颗钻石 |
| `set-variable` | `key`、`value` | 修改当前窗口变量并下发更新 |
| `reload` | 无 | 重新读取配置和资源，核对 `result` 及事件 |
| `client-policy` | `mode` 选 `old-mod` 或 `old-pack` | 暂时提高 Mod 或资源最低版本，验证拒绝路径 |
| `resource-policy` | `mode` 选 `limited` 或 `manual` | 设置自动同步上限为 1 字节或关闭自动同步，重新发送清单 |
| `resource-push` | `path` | 推送资源，核对客户端实际缓存和摘要 |
| `open-hud` / `open-world` | `gui`、`overlay-id`，可选定位参数 | 默认用 `overlay-test`，实例 ID 分别为 `hud-test`、`world-test` |
| `set-overlay-variable` | `overlay-id`、`key`、`value` | 更新指定投影的变量 |
| `close-overlay` | `overlay-id` | 关闭该实例，检查其他实例保留 |
| `set-slot` / `clear-slot` | `container`、`slot`，写入另传 `item` 和 `amount` | 写入或清空指定容器的数字槽位 |
| `set-player-slot` | `slot`、`item`、`amount` | 直接改变玩家物品栏，限测试角色使用 |
| `slot-state` | `container` | 取得容器快照，将 `result` 字符串再按 JSON 解析 |
| `match-item-condition` | `id`、`rule` 至少一个 | 对主手物品求值，同时提供时要求两者匹配 |

世界投影可传 `entity-id` 或 `world-x`、`world-y`、`world-z`。省略坐标时，水平位置按视线方向乘以 `distance`（默认 3），高度取玩家脚下加 1.5。绑定、偏移、朝向、缩放、遮挡和有效期见[投影设置](overlays.md)。策略测试会改变整个测试服的内存配置，结束后执行 `reload` 恢复。

例如在玩家主手放入钻石后，发送下面的请求测试默认规则。

```json
{"operation":"match-item-condition","id":"diamond"}
```

```json
{"ok":true,"operation":"match-item-condition","result":"true"}
```

`ok` 表示本次操作执行成功。规则未命中时 HTTP 仍可返回 200，`result` 是字符串 `"false"`。绝不能直接用字符串的非空性判断。未知操作、离线玩家或执行异常返回 HTTP 500。

## 5. GUI 会话生命周期

1. `open` 根据 GUI ID 查找已编译的 `GuiDefinition`。
2. 同一玩家已有 GUI 时，旧会话被替换。
3. 引擎创建 `GuiSession`，复制初始变量并发送 `open` 消息。
4. 客户端动作先经过当前会话、GUI ID 和组件 ID 校验，再编译执行对应动作。
5. `close` 执行关闭动作、移除会话并发送 `close` 消息。
6. 玩家退出时，服务端移除会话。

reload 只更新定义和动作缓存，不会自动把已经打开的客户端界面转换成新定义。修改 GUI 后应关闭并重新打开，或由业务代码主动刷新变量。
