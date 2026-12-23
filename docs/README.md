# NeigeEngine 中文手册

**简体中文** · [English](README.en.md) · [在线阅读](https://neige7.github.io/NeigeEngine/) · [赞助致谢](../README.md#赞助致谢)

免费开源，支持 Minecraft 26.3 和 1.20.1。**交流 QQ 群 1136761585**。使用问题请让自己的 Agent 加载[项目 Skill](../.agents/skills/neige-engine/SKILL.md) 并结合源码回答。缺少需要的功能时，请在仓库 Issues 描述需求。

[安装与启动](getting-started.md) · [双版本对照](compatibility-1201.md) · [入门实例](first-menu.md) · [实机图鉴](gallery.md) · [升级](upgrades.md) · [开发与 Codex](source-guide.md)

## 在本地使用

此目录本身就是 Docusaurus 项目。通过仓库根目录的 `gradle.properties` 读取版本号，启动时需要相邻模块的源资源，不需要 Minecraft、数据库或 Java 服务端。锁定的图片依赖要求 Node.js 22 或以上，推荐使用本项目已验证的 Node.js 24。在本目录执行以下命令。

```bash
npm ci
npm start
```

开发服务器默认预览中文。预览英文时改用 `npm start -- --locale en`。生产构建使用 `npm run build`，一次生成默认的简体中文站和 `en/` 下的英文站。执行 `npm run serve` 后，在浏览器里用导航栏语言菜单切换当前页面。两种语言各有独立的本地搜索索引，仅在生产构建后生成。请通过网页服务验证路由与搜索。

部署到子路径时，把 `DOCS_URL` 设置为站点来源，`DOCS_BASE_URL` 设置为以斜杠开头、结尾的路径，例如在 Git Bash 中执行下列命令。发布的是生成的 `build/` 内容。将搜索索引和 HTML 设为可重新验证缓存，更新时一起替换。

```bash
MSYS2_ENV_CONV_EXCL=DOCS_BASE_URL DOCS_URL=https://neige7.github.io DOCS_BASE_URL=/NeigeEngine/ npm run build
```

## GitHub Pages

只改中英文 README、文档站或 Skill 时，推送到 `main` 仍会更新 Pages，无需升级引擎版本。[自动构建规则](../README.md#github-自动构建)列出了跳过 Release 的路径。

1. 将 `main` 推送到 GitHub。等待 [NeigeEngine Pages](../.github/workflows/pages.yml) 成功，它会创建或更新独立的 `gh-pages` 分支。也可以把已有的本地 `gh-pages` 一起推送。
2. 在仓库 **Settings → Pages → Build and deployment** 中选择 **Deploy from a branch**，分支选 `gh-pages`，目录选 `/(root)`，保存。站点地址以该页面显示的链接为准。
3. 后续只需修改 `main` 中的文档、配置或资源。工作流用 Node.js 24 构建，按仓库所有者和名称计算网址，将静态文件及 `.nojekyll` 写到分支根目录，并请求 GitHub Pages 发布。不要在 `gh-pages` 手改生成文件。

文档和 Release 均使用 GitHub 提供的临时令牌，无需配置个人令牌或开放拉取请求审批权限。仓库策略需要允许 Actions 写入对应的发布分支和标签。如首次推送时尚未启用 Pages，选择分支并保存后也可在 Actions 中重新运行文档工作流。

## 目录与更新

- 简体中文正文放在本目录，英文同名文件放在 [英文手册目录](i18n/en/docusaurus-plugin-content-docs/current/)。新增文章在 [sidebars.js](sidebars.js) 登记一次，两种语言共用文档 ID 和路由。正文互链使用相对 `.md` 文件名，锚点对应当前语言的标题。截图共用 [images](images/)，分别写明版本、现象和复现入口。
- [首页](src/pages/index.js) 使用 Docusaurus 的 `translate`。英文文案在 [code.json](i18n/en/code.json)，导航与页脚在 [docusaurus-theme-classic](i18n/en/docusaurus-theme-classic/)，侧栏和示例标题在 [current.json](i18n/en/docusaurus-plugin-content-docs/current.json)。修改首页、栏目或导航后，可执行 `npx docusaurus write-translations --locale en` 提取新增词条，再补齐译文。[首页样式](src/pages/index.module.css)和[全站样式](src/css/custom.css)由两种语言共用。
- [示例目录](scripts/catalog.js) 记录源文件与用法页。[生成脚本](scripts/samples.js) 启动和构建时生成两套 `samples/`，把源码链接改写成当前语言的示例页。YAML 与 JSON 保留随包原文。新增迁移指导时在 [英文迁移目录](i18n/en/migrations/) 添加同名译稿。修改源文件后重启开发服务器。
- 提交前在仓库根目录运行 `python -B .agents/skills/neige-engine/scripts/check_sources.py` 检查手册缺译和 [Skill](../.agents/skills/neige-engine/SKILL.md) 引用，再在本目录运行 `npm run build`，处理失效链接、锚点和图片。不要提交 `node_modules/`、`.docusaurus/`、两处 `samples/` 或 `build/`。

## 按功能阅读

- **安装与管理**　[快速开始](getting-started.md) · [双版本安装与功能对照](compatibility-1201.md) · [制作第一个菜单](first-menu.md) · [配置实例](recipes.md) · [实机图鉴](gallery.md) · [版本升级与迁移指导](upgrades.md) · [服务端配置与控制接口](server-configuration.md) · [资源包与本机缓存](resources.md) · [测试与排障](testing-and-troubleshooting.md)
- **界面与交互**　[GUI 配置参考](gui-schema.md) · [多输入框与多行编辑](gui-inputs.md) · [GUI 变量同步](gui-sync.md) · [槽位持久化](storage.md) · [自定义物品提示框](tooltips.md) · [HUD 与世界 GUI](overlays.md) · [生物与首领血条](health-bars.md) · [原版界面自定义绘制](native-gui.md) · [GUI 和 HUD 资源字体](resource-fonts.md)
- **动作与变量**　[动作与 Nashorn 脚本](actions-and-scripting.md) · [动作速查](action-reference.md) · [求值器、条件和节点](expressions.md) · [服务端变量与节点](variables.md) · [客户端自定义节点](client-nodes.md) · [鼠标、组合键、按键序列与改键页](key-sequences.md) · [客户端事件](events.md)
- **物品与实体**　[物品匹配与数据组件](item-matching-audit.md) · [实体条件与规则](entity-rules.md) · [物品、装备与方块展示](item-models.md) · [生物模型与动作](living-models.md) · [特殊武器和连续动作](weapons.md) · [按手持物切换武器动作](weapon-animations.md) · [自定义方块](custom-blocks.md)
- **场景与镜头**　[场景预设与播放](effects.md) · [镜头聚焦与关键帧](camera.md) · [保存和重新载入镜头草稿](camera-drafts.md) · [基岩粒子](particles.md) · [空间声音与世界贴图](world-media.md) · [轨迹、方块震波和世界 GIF](trails.md) · [玩家环境效果](environment.md) · [屏幕叠色、暗角、模糊和转场](screenfx.md) · [六面天空和屏幕后处理](sky-render.md)
- **世界与多人**　[地图、世界标记与状态血条](map.md) · [图片地图与管理员校准](image-map.md) · [步行导航](navigation.md) · [区域事件](regions.md) · [附近语音和自选频道](voice.md) · [玩家原地撤权与恢复](dynamic-access.md) · [NPC 外观和技能接入](integrations.md)
- **开发与验证**　[双端架构与数据流](architecture.md) · [NeigeEngine 服务端 API](server-api.md) · [连接状态与监听卸载](lifecycle.md) · [自定义方块身份 API](custom-blocks-api.md) · [Paper/Folia 适配说明](paper-folia.md) · [实体与物品渲染验收](render-load.md) · [扩展开发](extension-guide.md) · [客户端协议](client-protocol.md) · [源码与 Codex](source-guide.md)
