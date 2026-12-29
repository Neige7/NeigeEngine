# 快速开始

从一次打开菜单开始。安装成功的标志是玩家能看见界面、点击按钮并收到服务端反馈。仅有插件加载日志还不能说明客户端能接收界面。

## 1. 环境要求

| 目标 | 后端 | 客户端 | 运行 Java | 代理 |
| --- | --- | --- | --- | --- |
| 主线 26.3 | Paper 或 Folia 26.3 | NeoForge 26.3.0.117 | 25 | 直连或 Velocity |
| 兼容版 1.20.1 | Paper build 117 | Forge 47.4.1 | 17 | 直连或 Velocity |

每个后端都需要 **NeigeItems** 和已接入数据库的 **MySQLSaferModified**。从引擎 1.0.8 起，在同一 Release 的 **Assets** 中下载 `MySQLSaferModified-1.2.7.jar`，两个游戏版本共用。NeigeItems 需另行下载与游戏版本匹配的完整插件。PlaceholderAPI、Citizens、MythicMobs 是可选接入。已有服务器先读[升级步骤](upgrades.md)。

两个版本共用配置目录、动作、界面和场景功能。选择与游戏匹配的一行，参照[原版数据与渲染差异](compatibility-1201.md)检查物品、资源和附属。引擎不转换游戏协议。不同游戏版本请使用独立世界和数据库。

## 2. 安装服务端与客户端

