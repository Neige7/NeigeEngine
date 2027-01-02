# NeigeEngine 1.12.0

**简体中文** · [English](README.en.md)

**免费开源的 Minecraft 双端引擎，支持 26.3 和 1.20.1。** 在服务端用 YAML、NeigeItems 动作与条件定义玩法，在客户端显示界面、模型、粒子与导航，并响应玩家操作。

[中文手册](docs/README.md) · [快速安装](docs/getting-started.md) · [第一个菜单](docs/first-menu.md) · [实机图鉴](docs/gallery.md) · [Codex Skill](.agents/skills/neige-engine/SKILL.md) · [赞助致谢](#赞助致谢) · [GPLv3](LICENSE)

[![NeoForge 26.3 实机中的羽翼工坊，选择月潮配色试穿](docs/images/sunfall-atelier-zh.png)](https://neige7.github.io/NeigeEngine/gallery/#wing-atelier)

**[下载羽翼工坊示例](https://neige7.github.io/NeigeEngine/downloads/NeigeEngine-Sunfall-Atelier.zip)** · [看振翅和光影实机对照](https://neige7.github.io/NeigeEngine/gallery/#wing-skinning) · [看 Forge 的贴地导航](docs/images/forge-navigation.png)

在测试服合并示例配置和资源，重载并重连后执行 `/neigeengine open sun-atelier-zh`。选择配色、摘下日轮，再切换第三人称看羽翼动作。两个游戏版本共用同一份示例，光影可选。

两版客户端都能直接加载 [Blockbench 自由模型](docs/effects.md#blockbench)和基岩模型。内置的 `prism.bbmodel` 演示了网格、旋转 UV、多贴图和骨骼动画。

用 [aurora.bbmodel](docs/effects.md#model-animation) 查看四元数与全局旋转、加权蒙皮、动态贴图和独立发光层。两种模型共用 [MoLang 动画表达式](docs/effects.md#model-molang)。自由模型可选用 [Iris 和 Oculus 的 LabPBR 光影](docs/effects.md#pbr-study)。

1.12.0 为两版客户端加入[远距离步行导航](docs/navigation.md#远距离导航)。目标超过 160 步时，客户端会分段规划，随前方区块加载延长路线。更新对应版本的 Mod 后即可沿用原有指令和预设，[无需手动迁移](server-plugin/src/main/resources/migrations/1.12.0.md)。

1.11.0 为两个版本加入[常驻本地底包](docs/resources.md)、[物品提示节点](docs/tooltips.md)、[物品预览、适宽文字和鼠标交互](docs/gui-schema.md)，以及[输入样式和条件回车提交](docs/gui-inputs.md)。[无需手动迁移](server-plugin/src/main/resources/migrations/1.11.0.md)，启用前请更新对应版本的客户端和服务端。

1.10.1 将两个客户端的 Nashorn 更新到 15.11.10，与 NeigeItems 1.22.3 一致。更新对应的 Mod 后重启客户端，[无需手动迁移](server-plugin/src/main/resources/migrations/1.10.1.md)。

1.10.0 为两个版本加入[玩家分层动作、控制器、动态骨骼、双手挂点和第一人称手臂](docs/living-models.md)，支持[挥击、蓄力、取消和松弦](docs/weapon-animations.md)。可试用明文 YSM spec 2 玩家工程，支持范围与限制见[双版本对照](docs/compatibility-1201.md#player-motion)。

1.9.0 起，Forge 1.20.1 与 NeoForge 26.3 都支持[聊天接管与玩家头颅模型](docs/extension-guide.md#client-surfaces)、[原版生物姿态定格与恢复](docs/camera.md#camera-timing)、[手持与实体辉光](docs/item-models.md)和[模型泛光](docs/effects.md#model-bloom)。近远光晕可沿用发光层或使用独立遮罩，由 `entity-glow` 统一控制。

## 安装

从 [GitHub Releases](https://github.com/Neige7/NeigeEngine/releases) 下载同一 MC 版本的 `ServerPlugin` 和 `ClientMod`。通过 Velocity 连接时再下载 `Velocity-ProxyPlugin`，两个游戏版本共用这一份。升级前先把旧 JAR 移出加载目录。

| Minecraft | 后端 | 客户端 | 游戏与后端 Java |
| --- | --- | --- | --- |
| 26.3 | Paper 或 Folia | NeoForge 26.3.0.117 | 25 |
| 1.20.1 | Paper build 117 | Forge 47.4.1 | 17 |

从同一 Release 的 **Assets** 下载 `MySQLSaferModified-1.2.7.jar`，与[仓库中的文件](libs/MySQLSaferModified-1.2.7.jar)相同。每个后端的 `plugins/` 放一份，同时安装对应的 NeigeEngine 插件和另行下载的 NeigeItems。配置好数据库后，将同版 Mod 放进玩家的游戏实例。使用 Velocity 时还要在代理上安装代理插件，代理运行 Java 25。详见[双版本对照](docs/compatibility-1201.md)。

后端通过 NeigeItems 内置的 bStats 上报基础使用统计（项目 ID `36170`）。如需关闭，在后端 `plugins/bStats/config.yml` 中设置 `enabled: false` 并重启。此开关由多个插件共用，详见[统计说明](docs/server-configuration.md#bstats)。

## 使用问题请问自己的 Agent

本项目由 **Neige（QQ 2468629609）纯 AI 开发**。欢迎加入 **QQ 群 1136761585** 交流。使用和配置问题请先问自己的 Agent，作者不提供私聊答疑。

1. 把本仓库完整拉到本地，用 Codex 或其他支持 Skill 的 Agent 打开项目根目录。
2. 让 Agent 安装或加载仓库里的 [`neige-engine` Skill](.agents/skills/neige-engine/SKILL.md)。Codex 支持直接使用项目技能。若没有自动发现，就让它先读这份文件和按需引用的资料。
3. 告诉它游戏版本、使用场景和预期效果，让它对照当前源码和文档回答。下面这段可以直接发给它。

> $neige-engine 我用 Paper 1.20.1 和 Forge。请做一个只对指定物品显示的自定义提示框，给出完整配置、文件位置、重载命令和验证方法。

建议选用 OpenAI、Anthropic 或 Google 的前沿模型来读源码和修改配置。不建议使用 DeepSeek（DS）、豆包、GLM 等模型操作本项目。

如果现有功能确实无法满足需求，请在本仓库的 **Issues** 提交使用场景、预期行为和已尝试的方案。报告故障时附上版本、最小复现步骤和脱敏后的报错。

## 赞助致谢

感谢以下朋友的慷慨捐赠！每笔捐赠同时支持 NeigeEngine、NeigeMobs、NeigeDungeon 和 [NeigeAttribute](https://github.com/Neige7/NeigeAttribute) 的开发与维护。

| 赞助者 | 赞助金额 |
| --- | ---: |
| ki | 2200 元 |
| 11 | 500 元 |
| fake | 426 元 |
| 今夕 | 100 元 |
| 扎啤奶蛙 | 100 元 |
| 云 | 100 元 |
| 午夜 | 100 元 |
| 枕头 | 100 元 |
| 绝世嘉豪 | 100 元 |

如果 NeigeEngine、NeigeMobs、NeigeDungeon 或 NeigeAttribute 对你有帮助，欢迎[在爱发电支持 Neige](https://ifdian.net/a/Neige)。

## 开发

- 按[构建说明](docs/getting-started.md#5-从源码构建)准备游戏库，将改版 Nashorn 15.11.10 和 POM 安装到本地 Maven。用 JDK 25 执行 `bash gradlew buildBoth`，Windows 使用 `gradlew.bat buildBoth`。客户端和服务端各自从模块的 `build/libs/` 取包。
- NeigeItems 通过 Maven 解析。MySQLSaferModified 完整插件随仓库提供，运行时单独安装。两者均为编译期引用，不会打进引擎。
- 在 `docs/` 下执行 `npm ci` 后，用 `npm start` 预览中文，`npm start -- --locale en` 预览英文，`npm run build` 一次构建两种语言。阅读[源码索引](docs/source-guide.md)和[附属开发接口](docs/server-api.md)了解扩展方式。

## GitHub 自动构建

推送到 `main` 时，如果所有改动都在根目录的 `README.md`、`README.en.md`、`docs/` 或 `.agents/skills/` 中，Pages 照常更新文档，跳过引擎构建和发布。

只要同一次推送还改动了其他文件，[Release 工作流](.github/workflows/release.yml)就会准备游戏编译库，用项目 Wrapper 执行 `buildBoth`。测试通过后，GitHub Release 提供两套插件和 Mod、共用的 Velocity 插件及独立的 MySQLSaferModified 前置。对应关系见[安装包对照表](docs/compatibility-1201.md)。

正式发布前请更新 `gradle.properties` 的 `version`。每个版本首次发布使用版本号作为标签，例如 `1.0.0`。同一版本的其他提交以 `1.0.0-build.<提交号>` 预发布，不覆盖正式版。重复运行已发布的提交会跳过发布。

[文档工作流](.github/workflows/pages.yml)独立更新 `gh-pages`。首次启用请按[GitHub Pages 设置](docs/README.md#github-pages)选择该分支的根目录。两个工作流均可在 Actions 中选择 `main` 手动运行。

## 许可

NeigeEngine 采用 [GNU 通用公共许可证第 3 版](LICENSE)（`GPL-3.0-only`）。随附的第三方组件保留各自的许可和版权声明。

远距离导航的设计参考了 [EntityStudio 的分层寻路思路](https://github.com/Low-Drag-MC/EntityStudio/tree/028be6176d35d467569585c69fa7b7e1a6609662/src/main/java/com/lowdragmc/entitystudio/core/navigation)（[Copyright (c) 2026 KilaBash](https://github.com/Low-Drag-MC/EntityStudio/blob/028be6176d35d467569585c69fa7b7e1a6609662/NOTICE)，[LGPL-3.0-only](https://github.com/Low-Drag-MC/EntityStudio/blob/028be6176d35d467569585c69fa7b7e1a6609662/LICENSE)）。NeigeEngine 基于自身的步行寻路代码独立实现此功能，未链接或随包分发 EntityStudio 的代码或资源。
