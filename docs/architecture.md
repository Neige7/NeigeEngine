# 双端架构与数据流

一个配置可能跨越四个环节。服务端先决定谁可以使用，消息层传输当前玩家可见的数据，客户端把数据编译成界面或场景，操作再回到所属会话上校验。安装关系见[版本选择](compatibility-1201.md)，模块和构建入口见[源码导航](source-guide.md)。

## 运行链路

```text
后端配置 → 加载、条件编译、引用校验 → 生效目录
               ├─ 服务器动作、持久化、区域、时钟
               └─ 玩家协商 → 资源清单和公开定义 → 界面或场景实例
                                   ↑                     ↓
                            请求缺失的文件       输入、选择、绘制、本地动作
                                                         ↓
                服务器校验玩家、目标和会话 ← 组件事件、槽位请求、post
```

- 打开普通界面时，静态定义可以复用，变量、输入、槽位与回调属于本次会话。重开同名界面后，旧请求不能作用到新会话。世界投影有独立实例 ID。参见[变量同步](gui-sync.md)。
- 按键、武器、地图、频道和特效采用各自的公开数据与动作入口。对资源的使用必须区分本地缓存、当前挂载、当前实例。换服后用新连接重新协商，换世界时清理依赖旧坐标和实体的状态。
- 客户端可以修改本地变量、演出和输入状态。发奖、扣费、放置与开采、槽位写入由后端重新核验。附属通过[公开接口](server-api.md)和事件接入，避免直接写会话或存储内部字段。

## 兼容边界

| 层次 | 26.3 | 1.20.1 |
| --- | --- | --- |
| 后端 | Paper、Folia 共用一个 JAR，玩家与区块按[所属线程](paper-folia.md)处理 | 单独的 Paper 构件，适配 v1_20_R1 |
| 表示 | 原版物品组件、聊天组件、现代渲染与输入 | 原始 NBT、流式 JSON、Forge 渲染与输入适配 |
| 下行 | NeoForge 自定义载荷 | 旧插件消息分片，Forge 事件通道重组 |
| 业务 | 两端使用 [GuiPacket 协议](client-protocol.md)、同一套配置加载与客户端动作 | 按实际能力协商，未对应到旧物品的组件见[支持范围](compatibility-1201.md) |

单个后端版本仍可能读原版内部类型。物品、区块、实体和采矿等适配要在目标游戏版本复核。Velocity 负责登记消息通道，不转换游戏版本。

## 客户端代码分层


- `client.action`：动作公共抽象、上下文、结果、管理器和脚本运行时。
- `client.action.impl`：具体动作实现。
- `client.evaluator`：Evaluator 公共抽象、工厂和求值上下文。
- `client.evaluator.impl`：具体 Evaluator 实现；列表实现位于 `impl.list`。
- `client.node`：Node 公共抽象、注册表和递归分发器；`NodeResolver` 对应 NI 中由 `BaseActionManager` 持有的节点注册与解析职责。
- `client.node.impl`：每个具体节点一个 `NodeParser` 实现，配置节点通过 Map 解析，即时节点通过转义下划线参数解析；通用数值、字符串和正则辅助逻辑集中在 `NodeSupport`。
- `common`：跨端 GUI/组件/Overlay 数据模型、默认值规则、NBT-like 二进制编解码和 `GuiPacket` envelope。服务端插件和客户端 Mod 都依赖它，运行时分别把它的类打入各自产物。
- `proxy-plugin`：Velocity 侧只注册引擎的两个 Minecraft channel，不读取或修改 payload 内容。
- `common.resource`：资源文件/包清单、SHA-256 和 NBT 序列化；协议同样适用于资源、GUI 外部配置和其它需缓存的文件。

### Node 解析约定

`ActionManager` 持有一个 `NodeResolver`，启动时注册完整的客户端安全节点集合，也允许附属代码通过 `registerNode` 扩展。解析器本身不负责查找节点或管理递归深度：

1. `NodeResolver` 负责 `<node::...>`、私有 `sections`、`<key>`/`<var::key>` 变量节点、section cache 和未知节点边界；`${key}` 按普通文本保留。
2. `NodeParser` 只负责一个节点的配置 Map、即时参数和无参数三种入口。
3. `inherit` 使用隔离的 section cache 解析模板；`when` 只在有值时临时写入 `value`，退出时恢复调用方缓存。
4. 服务端专属的 NBT、PAPI、物品 Lore 等节点保留同名解析器，但客户端只记录 unsupported 事件，不伪造服务端数据。
