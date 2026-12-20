# 测试与排障

先在独立测试服按[手工冒烟测试](#2-手工冒烟测试)确认两端实际运行。提交 Issue 时附上游戏、加载器、Java 和引擎的版本，最小配置与复现步骤，以及去掉个人和认证信息的错误摘要。

## 1. 自动化测试

引擎源码自带 Java 测试。按[构建说明](getting-started.md#5-从源码构建)准备平台文件，使用 JDK 25 和项目 Wrapper。完整游戏实例、数据库和外部联调工具需要自行准备。

```bash
./gradlew :common:test
./gradlew :server-plugin:test :client-mod:test
./gradlew :server-1201:test
./gradlew buildBoth
```

| 改动 | 除了自动化测试还要检查 |
| --- | --- |
| 配置、物品与实体条件 | 同材质不同名称、样式、嵌套数据的正反例。检查[物品匹配](item-matching-audit.md)和[血条规则](health-bars.md)，引入无效引用后重载应保留原定义 |
| 输入、GUI、槽位 | 实际键鼠操作、输入焦点、滚动裁剪、原版交互、取消写入、重开和重新登录后的物品数量 |
| 模型、相机和后处理 | 播放前、过程中、停止及资源刷新后的实机画面。使用两名观察者检查可见范围 |
| 方块 | 放置、工具不匹配、条件拒绝、采集中断和连续采集。每次成功破坏只结算一次 |
| 切服和会话 | 直连及代理分别测试。切服后确认新握手成功，旧界面、动作、缓存和授权均未串服 |
| 持久化 | 测试数据库独立，验证重进、跨服、重启和互斥写入。不要使用生产角色或数据库 |

### 在 1.20.1 复测同一场景

使用 Java 17、Paper 1.20.1 和 Forge 47.4.1，按[双版本对照](compatibility-1201.md)检查物品 JSON、较大的资源与消息分片。转服时关注频道重复注册，方块消失后立即开始下一次采集时应保留上一次的完成回执。26.3 的同一功能分别在 Paper 和 Folia 下验证。

## 2. 手工冒烟测试

使用普通账号时，先试[旅行手册](first-menu.md)。它能直接在屏幕和聊天栏显示结果，无需打开诊断接口。使用自带的 [agent-test.yml](../server-plugin/src/main/resources/gui/agent-test.yml) 时，按以下步骤进一步检查。

1. 启动对应版本的后端。1.20.1 用 Paper，26.3 可选 Paper 或 Folia。
2. 确认插件与两个前置均成功启用。如需检查第 7、8 步的事件，在隔离服设置 `control-port: 0` 并重启。日志应显示 `NeigeEngine listening on 127.0.0.1:<port>`。
3. 连接客户端。
4. 执行 `/neigeengine open agent-test`。
5. 确认能看到背景、文本、按钮、钻石槽和文本框。
6. 点击 `Run NI Nashorn action` 按钮中央，确认状态文本变为 `Status: clicked`。最左侧 8 像素有遮罩，点那里应被截获。
7. 在文本框输入测试文本，在[本机事件队列](server-configuration.md#4-本地-http-接口)中找到 `textbox-js-<value>`。事件会包含输入内容，请勿输入真实个人数据。
8. 关闭 GUI，确认 `close-js` 事件出现。测试完成后将 `control-port` 设回 `-1` 并重启。

## 3. 常见问题

| 现象 | 优先检查 |
| --- | --- |
| 按下 K 没反应 | [确认示例已启用](effects.md)，关闭菜单、聊天和加载界面，核对双端版本及重载反馈。查看 `neige-effects.bindings` 和 `last-event` |
| 模型或粒子没有显示 | 检查资源名、贴图和 `clip`。核对 `neige-effects.error` 以及对应实例的 `frames` 和 `vertices`。附加实体必须在当前世界可见 |
| 插件没有加载 | 检查运行 Java 和游戏版本、JAR 位置、NeigeItems 和 MySQLSaferModified 的启用结果，查看 `plugin.yml` 主类与依赖 |
| 1.20.1 出现 `Unsupported class file major version 65` | 先定位报错的类和所属 JAR。若属于依赖，检查该依赖是否支持 Java 17 和 Paper 1.20.1。若属于自己的附属，检查是否按 Java 17 重新编译 |
| 一个版本的名称规则失效 | 在[格式对照表](compatibility-1201.md#名称和-lore-如何匹配)中区分原文、颜色与装饰。检查 `ignore-color` 以及旧版映射实际能读取的标签 |
| 变量返回原样或无法注册 | 分清客户端节点、服务端节点和 PlaceholderAPI。检查提供者是否启用、ID 占用及[版本限制](variables.md#重载与限制) |
| 日志出现 GUI YAML 解析错误 | 检查顶层字段是否多缩进；检查 `components` 和 `actions` 的层级 |
| `/neigeengine open` 提示找不到 GUI | GUI 文件是否在 `plugins/NeigeEngine/gui/`；`id` 是否与命令参数一致；是否执行过 reload |
| GUI 打开但没有组件 | 服务端日志中的 YAML 错误；`components` 是否是 Map；客户端是否加载了新 JAR |
| GUI 不显示 | 按[安装表](getting-started.md)检查同版插件和 Mod、游戏与加载器是否匹配、服务端和客户端命名空间是否一致 |
| 客户端 Mod 启动失败 | 先核对游戏、Java、加载器和构件是否成套。排除同一实例装了两份引擎或误装开发包，再看客户端日志中的首个异常 |
| GIF 或 MP4 停在首帧 | 检查资源能否加载、编码是否支持、组件是否可见，比较连续帧并确认重载后能恢复 |
| slot 为空 | `item` 是否是客户端注册表存在的物品 ID；不要把服务端专属物品 ID 当作客户端已注册物品 |
| 按钮没有反应 | 核对 `actions.client.click` 与 `actions.server.click` 的位置、会话和组件 ID、遮罩及裁剪，再检查服务端事件。旧写法 `actions.click` 属于服务端 |
| 变量不更新 | 当前玩家是否有 GUI 会话；`setVariable` 是否在正确玩家上调用；客户端是否仍显示同一个 GUI ID |
| HTTP 接口无法访问 | 默认关闭。仅在隔离服启用并重启后读取 `engine-port.txt`；检查端口是否被占用；只从 `127.0.0.1` 访问 |
| Folia 报 Bukkit 异步访问错误 | 检查新增动作是否正确声明 async-safe；玩家操作是否走 `Player#getScheduler()`；不要把整个动作链强制切到主线程 |
| reload 后仍看到旧界面 | reload 不会替换现有 `GuiSession`；先关闭再重新打开 |

## 4. 日志阅读顺序

以下顺序用于套件的 `AgentTest` 角色。`/state` 不会跟随你当前使用的玩家账号切换。排查其他玩家时，按玩家名和界面 ID 核对事件，避免把测试账号的离线状态当作故障。

1. 服务端是否加载并启用 `NeigeEngine`；
2. 是否出现 `gui-reload:<count>`；
3. `/state` 的 `gui.loaded` 是否包含目标 GUI；
4. `/state` 的 `gui.active`、`gui.gui` 和 `gui.session` 是否正确；
5. `/events` 是否出现 `gui-open`、`gui-action`、`gui-variable`、`gui-close`；
6. 最后检查 NeigeItems 的动作异常堆栈。

不要把账号、密码、token、API Key 或 forwarding secret 放进 GUI 配置、测试结果和日志。

## 5. 失败处理

测试失败时应保留：

- 失败测试 ID 和步骤；
- Paper/Folia 服务端日志摘要；
- `/health`、`/state`、`/events` 的结构化结果；
- 客户端 Mod 的结构化状态；
- 进程退出码。

测试结束后仍应关闭临时 Paper/Folia、Velocity 和客户端进程，或由同一个常驻测试编排器明确接管持久目标。不能因为 GUI 截图看起来正确，就跳过服务端状态和动作结果断言。
