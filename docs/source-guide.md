# 源码与 Codex

本页从已经检出 NeigeEngine 仓库开始。只管理服务器配置请先用[快速开始](getting-started.md)。编写附属优先查[面向玩家的 API](server-api.md)和[扩展约定](extension-guide.md)。协议、测试接口及缓存实现可能随版本变化。

## 从问题找代码

下表相对 Java 包 `pers.neige.engine`。例如 `server-plugin · manager.GuiManager` 指该模块源码根下的 `pers/neige/engine/manager/GuiManager.java`。先搜索类和成员名，避免依赖固定行号。

| 问题 | 先查 | 再查 |
| --- | --- | --- |
| 目录没加载、重载回滚 | `server-plugin · config.ConfigFolder`、`NeigeEnginePlugin` | `manager.GuiManager`、`effect.EffectManager#prepareReload`、`migration.UpgradeCheck` |
| 能打开但按钮、输入、槽位无效 | `server-plugin · manager.GuiSlots`、`manager.PostManager` | `client-mod · client.gui.GuiScreen`、`client.gui.component.impl` 和 `client.action.ActionManager` |
| 条件或节点求值不同 | `server-plugin · manager.GuiActionManager`、`manager.ServerVariables` | `client-mod · client.evaluator.EvaluatorFactory`、`client.node.NodeResolver` |
| 名称和颜色误判 | `minecraft-shared · item.ComponentText` 或 `legacy-shared · item.JsonItemText` | 对应端的 `item.ItemComponentView`、`common · utils.condition.string` |
| 血条和实体外观 | `server-plugin · manager.EntityConditionCatalog`、`effect.catalog.EntityModelCatalog` | `client-mod · client.gui.overlay.HealthBarSelector`、`client.effect.world.EntityModelSelector` |
| 模型、粒子和挂件 | `server-plugin · effect.EffectManager` | `client-mod · client.effect.world.WorldEffects`、`client.effect.particle.ParticleEmitter` |
| 导航线不出现 | `server-plugin · effect.navigation.NavigationPackets` | `client-mod · client.effect.navigation.NavigationRoute` 和 `NavigationLine` |
| 转服、握手、资源不同步 | `common · common.network.GuiPacket`、`server-plugin · effect.ClientLink` | `client-mod · client.resource.ClientResourceManager`、各端 `client.ClientBootstrap` 和 `proxy-plugin · proxy.NeigeEngineProxyPlugin` |

## 双版本源码组织

- `common` 是不直接依赖游戏运行时的消息、条件和数据模型。各安装包内含所需类。共享代码不能只在较新的 Java 上运行。
- `server-plugin/src/main` 的业务逻辑和配套资源由两个服务端共用。26.3 平台代码另在 `server-plugin/src/modern`，组件转换在 `minecraft-shared`。1.20.1 由 `server-1201` 和 `legacy-shared` 提供平台、原始标签和分片。
- `client-mod` 提供主线逻辑。`client-1201/shared-client.gradle` 将共用代码同步至构建目录，按 Forge 的游戏 API 调整名称，优先使用 `client-1201` 下同路径的源文件。网络和 Mixin 为加载器专用。修改原始源文件，生成目录只用于查编译结果。
- 给 Forge 加渲染或输入扩展时，先核对 `client-1201` 的 `client.platform`、`client.mixin` 与重映射后的签名。26.3 的 `Identifier` 与 1.20.1 的 `ResourceLocation` 等类型不可直接混编。

## 准备构建

在仓库根对照 `gradle.properties` 和[依赖属性表](getting-started.md#5-从源码构建)。使用本机已有或合法取得的对应版本游戏与依赖 JAR，路径通过本地 Gradle 属性覆盖。不要提交个人路径、运行库或客户端实例。

以 `platform_root` 指向的目录为根，默认是仓库内的 `platforms/`。1.20.1 的文件放在其 `1.20.1/` 子目录。

```text
paper/versions/1.20.1/paper-1.20.1.jar
paper/libraries/
client/libraries/
compile/forge-mapped.jar
compile/srg_to_official.tsrg
compile/renamer.jar
```

先使用 Forge 1.20.1-47.4.1 MDK 的 ForgeGradle，在官方映射 `official`、游戏版本 `1.20.1` 下完成一次开发环境构建。从本机 Gradle 用户目录的 `caches/forge_gradle/` 取以下三个文件，按表中名称放入 `1.20.1/compile/`。只在本机使用这些文件，不随源码分发。

| 缓存路径 | 文件名 |
| --- | --- |
| `minecraft_user_repo/net/minecraftforge/forge/1.20.1-47.4.1_mapped_official_1.20.1/forge-1.20.1-47.4.1_mapped_official_1.20.1.jar` | `forge-mapped.jar` |
| `minecraft_user_repo/de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412/srg_to_official_1.20.1.tsrg` | `srg_to_official.tsrg` |
| `maven_downloader/net/minecraftforge/ForgeAutoRenamingTool/1.0.6/ForgeAutoRenamingTool-1.0.6-all.jar` | `renamer.jar` |

用 JDK 25 运行项目 Wrapper。先做改动涉及模块的测试，再构建两种发行包。Windows 下把 `./gradlew` 换成 `gradlew.bat`。

```bash
./gradlew :common:test :server-plugin:test :server-1201:test :client-mod:test
./gradlew buildBoth
```

`legacy-shared/java17.gradle` 指定 Java 17 目标。`legacy-shared/forge.gradle` 的 `reobfJar` 负责发行映射。只从模块的 `build/libs/` 取安装包。检查发行 JAR 中的元数据、内置脚本、示例资源及 Mixin；开发用的 `build/dev/` 包不能代替发行包。

## 在 Codex 中使用仓库技能

技能随源码放在 `.agents/skills/neige-engine/`。用仓库根作为 Codex 工作目录，在支持项目技能的会话内输入 `$neige-engine`，或直接让代理读取该目录的 `SKILL.md` 及其引用文件。例如：

> $neige-engine 用当前源码配置一个物品提示框。复用已有物品条件，内联检查描述，给出两版名称样式正反例。

> $neige-engine 追踪导航箭头从 YAML 到两代客户端绘制的流程。标出应改的源码、触发条件和已有测试。

仓库技能以源码为准，按任务加载参考页。它不会自行补齐游戏依赖，也不会开启测试服务器。若在只含发行包的目录工作，先用本手册查部署和排障。

## 变更验收

检查配置、正确输入、拒绝输入和撤销。涉及网络要对照[协议](client-protocol.md)和版本协商。涉及存储或异步回调要测旧会话、重连和重开。涉及渲染要在实际加载器检查可见效果、重载和释放。参照[测试与排障](testing-and-troubleshooting.md)验证实际操作。

改配置时同步更新源资源和关联教程。文档站在 `docs/`，中文为默认语言，英文正文在 `i18n/en/docusaurus-plugin-content-docs/current/`。两种语言使用相同的文档 ID。执行 `npm ci` 后，用 `npm start` 预览中文，或用 `npm start -- --locale en` 预览英文。`npm run build` 同时构建两个站点，英文位于 `/en/` 子路径。示例原文由源资源生成，修改源文件后重新启动站点。
