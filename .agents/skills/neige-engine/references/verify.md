# 验证与交付

按改动选择最直接的验证。独立引擎仓库不自带完整 Minecraft 客户端、服务端或测试数据库。缺少这些环境时先做可用检查，给出具体缺口，不捏造实机结论。

## 本仓库

- 对照[配置实例](../../../../docs/recipes.md)和实际源资源，确认完整文件与局部片段的插入位置，检查被引用 ID、同名条目和禁用开关。保留原配置，故意构造无效输入只在隔离环境做。验证重载能保留旧的有效定义。
- 用本仓库 Wrapper。按[平台库准备说明](../../../../docs/getting-started.md#5-从源码构建)核对 `platform_root`。可用 JDK 25 跑 `./gradlew :common:test :server-plugin:test :client-mod:test :server-1201:test`，再按影响执行 `./gradlew buildBoth`。只有旧版直连时用 `./gradlew build1201`，旧版代理另加 `:proxy-plugin:build`。核对两个发行包的元数据、字节码、脚本和资源，与实机正在加载的 JAR 对照。
- 文档在 `docs/`。读 `docs/README.md`、`docs/sidebars.js`、`docs/scripts/catalog.js` 与 `docs/scripts/samples.js`。默认中文正文与 `docs/i18n/en/docusaurus-plugin-content-docs/current/` 下同名英文页一起更新。迁移原文取打包源文件，译文放 `docs/i18n/en/migrations/`。新增页面入侧栏，同步导航和首页词条。仓库介绍同时更新 `README.md` 与 `README.en.md`。用 Node.js 22 或以上执行 `npm ci`、`npm run build`，再从本机静态服务检查语言切换、双语搜索、锚点、手机布局和子路径。
- 文档导航栏和浏览器标签页共用 `docs/docusaurus.config.js` 的 `siteIcon`。替换 `docs/static/img/neige-engine.jpg` 后，检查子路径下两处图标都能加载，导航栏的缩放没有裁掉标志。
- 文档导航栏与首页的 GitHub 入口共用 `docs/docusaurus.config.js` 中的 `repositoryUrl`。检查两种语言都直达 [NeigeEngine 仓库](https://github.com/Neige7/NeigeEngine)，安装页的下载链接仍指向 Releases。
- 赞助致谢同步更新 `README.md`、`README.en.md` 和 `docs/src/pages/index.js` 中两种语言共用的 `sponsors` 名单。同一位赞助者追加赞助时，在原条目上累加金额。新增或更新后按累计赞助金额从高到低排列，同额保留原有相对顺序。昵称原样保留，纯数字昵称也使用字符串。构建后对照两份 README 和中英文首页的 `#sponsors` 区域，逐项核对赞助者原名、顺序和人民币金额，确认四处赞助链接都指向 [Neige 的爱发电主页](https://ifdian.net/a/Neige)。
- 核对 [Release 工作流](../../../../.github/workflows/release.yml) 的路径过滤时，分别检查纯文档推送和混合推送。前者只更新 [Pages](../../../../.github/workflows/pages.yml)，后者仍要构建和发布引擎。服务端随包迁移指导也要触发发布，不要忽略所有 Markdown 文件。
- 技能有新引用时运行 `python -B .agents/skills/neige-engine/scripts/check_sources.py`。脚本只校验引用能定位、目录和手册覆盖，不能判断用法、重载签名和业务语义。

## 实机验证

在隔离的测试服按[手工冒烟测试](../../../../docs/testing-and-troubleshooting.md#2-手工冒烟测试)验证。26.3 分别使用 Paper、Folia 和对应的 NeoForge 客户端。1.20.1 使用 Paper 和对应的 Forge 客户端。测试自动化只操作测试实例，使用回环接口、虚拟键鼠和模拟音频。不要读取启动器账号或占用玩家的输入设备。

| 改动 | 重点检查 |
| --- | --- |
| 配置与资源 | 新安装、无效配置回滚、重载、重新连接、切服时资源替换和缓存释放 |
| 界面与输入 | 真实可见内容、缩放、遮挡、焦点、组合键、消息顺序和失效会话 |
| 槽位与存储 | 取消和成功操作、物品数量、重进、重启和切服后的一致性 |
| 匹配与外观 | 同材质正反例、名称与样式、不同观察者、资源缺失、主动停止与恢复 |
| 场景与世界 | 触发范围、移动与转向、换维度、分区调度、卸载和旧状态释放 |
| 脚本与扩展 | 权限与条件、依赖存在和缺席、异常处理、重复注册与注销 |

首轮收集所有能安全执行的失败，修复后先复测失败点，再对最终构件做一次完整回归。首轮全过且构件不变时无需重复。记录版本、构件身份、动作、预期和实际结果，测试结束后归还配置、关闭进程、检查端口释放。性能数据在独占环境采集。更新[实机图鉴](../../../../docs/gallery.md)时使用实际游戏截图，保留原始结果并保护玩家隐私。
