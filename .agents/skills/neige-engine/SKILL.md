---
name: neige-engine
description: 在 NeigeEngine 源码仓库中配置、排查、开发和验证 Minecraft 双端引擎。涉及 YAML、多文件规则、GUI 与槽位、NeigeItems 动作和条件、Nashorn、模型动画、视听特效、按键、地图、导航、语音、区域、方块、附属 API、迁移、协议或双版本兼容时使用。 Use for NeigeEngine setup, troubleshooting, YAML, menus, actions, models, multiplayer, add-ons, bilingual Docusaurus docs and testing on Paper/Folia 26.3 with NeoForge or Paper 1.20.1 with Forge.
---

# NeigeEngine

## English

For 1.12.0, verify [long-distance walking routes](references/world.md) on both clients. Check that the trail extends as chunks load and that reaching the end of a `partial` route does not trigger arrival.

For 1.11.0, verify [local resource reuse](references/runtime.md) and [item previews, tooltip fields, text fitting, mouse actions and input submission](references/gui.md) on both clients. Encode item stacks for the target version. Keep a submit button for older clients.

For 1.10.1, check [client scripts](references/actions.md) on Forge and NeoForge with Nashorn 15.11.10. Verify button actions, post callbacks and blocked Java access. Use the full NeigeItems 1.22.3 plugin on the backend.

