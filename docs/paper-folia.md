# Paper/Folia 适配说明

26.3 的服务端插件使用同一个 JAR 适配 Paper 和 Folia。1.20.1 使用独立的 [Paper 构件](compatibility-1201.md)，不在这项 Folia 结论内。设计重点是把玩家相关工作交给玩家调度器，把动作线程判断交给 NeigeItems。

## 1. 为什么同一 JAR 可运行

- 界面业务使用 Bukkit 与玩家调度器。物品、区块、实体及采集适配仍会读取原版内部类型，版本边界见 `platform.ServerAccess`。
- 没有按 Paper 或 Folia 分别编译实现。
- `plugin.yml` 声明 `folia-supported: true`。
- 玩家相关打开、关闭、变量更新和客户端消息处理都使用 `Player#getScheduler()`。
- GUI 数据结构和动作定义不依赖世界级同步状态。

## 2. 主要调用路径

### 客户端动作

```text
Bukkit plugin message
  → onPluginMessageReceived
  → player.getScheduler().execute(...)
  → GuiManager.handleClientAction
  → NeigeItems Action.eval
```

这样可以保证 Folia 中对玩家和当前 GUI 会话的操作进入玩家所属区域调度上下文。Paper 中则由玩家调度器执行同样的逻辑。

### HTTP fixture

`/fixture` 中涉及玩家的 `open`、`close` 和 `set-variable` 会通过 `onPlayer(...)` 提交到玩家调度器，并等待最多 10 秒。`reload` 走全局调度器。它会重新加载定义，也可能触发 PlaceholderAPI 注册事件，不能直接在 HTTP 线程执行。

### GUI 动作

GUI 动作不在 `GuiManager` 中手工强制切换线程。动作的 `canRunInOtherThread`、处理器的 async-safe 标记、动作列表组合规则和 `ActionContext` 由 NeigeItems 负责。

例如下列两种动作需要不同的线程语义。完整列表见[动作速查](action-reference.md)。

- `gui-record` 注册为异步安全。
- `close` 注册为非异步安全，让 NeigeItems 负责安排执行线程。

## 3. 扩展时必须遵守

### 应该做

- 玩家、实体、世界、物品栏等 Bukkit API 操作，先确认所在调用线程符合 Paper/Folia 要求。
- 为自定义 NeigeItems 动作正确设置 async-safe 标记。
- 让动作系统处理动作链的线程切换和串行 Future 链。
- 对玩家操作优先使用 `Player#getScheduler()`。
- 使用服务端插件 API，不把 Folia 线程实现泄漏到 GUI 配置层。

### 不应该做

- 不要在动作内部无条件调用 Bukkit 全局主线程调度器。
- 不要把所有动作都包装成“主线程执行”来掩盖线程语义。
- 不要直接在 HTTP worker 或 Netty 回调中操作玩家、实体或世界。
- 不要使用只在 Paper 存在的 NMS 类。
- 不要为了兼容 Folia 复制一套与 Paper 分叉的 GUI 业务逻辑。

## 4. reload 的线程边界

重载先读取文件、解析配置并编译动作。成功应用后向在线玩家重新同步相应目录与资源。对玩家或世界的操作仍须移交所属调度器，不能从 HTTP 工作线程直接访问。普通窗口继续使用打开时的定义，测试新界面需要重开。

## 5. 兼容性边界

当前插件依赖：

- Paper/Folia 26.3 Bukkit API。
- 当前项目构建的 NeigeItems API。
- Java 25。

1.20.1 另用 Java 17 运行后端与客户端，Velocity 代理仍用 Java 25。未验证 Spigot 或 Folia 1.20.1。
