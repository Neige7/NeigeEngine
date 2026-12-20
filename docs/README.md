# NeigeEngine 中文手册

免费开源，支持 Minecraft 26.3 和 1.20.1。**交流 QQ 群 1136761585**。使用问题请让自己的 Agent 加载[项目 Skill](../.agents/skills/neige-engine/SKILL.md) 并结合源码回答。缺少需要的功能时，请在仓库 Issues 描述需求。

[安装与启动](getting-started.md) · [双版本对照](compatibility-1201.md) · [入门实例](first-menu.md) · [实机图鉴](gallery.md) · [升级](upgrades.md) · [开发与 Codex](source-guide.md)

## 在本地使用

此目录本身就是 Docusaurus 项目。通过仓库根目录的 `gradle.properties` 读取版本号，启动时需要相邻模块的源资源，不需要 Minecraft、数据库或 Java 服务端。锁定的图片依赖要求 Node.js 22 或以上，推荐使用本项目已验证的 Node.js 24。在本目录执行以下命令。

```bash
npm ci
npm start
```

构建发布文件请用 `npm run build`，在本机执行 `npm run serve` 核对 `build/`。中文与英文搜索在生产构建后生成，通过网页服务访问。不要双击静态 HTML 测试路由与搜索。

部署到子路径时，把 `DOCS_URL` 设置为站点来源，`DOCS_BASE_URL` 设置为以斜杠开头、结尾的路径，例如在 Git Bash 中执行下列命令。发布的是生成的 `build/` 内容。将搜索索引和 HTML 设为可重新验证缓存，更新时一起替换。

```bash
MSYS2_ENV_CONV_EXCL=DOCS_BASE_URL DOCS_URL=https://neige7.github.io DOCS_BASE_URL=/NeigeEngine/ npm run build
```

## GitHub Pages

1. 将 `main` 推送到 GitHub。等待 [NeigeEngine Pages](../.github/workflows/pages.yml) 成功，它会创建或更新独立的 `gh-pages` 分支。也可以把已有的本地 `gh-pages` 一起推送。
2. 在仓库 **Settings → Pages → Build and deployment** 中选择 **Deploy from a branch**，分支选 `gh-pages`，目录选 `/(root)`，保存。站点地址以该页面显示的链接为准。
3. 后续只需修改 `main` 中的文档、配置或资源。工作流用 Node.js 24 构建，按仓库所有者和名称计算网址，将静态文件及 `.nojekyll` 写到分支根目录，并请求 GitHub Pages 发布。不要在 `gh-pages` 手改生成文件。

文档和 Release 均使用 GitHub 提供的临时令牌，无需配置个人令牌或开放拉取请求审批权限。仓库策略需要允许 Actions 写入对应的发布分支和标签。如首次推送时尚未启用 Pages，选择分支并保存后也可在 Actions 中重新运行文档工作流。

## 目录与更新

- 正文是本目录的 Markdown。按 [sidebars.js](sidebars.js) 显式收录，新增文章请同时接入对应栏目。站内引用用相对 `.md` 文件名。截图在 [images](images/)，用 Markdown 插图，注明版本、现象和复现入口。
- [示例目录](scripts/catalog.js) 描述随包配置、模型与粒子 JSON、迁移指导的来源与阅读入口。[生成脚本](scripts/samples.js) 在启动和构建时重新生成 `samples/`，站内把指向源码资源的链接转成示例页。编辑源资源，不手改生成目录。内置示例改变后重启开发服务器。
- 首页在 [src/pages/index.js](src/pages/index.js)，样式在 [首页样式](src/pages/index.module.css)和[全站样式](src/css/custom.css)。默认只生成中文站，使用本地搜索索引。
- 提交前运行 `npm run build`，处理失效链接、锚点和图片。修改接口或配置时对照[仓库 Skill](../.agents/skills/neige-engine/SKILL.md) 的源码索引。不要提交 `node_modules/`、`.docusaurus/`、`samples/` 或 `build/`。

## 按功能阅读

- **安装与管理**　[快速开始](getting-started.md) · [双版本安装与功能对照](compatibility-1201.md) · [制作第一个菜单](first-menu.md) · [配置实例](recipes.md) · [实机图鉴](gallery.md) · [版本升级与迁移指导](upgrades.md) · [服务端配置与控制接口](server-configuration.md) · [资源包与本机缓存](resources.md) · [测试与排障](testing-and-troubleshooting.md)
- **界面与交互**　[GUI 配置参考](gui-schema.md) · [多输入框与多行编辑](gui-inputs.md) · [GUI 变量同步](gui-sync.md) · [槽位持久化](storage.md) · [自定义物品提示框](tooltips.md) · [HUD 与世界 GUI](overlays.md) · [生物与首领血条](health-bars.md) · [原版界面自定义绘制](native-gui.md) · [GUI 和 HUD 资源字体](resource-fonts.md)
- **动作与变量**　[动作与 Nashorn 脚本](actions-and-scripting.md) · [动作速查](action-reference.md) · [求值器、条件和节点](expressions.md) · [服务端变量与节点](variables.md) · [客户端自定义节点](client-nodes.md) · [鼠标、组合键、按键序列与改键页](key-sequences.md) · [客户端事件](events.md)
- **物品与实体**　[物品匹配与数据组件](item-matching-audit.md) · [实体条件与规则](entity-rules.md) · [物品、装备与方块展示](item-models.md) · [生物模型与动作](living-models.md) · [特殊武器和连续动作](weapons.md) · [按手持物切换武器动作](weapon-animations.md) · [自定义方块](custom-blocks.md)
- **场景与镜头**　[场景预设与播放](effects.md) · [镜头聚焦与关键帧](camera.md) · [保存和重新载入镜头草稿](camera-drafts.md) · [基岩粒子](particles.md) · [空间声音与世界贴图](world-media.md) · [轨迹、方块震波和世界 GIF](trails.md) · [玩家环境效果](environment.md) · [屏幕叠色、暗角、模糊和转场](screenfx.md) · [六面天空和屏幕后处理](sky-render.md)
- **世界与多人**　[地图、世界标记与状态血条](map.md) · [图片地图与管理员校准](image-map.md) · [步行导航](navigation.md) · [区域事件](regions.md) · [附近语音和自选频道](voice.md) · [玩家原地撤权与恢复](dynamic-access.md) · [NPC 外观和技能接入](integrations.md)
- **开发与验证**　[双端架构与数据流](architecture.md) · [NeigeEngine 服务端 API](server-api.md) · [连接状态与监听卸载](lifecycle.md) · [自定义方块身份 API](custom-blocks-api.md) · [Paper/Folia 适配说明](paper-folia.md) · [实体与物品渲染验收](render-load.md) · [扩展开发](extension-guide.md) · [客户端协议](client-protocol.md) · [源码与 Codex](source-guide.md)
