# 双版本安装与功能对照

从 [GitHub Releases](https://github.com/Neige7/NeigeEngine/releases) 选择相同 MC 版本的一个后端插件和一个客户端 Mod。使用 Velocity 时再下载代理插件。每个后端还需要同一 Release 中的 MySQLSaferModified 和另行下载的 NeigeItems。替换前备份配置和数据，移出各端的旧 JAR。

| 运行环境 | 发布文件名 | 安装目录 |
| --- | --- | --- |
| 26.3 · Paper 或 Folia | `NeigeEngine-MC26.3-ServerPlugin-Paper-Folia-v1.12.0.jar` | 后端 `plugins/` |
| 26.3 · NeoForge 26.3.0.117 | `NeigeEngine-MC26.3-ClientMod-NeoForge-v1.12.0.jar` | 客户端 `mods/` |
| 1.20.1 · Paper build 117 | `NeigeEngine-MC1.20.1-ServerPlugin-Paper-v1.12.0.jar` | 后端 `plugins/` |
| 1.20.1 · Forge 47.4.1 | `NeigeEngine-MC1.20.1-ClientMod-Forge-v1.12.0.jar` | 客户端 `mods/` |
| 两个版本共用 · Velocity | `NeigeEngine-Velocity-ProxyPlugin-v1.12.0.jar` | 代理 `plugins/` |
| 两个版本共用 · 后端前置 | `MySQLSaferModified-1.2.7.jar` | 每个后端的 `plugins/`，只放一份 |

26.3 的后端和客户端使用 Java 25，1.20.1 使用 Java 17。Velocity 统一使用 Java 25。两个版本共用引擎配置和消息定义，各自使用对应的原版网络协议和存储格式。这里没有协议转换功能。请为两个游戏版本分别准备世界和数据库，禁止用 1.20.1 打开 26.3 世界。跨版本移植配置时检查材质名、组件路径和使用的客户端功能。

## 1.12.0 双版本远距离导航 {#long-distance-navigation}

Forge 1.20.1 和 NeoForge 26.3 共用[分段步行寻路](navigation.md#远距离导航)。用 `navigate-style: guide ~1024 ~ ~ 1` 验证亮线随区块加载延长，方向条始终显示到真实目标的距离。只更新服务端时，旧客户端仍沿用原来的 160 步规划上限。

## 1.11.0 双版本界面和资源 {#gui-previews}

Forge 1.20.1 和 NeoForge 26.3 均支持[底包复用与远端覆盖](resources.md)、[提示框的 NBT、组件和列表节点](tooltips.md)、[完整展示栈和背包预览、暗幕、适宽标签、中键、Shift 与关闭键](gui-schema.md)，以及[单行和多行样式、实时计数和单行回车提交](gui-inputs.md)。多行回车仍然换行。

两版的 `item-stack` 必须分别编码。1.20.1 从原始标签读取已映射的组件字段，无法读取游戏中不存在的组件。26.3 可以识别输入法预编辑阶段，1.20.1 的原版输入接口只提供提交后的字符和按键。建议保留按钮，尤其是依赖输入法选词的表单。

## 1.10.0 双版本玩家模型 {#player-motion}

Forge 1.20.1 与 NeoForge 26.3 共用[玩家动作、表情控制器、动态骨骼和双手挂点](living-models.md)。空手和双手地图按各平台的原版手臂绘制时机显示自定义手臂。明文 YSM spec 2 工程可选用独立双臂和左右手弓姿校准。两端均只支持文档列出的子集，不读取加密成品或 ZIP。请只分发可公开的工程。

两个服务端都按观察者协商[独立武器阶段](weapon-animations.md)和表情、飞行状态。旧端保留原有武器规则，不收新指令。需要新模型时，先更新观察者的 Mod。

## 1.9.0 双版本模型泛光 {#bloom-180}

26.3 从 1.8.0、1.20.1 从 1.9.0 起支持[独立遮罩与近远光晕](effects.md#model-bloom)。两端共用档位、预算和辉光动作。为关闭后处理的客户端保留发光贴图，单独的 `_bloom.png` 不会产生全亮层。

## 1.7.0 扩展范围 {#extensions-170}

两个版本都支持[实例播放](effects.md#scene-placement)、[自动变速动作](living-models.md#clip-library)、[镜头路径计时](camera.md#camera-timing)、分手持视角和 GUI、HUD、容器绘制接口。各平台附属需要针对相应客户端类型编译。

1.9.0 起，Forge 也支持[聊天接管和落地玩家头颅模型](extension-guide.md#client-surfaces)、[原版生物定格和恢复](camera.md#camera-timing)以及[实体和手持辉光](item-models.md)。两端的 `entity-glow.supported` 均为 `true`，实际绘制还取决于档位、光影包和渲染目标。

## 1.20.1 的支持范围

1.4.0 的两个客户端共用[基岩关键帧](effects.md#bedrock-keyframes)、显隐、粒子事件和[粒子表达式](particles.md)。验证时同一个定位器分别发出跟随和固定的粒子，换包后检查贴图，停止父模型后确认两类粒子都消失。旧客户端不能依靠服务端升级获得这些表现。

1.3.0 两端共用[模型动画与蒙皮](effects.md#model-animation)、[MoLang 表达式](effects.md#model-molang)和自由模型材质转换。复制时保留 `_e.png` 和同组贴图。可选的 [LabPBR 光影](effects.md#pbr-study)分别通过 Iris 和 Oculus 加载。两版可获取的实体数据及渲染后端有差异，请分别检查画面。

Forge 47.4.1 是构建基线。使用 47.3.0 时，如果启动日志在 `WorldEffects` 初始化处报 `ResourceLocation.fromNamespaceAndPath` 的 `NoSuchMethodError`，请把客户端 Mod 更新到 1.0.9 或更高版本。无需修改服务端配置。两个客户端都支持在本机调整[基岩模型上限](effects.md#基岩模型的复杂度上限)。

从 1.6.0 起，Forge 和 NeoForge 均支持[命名时装槽、分层穿戴、骨骼和遮罩染色](item-models.md#costume-layers)。两端使用同一张遮罩和相同的 RGB 色值。Forge 在读写像素时转换通道顺序，配置不需要交换红蓝。

从 1.5.0 起，26.3 和 1.20.1 共用[自适应界面、纹理裁切、动效和透明槽位](gui-schema.md#ui-stage)、[HUD 锚点和图层控制](overlays.md#ui-hud)、[本地音效](action-reference.md#客户端本地状态)及[浮点字号](resource-fonts.md#ui-text)。配置相同，字体采样和绘制接口由各自的客户端实现。

- 插件复用主线服务端、配置加载、NeigeItems 动作和条件，单独适配 Paper v1_20_R1 的物品、实体、区块和挖掘接口。连接时等客户端注册消息通道，再下发资源和会话信息。
- Paper 1.20.1 的插件消息上限为 32766 字节。超过上限的下行消息以 24 KiB 分片，按连接、序号和偏移重组。单条完整引擎消息仍以 1 MiB 为上限。资源文件由资源协议先分块，允许大于单条消息。
- Forge 复用主线客户端代码。加载器事件、绘制、输入、缓存挂载和网络收发有各自的适配层。玩家使用同一套 YAML、Action、Nashorn、Evaluator 和 Node。两个客户端均随包携带内置模型、粒子和示例素材。

| 功能 | 两个版本都能做什么 | 搬服时检查 |
| --- | --- | --- |
| [菜单](gui-schema.md)和[原版覆盖](native-gui.md) | 模板、滚动裁剪、表单、图片、动图、视频、字体、post、提示框、命名槽和容器交互 | 原版菜单与加载进度由游戏提供，1.20.1 的跨维度加载画面只提供开始和结束进度 |
| [输入](key-sequences.md)与[动作](actions-and-scripting.md) | 改键、短长按、组合与序列、事件、客户端脚本和服务端回调 | 键位显示名和修饰键由各端转换，旧版按键存档需要在目标客户端核对 |
| [物品](item-models.md)、[实体](living-models.md)和[方块](custom-blocks.md) | 匹配、物品展示、装备、换装、连招、骨骼动画、定位器、方块替换与采集 | 先确认原版物品、实体与方块存在，再查下方的旧标签映射 |
| [镜头](camera.md)与[场景](effects.md) | 模型、动作、声音、粒子、世界贴图、轨迹、震波、环境、天空、屏幕特效和后处理 | 两代渲染器的雾距、光照和字体可能不同，按效果和操作结果验收 |
| [HUD](overlays.md)、[地图](map.md)和[导航](navigation.md) | 世界投影、血条、地形图、图片校准、箭头和地线 | 地图缓存、玩家位置和维度应属于目标服务器，导航依赖已发送区块 |
| [区域](regions.md)、[语音](voice.md)与[接入](integrations.md) | 区域、时钟、条件授权、频道、PAPI、双端节点与扩展接口 | 依赖 JAR 需匹配平台，真实音频由玩家授权。附属 Mod 要针对自己的加载器和映射构建 |

更新引擎时请同步更换插件和 Mod，复查[资源包设置](resources.md)和[迁移提示](upgrades.md)。

![Forge 的导航箭头、地线和距离](./images/forge-navigation.png)

参见[双版本实机图鉴](gallery.md)。

## 名称和 Lore 如何匹配

26.3 直接遍历原生聊天组件。1.20.1 只取物品 NBT 中 `display.Name` 及 `display.Lore` 每行的原始 JSON，用流式 JSON 读取器提取文字和样式，无需创建原版聊天组件。两条路径共享同一个 legacy 格式输出器。

| 输入 | 匹配到的名称 |
| --- | --- |
| `{"text":"晨星","color":"gold","bold":true}` | `§6§l晨星` |
| `{"text":"甲","bold":true,"extra":[{"text":"乙","bold":false},"丙"]}` | `§l甲§r乙§l丙` |
| 上述第二条，开启 `ignore-color: true` | `甲乙丙` |

`color` 支持 16 色及 RGB。混淆、加粗、删除线、下划线、斜体分别输出 §k、§l、§m、§n、§o。取消格式会先重发当前颜色或 §r，再补回仍然生效的格式。遇到子节点的 `false` 仅取消该分支，兄弟节点恢复父样式。未更改的样式不重复输出。

1.20.1 还支持字符串、数组、`extra`、`translate` 和 `with`。翻译优先读取可用的原版英文表，缺失时依次使用 `fallback` 和键名。只提取可见文字，不执行选择器、计分板和 NBT 查询，也不拼入点击或悬停事件里的文字。纯文本模式跳过样式字段，正文原本就有的 § 字符仍保留。格式不完整、超深及过度展开的输入不会返回半截匹配结果。

```yaml
# 物品条件 ID 可以自行命名。
morning-star:
  # 需要区分颜色、加粗和删除线。
  ignore-color: false
  # 保留金色和加粗。
  name: "equals: &6&l晨星"
  # 需要红色删除线。
  lore: "contains: &c&m已失效"
```

1.20.1 的 `nbt` 从物品标签根开始。`components` 提供下表的等价读取，`minecraft:` 可省略。未知组件返回不支持，即使指定 `exists: false` 也不会命中。映射后的嵌套字段仍按旧版标签结构取值。例如旧附魔列表按下标读取，不能直接用新版注册名作为列表下标。

| 组件 | 1.20.1 原始值 |
| --- | --- |
| `minecraft:custom_data` | 根标签，支持子路径 |
| `minecraft:custom_name`、`minecraft:lore` | `display.Name`、`display.Lore` 的原始数据，匹配可见内容请用 `name` 和 `lore` |
| `custom_model_data`、``custom_model_data`floats`0`` | 都取 `CustomModelData` 单整数，不合成多值列表 |
| `max_stack_size`、`max_damage`、`rarity` | 直接读物品自身属性，无标签的物品也能读取 |
| `dyed_color`、`map_color` | `display.color`、`display.MapColor` |
| `map_id`、`map_decorations` | `map`、`Decorations` |
| `enchantments`、`stored_enchantments`、`attribute_modifiers` | `Enchantments`、`StoredEnchantments`、`AttributeModifiers` |
| `block_entity_data`、`entity_data`、`block_state` | `BlockEntityTag`、`EntityTag`、`BlockStateTag` |
| `bundle_contents`、`charged_projectiles` | `Items`、`ChargedProjectiles` |
| ``potion_contents`potion``、``potion_contents`custom_color``、``potion_contents`custom_effects`` | 分别从根标签读 `Potion`、`CustomPotionColor`、`CustomPotionEffects` |
| `minecraft:damage`、`minecraft:repair_cost`、`minecraft:unbreakable` | `Damage`、`RepairCost`、`Unbreakable` |

加粗等格式码会影响名称和描述的精确匹配、前缀、长度与正则。26.3 的实体名称也复用这套转换，启用格式匹配的实体规则需一并检查。只关心文字的规则可以启用 `ignore-color: true`。详见[物品匹配参考](item-matching-audit.md)。

## 从源码构建

按[构建说明](getting-started.md#5-从源码构建)准备本地游戏库，使用 JDK 25 和项目 Wrapper。1.20.1 模块和共用代码目标为 Java 17，客户端发行包由 `reobfJar` 生成，只安装 `build/libs/` 中的文件。

## 对照物品条件

用两件正文、颜色、描述和自定义数据相同的物品比较格式。第一件只带金色，第二件带加粗、删除线及样式继承。

| 条件 | 只有颜色 | 含加粗和删除线 |
| --- | --- | --- |
| `&6OneTwoThree` | 命中 | 拒绝 |
| `&6&lOne&6&mTwo&6&lThree` | 拒绝 | 命中 |
| `ignore-color: true` 匹配 `OneTwoThree` | 命中 | 命中 |
| 从 `custom_data` 和 `custom_model_data` 读取原始数值 | 命中 | 命中 |
| 对未知 `food` 组件要求 `exists: false` | 拒绝 | 拒绝 |

应在服务端规则和客户端提示框分别验证相同结果。更多检查见[测试与排障](testing-and-troubleshooting.md)。
