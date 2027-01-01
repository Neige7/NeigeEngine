# 运行、资源和平台差异

## 入口与构建

- 先确认用户拿的是 GitHub Release 还是本地构建。自 1.0.2 起，`.github/scripts/package.sh` 把模块 `build/libs/` 中的原包复制到 `build/release/` 并改名。按 MC 版本和平台配对 `ServerPlugin`（后端 `plugins/`）与 `ClientMod`（游戏实例 `mods/`）。`Velocity-ProxyPlugin` 仅放代理 `plugins/`，两版共用。升级时检查旧名称的 JAR 是否仍在加载目录。
- 从 1.0.8 起，`.github/scripts/publish.sh` 在五个引擎包之外直接附上本次提交的 `libs/MySQLSaferModified-1.2.7.jar`。发布前核对该文件与 `gradle/server-dependencies.gradle` 引用一致，保留依赖自己的版本号。每个后端的 `plugins/` 只安装一份，NeigeItems 另行安装。
- 阅读[快速开始](../../../../docs/getting-started.md)、[版本对照](../../../../docs/compatibility-1201.md)和[源码导航](../../../../docs/source-guide.md)。先查仓库根 `build.gradle` 的 `buildAll`、`build1201`、`buildBoth`。Windows 用 `gradlew.bat`，以 JDK 25 驱动。Java 17 是 1.20.1 游戏和后端的运行目标。Velocity 插件使用 Java 25。
- 看[架构](../../../../docs/architecture.md)。服务端入口 `server-plugin:NeigeEnginePlugin#onEnable`、`server-plugin:NeigeEnginePlugin#onDisable`。两个版本共享 `server-plugin/src/main`，平台实现分别在 `server-plugin:platform.ServerAccess` 的 `src/modern` 与 `server-1201:platform.ServerAccess`。Paper/Folia 26.3 共享安装包。1.20.1 的验证范围是 Paper。
- 客户端从 `client-mod:client.NeigeEngineMod` 追到 `client-mod:client.ClientBootstrap#register` 和 `client-1201:client.ClientBootstrap#register`。读 `client-1201/shared-client.gradle` 的排除、同路径覆盖和名称转换。Forge 的事件、Mixin、世界快照和顶点绑定需要核对本地覆盖。`legacy-shared/java17.gradle` 控制字节码，`legacy-shared/forge.gradle` 控制发行映射。
- Forge 47.3.0 缺少 `ResourceLocation` 的 `fromNamespaceAndPath`、`parse` 和 `withDefaultNamespace`。Forge 覆盖类用 `client-1201:client.platform.ResourceLocations`，共享源码中的 `Identifier` 调用由 `client-1201/shared-client.gradle` 转换。检查最终 Forge JAR 对这些方法的引用归属，再用旧版和构建基线验证启动、握手和纹理加载。
- 配置和管理命令查[服务端配置](../../../../docs/server-configuration.md)，读 `server-plugin:NeigeEnginePlugin#onCommand`、`server-plugin:NeigeEnginePlugin#reloadResources`、`server-plugin:config.ConfigFolder#installAll` 和 `server-plugin:config.ConfigFolder#loadPresets`。区分 `config.yml`、`gui/` 第一层和递归多文件目录。各专属目录补全预设类型，只有 `effect-extensions/` 使用自定义类型。区分目录不存在和目录存在但为空，重载失败核对原有定义是否仍可用。

## 握手、连接与资源

- 1.11.0 的[本地底包](../../../../docs/resources.md)由 `client-mod:client.resource.LocalPackFiles` 索引，`client-mod:client.resource.ResourceOverlay` 区分本地命中与临时缓存。核对底包同名文件、请求计数、实际画面、重载及禁用临时包后的还原。客户端配置只使用游戏目录下的相对路径。

