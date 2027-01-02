# 版本升级与迁移指导

**[1.12.0](../server-plugin/src/main/resources/migrations/1.12.0.md)** 在两个客户端增加[远距离步行导航](navigation.md#远距离导航)。无需手动迁移。更新 Mod 后，`partial` 表示目前只确认了部分路线。

**[1.11.0](../server-plugin/src/main/resources/migrations/1.11.0.md)** 在[两个游戏版本](compatibility-1201.md#gui-previews)加入本地底包、物品提示与预览、标签适宽、鼠标交互及回车提交。无需手动迁移。旧客户端应保留可见的提交按钮，启用新交互前先升级客户端。

**[1.10.1](../server-plugin/src/main/resources/migrations/1.10.1.md)** 将两个版本的[客户端脚本引擎](actions-and-scripting.md)更新到 Nashorn 15.11.10。无需手动迁移。更新对应的客户端 Mod 后重启游戏，复查按钮和 post 回调。

**[1.10.0](../server-plugin/src/main/resources/migrations/1.10.0.md)** 在[两个版本](compatibility-1201.md#player-motion)增加玩家模型动作、明文 YSM 工程和武器阶段。无需手动迁移。先更新观察者的 Mod，再启用新预设。工程文件会以明文同步给客户端。

**[1.9.0](../server-plugin/src/main/resources/migrations/1.9.0.md)** 为 Forge 1.20.1 补齐[聊天接管、头颅模型、姿态定格、实体和手持辉光及模型泛光](compatibility-1201.md#bloom-180)。无需手动迁移。从 1.8.0 升级仅提示，旧配置中的辉光设置会在更新后的 Forge 客户端生效。

**[1.8.0](../server-plugin/src/main/resources/migrations/1.8.0.md)** 在 26.3 增加[模型泛光](effects.md#model-bloom)。无需手动迁移。从 1.7.0 升级只显示提示，原有预设继续有效。更新客户端后可按模型启用近远光晕。

**[1.7.0](../server-plugin/src/main/resources/migrations/1.7.0.md)** 新增[独立场景实例](effects.md#scene-placement)、[镜头与动作](camera.md#camera-timing)和[客户端界面扩展](extension-guide.md#client-surfaces)。无需手动迁移。从 1.6.0 升级只显示提示，保留原配置。使用新功能前更新对应版本的 Mod，并核对[平台差异](compatibility-1201.md#extensions-170)。

**[1.6.0](../server-plugin/src/main/resources/migrations/1.6.0.md)** 为 26.3 和 1.20.1 增加[多层时装、骨骼与 RGB 遮罩染色](item-models.md#costume-layers)。无需手动迁移。从 1.5.0 升级只显示提示。保留原四槽动作，启用新语法时同步更新客户端。

升级后可在测试服选装[羽翼工坊](gallery.md#wing-atelier)，按指导的第 3 步验证原装备、叠穿、染色和逐层撤回。示例单独下载，安装插件不会自动写入这些文件。

**[1.5.0](../server-plugin/src/main/resources/migrations/1.5.0.md)** 为两个版本增加[自适应界面](gui-schema.md#ui-stage)、[HUD 图层控制](overlays.md#ui-hud)、[字体缩放](resource-fonts.md#ui-text)和[本地音效](action-reference.md#客户端本地状态)。无需手动迁移。同步更新客户端后按需启用，复核已有实体预览与自定义字体。

**[1.4.1](../server-plugin/src/main/resources/migrations/1.4.1.md)** 修复[提示框](tooltips.md)物品数据丢失、连续悬停未刷新、Forge 背包物品遮挡提示框和[映射槽位](storage.md)拖拽重复触发单击。更新客户端 Mod 即可生效。无需手动迁移，从 1.4.0 升级时只提示，不创建迁移目录。

**[1.4.0](../server-plugin/src/main/resources/migrations/1.4.0.md)** 增加[基岩关键帧](effects.md#bedrock-keyframes)、骨骼显隐和[粒子通道](particles.md)。无需手动迁移，从 1.3.0 升级只提示，不创建迁移目录。关键帧到点即取 `post`。更新客户端后复核动作切换、定位器跟随和换包效果，原有粒子预设默认仍使用模型单位。

**[1.3.0](../server-plugin/src/main/resources/migrations/1.3.0.md)** 增加[光影材质](effects.md#pbr-study)和[模型表达式](effects.md#model-molang)。无需手动迁移，从 1.2.0 升级只提示，不创建迁移目录。更新客户端后检查原先未识别的动画、法线方向和换包结果。光影组件由玩家按需安装。

**[1.2.0](../server-plugin/src/main/resources/migrations/1.2.0.md)** 增加[模型动画与材质](effects.md#model-animation)。无需手动迁移。先更新玩家 Mod，再检查已有竖排贴图、同名 `_e.png` 和模型表达式。仅跨越本版本时控制台提示一次，不生成迁移目录。

**[1.1.0](../server-plugin/src/main/resources/migrations/1.1.0.md)** 新增 [Blockbench 自由模型](effects.md#blockbench)。无需手动迁移。已有基岩模型照常使用。启用新格式前先更新玩家客户端，已有配置可以按示例另建预设。

**[1.0.9](../server-plugin/src/main/resources/migrations/1.0.9.md)** 两版客户端均可调整[基岩模型上限](effects.md#基岩模型的复杂度上限)，默认值不变。修复部分 Forge 47.x 客户端启动时找不到 `ResourceLocation` 方法的问题。更新客户端 Mod 后重启游戏，无需手动迁移。

**[1.0.8](../server-plugin/src/main/resources/migrations/1.0.8.md)** 可直接从 [GitHub Releases](https://github.com/Neige7/NeigeEngine/releases) 下载 `MySQLSaferModified-1.2.7.jar`。后端已安装同版时保留原文件，无需手动迁移。

**[1.0.7](../server-plugin/src/main/resources/migrations/1.0.7.md)** 更新客户端 Mod 后，[步行导航](navigation.md)会减少重复搜索，并尝试减少等长路线中的转弯。无需手动迁移。

**[1.0.6](../server-plugin/src/main/resources/migrations/1.0.6.md)** [实机图鉴](gallery.md)新增余晖王庭的中英文界面。默认资源不变，无需手动迁移。

**[1.0.5](../server-plugin/src/main/resources/migrations/1.0.5.md)** 点击导航栏或首页的 GitHub 即可打开项目仓库。无需手动迁移。

**[1.0.4](../server-plugin/src/main/resources/migrations/1.0.4.md)** 新增英文手册和 README，中文仍是默认语言。自建文档站请一起发布根目录和 `en/`，游戏配置与数据无需迁移。

**[1.0.3](../server-plugin/src/main/resources/migrations/1.0.3.md)** 后端新增 [bStats 基础统计](server-configuration.md#bstats)，沿用后端已有的统计开关。无需手动迁移。

**[1.0.2](../server-plugin/src/main/resources/migrations/1.0.2.md)** 调整了 GitHub Release 文件名。按新旧文件名对照表替换 JAR，避免同时加载两份。自动下载脚本请核对匹配规则。配置和数据无需迁移。

**[1.0.1](../server-plugin/src/main/resources/migrations/1.0.1.md)** 更新了文档站图标。从 1.0.0 升级无需手动迁移。

**[1.0.0](../server-plugin/src/main/resources/migrations/1.0.0.md)** 是首个开源版本。新安装按[快速开始](getting-started.md)部署，无需执行迁移。

## 更新前

1. 记录游戏版本、引擎版本和加载器。备份后端插件、代理插件、客户端 Mod、服务端配置、数据库及世界。
2. 按[双版本对照](compatibility-1201.md)选择同一游戏版本的构件，停服后成套替换。保留原有数据目录。
3. 在测试服核对资源、按键、界面、物品条件、槽位存取和切服行为。涉及方块持久化时，在世界副本上验证。

## 启动提示

插件启动时读取 `plugins/NeigeEngine/version.txt`。在服务端启动完成后才更新标记。同版重启不重复提示。已有配置但缺少标记时，按未标记的安装检查。发现回退或无法解析版本时保留现场。

| 日志级别 | 含义 | 如何处理 |
| --- | --- | --- |
| 信息 | 没有迁移项、只有版本说明，或未发现受影响的配置 | 阅读摘要并核对当前功能 |
| 警告 | 检测到相关配置，或无法检查某个文件 | 对照提示路径，核实受影响的字段 |
| 严重 | 命中重大变更，或版本检查本身失败 | 先处理高风险项或修复读写问题，验证后再开放服务器 |

## 交给 Agent 执行

需要处理迁移项时，插件会在数据目录生成 `迁移指导YYYYMMDD_1/`。同名目录或文件已存在时序号递增。控制台给出本次 `README.md` 的完整路径，其中按版本列出摘要、判断和对应的 Markdown 文件。

把本次 README 的路径交给 Agent，先让它确认受影响的文件并备份，再逐版执行指导，最后核对重载、重新连接和实际操作。版本标记只表示提示已经送达，不能代替验收。不要手工提前改写标记。回退时请使用同一份备份中的程序、配置和数据。