打开 [GitHub Releases](https://github.com/Neige7/NeigeEngine/releases)，按文件名中的 `MC26.3` 或 `MC1.20.1` 选一组。末尾的 `v` 加数字表示引擎版本，同一套安装包应保持一致。完整文件名见[安装包对照表](compatibility-1201.md)。

1. 停服并关闭游戏，备份插件配置、槽位数据和世界。升级时先移出各端的旧 JAR，避免新旧文件名不同导致重复加载。
2. 把两个前置和 `ServerPlugin` 放入后端 `plugins/`。有多个后端时，分别安装并核对每服的数据库设置。
3. 将 `ClientMod` 放入启动器**实际使用的游戏实例**的 `mods/`。26.3 选 NeoForge，1.20.1 选 Forge。不要安装开发包、测试桥、测试 Mod 或单独的 `common`。
4. 通过 Velocity 连接时，将两个版本共用的 `Velocity-ProxyPlugin` 放进代理的 `plugins/`。代理运行 Java 25。直连跳过此步。
5. 启动后端，确认前置已启用，`plugins/NeigeEngine/` 下出现 `config.yml` 和 `version.txt`。使用代理时再启动代理。客户端检查 Mod 列表，进入目标后端。

## 3. 第一次运行

- 两个版本均可从[第一个菜单](first-menu.md)复制完整 YAML。文件放在 `plugins/NeigeEngine/gui/` 第一层，控制台执行 `neigeengine reload`。确认重载成功后，玩家执行 `/neigeengine open welcome-demo`。
- 新建的测试服也可以直接用 `/neigeengine open layout-test`。看不到界面时先检查 `gui/layout-test.yml` 及其引用的 `component-templates/example.yml`。在旧服中预先存在的目录可能没有这些示例。
- 更改配置后重新加载并重开界面。只修改图片、字体等资源可用 `/neigeengine resources reload`，具体见[资源同步](resources.md)。

![外观设置实机图，展示裁剪的滚动网格、复选框、颜色动画和输入框](./images/layout-1.png)

图中是 26.3 的 `layout-test`。滚轮应能让第三行选项进入视口，点选复选框会切换填充样式。截图里的输入值由测试填写。

## 4. 开放给玩家之前

- 在权限或命令管理层限制重载和任意打开界面的入口。核对[命令与权限](server-configuration.md#3-bukkit-命令)。即使按钮不可见，也要在服务端对奖励、扣费和物品操作重新授权。
- 本机控制接口默认关闭，仅用于隔离测试。不要把它映射到公网。资源目录中的文件会发给客户端，只放允许分发的内容。
- 检查默认启用的[血条](health-bars.md)、[提示框](tooltips.md)和界面覆盖。用不到的条目在备份后移出加载目录，同时处理引用它们的规则。保留空目录可避免按首次安装补出默认文件。
- 可从[配置实例](recipes.md)选择下一项。若出现“重载成功但仍没变化”，按[排障顺序](testing-and-troubleshooting.md)区分配置未选中、资源未加载和客户端不支持。

## 5. 从源码构建

已有成套 JAR 的服主可跳过本节。源码构建使用仓库的 Gradle Wrapper 和 JDK 25。1.20.1 构件的编译目标为 Java 17。工程使用本地游戏库，单独下载仓库并不足以还原这些依赖。

Gradle 从 `https://r.irepo.space/maven/` 下载 NeigeItems 1.22.3，使用仓库 `libs/` 下的 MySQLSaferModified 1.2.7。PlaceholderAPI 2.11.6 通过 Maven 解析，运行时按需安装。不要把用于编译的 NeigeItems 依赖包直接当作服务端发行包。

首次构建前，在仓库根目录用 JDK 21、Git、Ant 和 Maven 构建与 NeigeItems 1.22.3 相同的[改版 Nashorn](https://github.com/Neige7/nashorn/tree/f6ab51eee21cd3ebee41027669feb932d2749e3a)。安装时保留 POM 中的 ASM 9.11.1 依赖。已安装同一版本时可跳过此步。

```bash
git clone https://github.com/Neige7/nashorn.git build/nashorn-source
(
  cd build/nashorn-source
  git checkout --detach f6ab51eee21cd3ebee41027669feb932d2749e3a
  ant -f make/nashorn/build.xml artifacts
  artifact=build/nashorn/artifacts/nashorn-core-15.11.10
  mvn -B install:install-file -Dfile="$artifact.jar" -DpomFile="$artifact.pom"
)
```

切回 JDK 25 后构建。两个 Mod 共用 `relocateNashorn` 任务生成的独立 JAR，Shadow 会重定位 Nashorn 和 ASM。服务端脚本由 NeigeItems 完整插件提供。

把需要的平台文件按下表放在仓库的 `platforms/` 下，也可以传 `-Pplatform_root=/你的游戏库目录` 指向具有相同结构的外部目录。仅构建一个版本时只需对应的游戏库，代理插件单独依赖 Velocity。

| 构建目标 | 相对游戏库根目录的位置 |
| --- | --- |
| 26.3 后端 | `26.3/paper-resource-server/libraries/` 和 `26.3/paper-resource-server/versions/26.3/paper-26.3.jar` |
| 26.3 客户端 | `26.3/client/.minecraft/libraries/`，含 NeoForge 26.3.0.117 universal 和对应的 minecraft-client-patched |
| 1.20.1 后端 | `1.20.1/paper/libraries/` 和 `1.20.1/paper/versions/1.20.1/paper-1.20.1.jar` |
| 1.20.1 客户端 | `1.20.1/client/libraries/` 和 `1.20.1/compile/`，见[映射文件准备](source-guide.md#准备构建) |
| 代理 | `26.3/velocity-proxy/velocity.jar`，使用含 API 的 Velocity 完整运行包，两个游戏版本共用 |

使用正常启动过的 Paper 及对应加载器实例的运行库即可，不需要玩家账号、世界或服务端配置。请在仓库根选择一条命令。Windows 使用 `gradlew.bat`。

```bash
./gradlew buildAll
./gradlew build1201 :proxy-plugin:build
./gradlew buildBoth
```

依次构建 26.3、1.20.1 （含共用的代理插件）或两者。只做 1.20.1 直连时可省略 `:proxy-plugin:build`。到 `server-plugin`、`proxy-plugin`、`client-mod` 或 `server-1201`、`client-1201` 各自的 `build/libs/` 取包。版本号见 `gradle.properties` 的 `version`。改源码时继续查[模块与验证入口](source-guide.md)。

本地构建保留模块原有的文件名。GitHub Actions 在发布时复制并重命名这五个 JAR。两种名称对应同一份程序，安装时每端只放一份。