- [客户端协议](../../../../docs/client-protocol.md)和[连接事件](../../../../docs/lifecycle.md)。查 `common:common.network.GuiPacket`、`common:common.nbt.NbtCodec`、`common:common.network.ClientCapabilities`。下行 `neigeengine:main`，上行 `neigeengine:action`，代理 `proxy-plugin:proxy.NeigeEngineProxyPlugin#onPluginMessage`。基础能力集合在 `common:common.network.ClientCapabilities#SUPPORTED`，扩展集合在 `common:common.network.ClientCapabilities#SUPPORTED_EXTRA`，协议号在 `common:common.network.ClientCapabilities#PROTOCOL`。位值只在各自字段内有意义。先查当前连接的协商结果。
- 从 `server-plugin:NeigeEnginePlugin#onRegisterChannel`、`server-plugin:NeigeEnginePlugin#onPluginMessageReceived` 到 `server-plugin:effect.EffectManager#report`、`server-plugin:event.ClientLinkEvent`。查 `client-mod:client.effect.ClientNegotiation#tick`。对 1.20.1 超过插件消息上限的下行，查 `legacy-shared:legacy.PluginFrames#send`、`legacy-shared:legacy.PluginFrames#accept` 和 `client-1201:client.ClientBootstrap#receive`。按同连接、同序号、连续偏移核对重组与退出重置。
- 转服时，区分玩家真正断线和在同一 Velocity 连接上更换后端。检查 `client-1201:client.mixin.ConnectionFilterMixin` 与 Forge 的 `NetworkHooks.sendMCRegistryPackets`。确认同一通道不会重复安装过滤器，正常的频道注册仍会执行。用 `client-nodes` 往返两端，检查 `client.duplicate-filters`、双方在线状态及节点结果。
- [资源下载](../../../../docs/resources.md)从 `server-plugin:resource.ResourceCacheManager#scan`、`server-plugin:resource.ResourceCacheManager#handleRequest` 到 `common:common.resource.ResourceManifest`，再到 `client-mod:client.resource.ClientResourceManager#receiveManifest`、`client-mod:client.resource.ClientResourceManager#receiveData` 及 `client-mod:client.resource.ClientResourceManager#disconnect`。查 `resources/`、包标记、自动同步限额、摘要、开发覆盖和玩家的选择。区分下载完成、挂载生效与本帧实际纹理。对照两个客户端的 `PackFactory`。

## 升级与附属

- [bStats](../../../../docs/server-configuration.md#bstats) 查 `server-plugin:NeigeEnginePlugin#onEnable`、`server-plugin:EngineMetrics#start`、`server-plugin:EngineMetrics#startFolia` 和 `server-plugin:NeigeEnginePlugin#onDisable`。项目 ID 为 `36170`。两个后端模块共用 NeigeItems 运行时的 bStats，Maven API 包不带该库。Paper 使用 Bukkit 入口，Folia 通过全局区域调度器执行采集。检查后端共享开关、重载不重复注册及停服释放。测试使用本地接收端，不向线上项目提交测试数据。
- [升级指导](../../../../docs/upgrades.md)。看 `server-plugin:migration.UpgradeCheck#prepare`、`server-plugin:migration.UpgradeCheck#report`、`server-plugin:migration.UpgradeCheck#createDirectory`、`server-plugin:migration.MigrationGuide` 与 `server-plugin:NeigeEnginePlugin#onServerLoad`。核对 `migrations/` 内索引、版本指导、受影响内容探测、提示严重度和提取结果。首装、无须处理、同名目录、跨过多版各看一次。不要覆盖已有迁移资料。
- [服务端 API](../../../../docs/server-api.md)、[线程](../../../../docs/paper-folia.md)、[附属开发](../../../../docs/extension-guide.md)。优先查 `server-plugin:api.NeigeEngineApi#player` 与 `server-plugin:api.EnginePlayer#check`。重连重取玩家视图。玩家数据回所属调度器，区块操作在所属区域，异步回调检查原会话。分析公开签名时区分重新编译、冻结旧调用方的加载、实际行为和资源释放。内部实现包与本机测试接口不作为稳定 API。