For 1.10.0, check [player models and weapon phases](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/compatibility-1201.md#player-motion) on both clients. Test hand rendering, emotes, bow cancellation and confirmed shots. Only distribute shareable plaintext YSM projects.

For 1.9.0, verify custom chat, player head models, pose holds, entity and hand glow and model bloom on [both clients](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/compatibility-1201.md#bloom-180).

Answer in the user's language. For English requests, start with the [English manual](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/source-guide.md) and the matching source in this checkout. Load only the relevant shared symbol maps below. Their notes are in Chinese. Keep identifiers, configuration keys, command names and paths unchanged.

| Task | Source map | English manual |
| --- | --- | --- |
| Installation, releases, resources, protocol, API | [Runtime](references/runtime.md) | [Setup](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/getting-started.md) · [Server API](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/server-api.md) |
| Menus, forms, slots, HUDs, tooltips, health bars | [GUI](references/gui.md) | [Components](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/gui-schema.md) |
| Actions, scripts, conditions, variables, keys, events | [Actions](references/actions.md) | [Actions](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/action-reference.md) |
| Item and entity rules, models, weapons, blocks | [Items](references/items.md) | [Items](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/item-matching-audit.md) · [Entities](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/entity-rules.md) |
| Animation, cameras, particles, sound, bloom, rendering | [Effects](references/scenes.md) | [Presets](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/effects.md) · [Model bloom](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/effects.md#model-bloom) |
| Maps, navigation, regions, timers, voice, integrations | [World](references/world.md) | [Maps](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/map.md) · [Regions](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/regions.md) |
| Builds, testing and both documentation locales | [Verification](references/verify.md) | [Tests](../../../docs/i18n/en/docusaurus-plugin-content-docs/current/testing-and-troubleshooting.md) |

Source references such as `server-plugin:manager.GuiManager#open` identify a module and a class or member relative to `pers.neige.engine`. Check `gradle.properties`, module builds, bundled examples, loaders and tests. Trace parsing, permission checks, transport, rendering and cleanup on each relevant version. Preserve local changes and IDs. Prefer configuration or public APIs when sufficient. Give paths, reload steps, positive and negative checks, rollback and any untested limits. Use isolated test instances. Without source, answer from the matching manual and flag unverified implementation details.

When updating the manual, keep Chinese and English pages under the same document ID. Follow the [bilingual site guide](../../../docs/README.en.md) and run `python -B .agents/skills/neige-engine/scripts/check_sources.py` from the repository root.

## 中文

1.12.0 在两版分别验证[远距离步行导航](references/world.md)。检查区块送达后路线是否延长，走到 `partial` 路段的末格时不能误报到达。

1.11.0 在两版分别检查[底包免下载和覆盖](references/runtime.md)及[物品预览、提示节点、标签适宽、鼠标与表单](references/gui.md)。展示栈按目标游戏版本编码。旧客户端保留提交按钮。

1.10.1 的 Forge 和 NeoForge 均内置 Nashorn 15.11.10。后端使用 NeigeItems 1.22.3 完整插件，按[脚本指引](references/actions.md)核对按钮、post 回调和客户端 Java 访问限制。

1.10.0 的[玩家模型与武器阶段](../../../docs/compatibility-1201.md#player-motion)须双版本核对手臂实绘、表情、拉弓取消和实际射击。明文 YSM 工程仅放可分发资源。

1.9.0 起，聊天接管、玩家头颅模型、姿态定格、实体与手持辉光、模型泛光均按[双版本范围](../../../docs/compatibility-1201.md#bloom-180)核查。

从当前检出的仓库回答。先识别用户要的是配置、附属、引擎改动、故障复现还是文档。只加载命中的参考页。检查已有差异，保留用户改动。如有 `AGENTS.md`，遵循其适用范围内的指引。引擎根目录有 `settings.gradle`、`common/`、`server-plugin/` 和 `client-mod/`。若仅有运行包，按相同版本的手册回答，说明哪些实现细节尚未核实。

## 选择入口

| 任务 | 参考 |
| --- | --- |
| 安装、资源、协商、命令、迁移、双版本构建、公开 API | [运行与平台](references/runtime.md) |
| 菜单、布局、模板、输入、媒体、原版界面、HUD、投影、提示、槽位、血条 | [界面和存储](references/gui.md) |
| 动作、脚本、求值器、条件、节点、PAPI、按键、事件 | [执行和输入](references/actions.md) |
| 物品、实体、装备、模型选择、武器、自定义方块 | [规则与交互](references/items.md) |
| 相机、模型骨骼、动画、粒子、声音、世界面片、轨迹、环境、辉光、着色器、扩展工厂 | [场景绘制](references/scenes.md) |
| 地图、校准、导航、区域、时钟、频道和第三方插件 | [世界与多人](references/world.md) |
| 构建、测试、回归、截图和网站维护 | [验证与交付](references/verify.md) |

## 使用源码

1. 从 `gradle.properties`、对应模块的构建文件和 `server-plugin/src/main/resources/` 确认目标版本、配置目录、示例 ID 和启用条件。用户没有指定单版时，检查两种加载器。示例是用法，精确边界由当前读取器、校验器与测试决定。
2. 参考页的 `模块:包.类#成员` 相对 `pers.neige.engine`。如 `server-plugin:manager.GuiManager#open` 对应 `server-plugin/src/main/java/pers/neige/engine/manager/GuiManager.java` 中的 `open`。分版本源码还查 `src/modern/java`、`minecraft-shared` 和 `legacy-shared`。按符号搜索同名重载和调用方，不写行号。不要修改 `build/` 下的生成源码。
3. 追踪一条完整路径。先找配置读取、默认值和失败行为，再看协议字段、能力位、玩家权限、两端实际消费、释放及验证。只修改配置时不要动引擎。能用附属完成的需求优先查 `server-plugin:api.NeigeEngineApi` 与 `server-plugin:api.EnginePlayer`。
4. 给服主返回路径明确的完整 YAML 或标清插入位置的片段。使用 kebab-case，字段逐项附单行中文注释，写出重载、触发、正反例和撤销步骤。保留用户已有 ID。公开配置不得包含私有逻辑和凭据。
5. 只在受管测试环境执行验证。检查实际行为和失败证据，不以能力位、构建成功或截图单独证明整套功能。交付时区分测过的环境、已实现但未测的场景与原版限制。

## 变更后的自检

升版时对照 `gradle.properties` 核对中英文 README、技能指引、安装表和升级页。同步 `migrations/index.yml`、对应版本的迁移指导及英文译文，验证实际升级提示和旧配置行为。

从引擎仓库根运行 `python -B .agents/skills/neige-engine/scripts/check_sources.py`，检查本技能的源码引用、文档和配置目录覆盖。该命令不启动游戏。改动接口、文档或真实行为时，继续按[验证与交付](references/verify.md)选择相应测试。
