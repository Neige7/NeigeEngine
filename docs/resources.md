# 资源包与本机缓存

界面 YAML 放在后端的 `gui/`，图片等可下载文件放在 `plugins/NeigeEngine/resources/`。两者的重载入口不同。资源目录会对玩家分发，不要把插件配置、私有脚本或数据库文件放进去。

## 在菜单中加入一张图片

1. 准备一张 64 × 64 的 PNG，放到 `plugins/NeigeEngine/resources/assets/neigeengine/textures/ui/badge.png`。路径使用小写英文和数字，目录分隔符用正斜杠。
2. 在[第一个菜单](first-menu.md)的 `components` 下加入以下同级条目。组件引用中去掉 `assets/neigeengine/`，保留 `textures/` 和扩展名。
3. 重新加载整个配置，重新打开菜单。玩家若希望自动使用该包，需要在当前服务器设置中允许服务器资源包。

```yaml
# 一个组件，缩进到 components 内。
badge:
  # 从客户端资源管理器读取贴图。
  type: texture
  # 靠右放置。
  x: 182
  # 与提示语同一行。
  y: 20
  # 显示宽度。
  width: 20
  # 显示高度。
  height: 20
  # 引用刚上传的资源。
  path: "neigeengine:textures/ui/badge.png"
```

更换图片、路径不变时，后端执行 `/neigeengine resources reload`。如果连 YAML 一起改了，执行 `/neigeengine reload`。模型几何体、动画和粒子等 JSON 同样使用命名空间，内部引用的纹理和定位器仍要分别核对。有关字体，参见[资源字体](resource-fonts.md)。

## 常驻本地底包

从客户端当前游戏目录开始。把一张 PNG 放在下图的 `badge.png` 位置。动画文件可选，用来说明同一个底包可以包含多个合法命名空间。

```text
neige-engine/
  local-pack/
    pack.mcmeta
    assets/example/textures/ui/badge.png
    assets/neigeengine/animations/wave.json
```

可提供适合当前游戏版本的 `pack.mcmeta`。省略时客户端只在内存中提供默认元数据。想用其他目录，先准备 `packs/local-art/assets/` 下的同一套文件，再在游戏目录的 `neige-engine/local-pack.properties` 中用 UTF-8 写入以下内容。

```properties
# 相对游戏目录的现有底包目录，使用正斜杠。
path=packs/local-art
```

不接受绝对路径、上级目录、链接或与下载缓存重叠的路径。无效配置不会回退到默认目录。服务端无法指定这个路径。

### 使用与验证

在后端 `plugins/NeigeEngine/gui/welcome-demo.yml` 的 `components` 下加入以下条目，与 `message` 同级。已使用上方下载示例时，替换原来的 `badge`，避免重复 ID。

```yaml
  # 本地徽章的组件 ID。
  badge:
    # 按资源标识绘制图片。
    type: texture
    # 距面板左边缘的 GUI 像素数。
    x: 182
    # 距面板上边缘的 GUI 像素数。
    y: 20
    # 显示宽度，单位为 GUI 像素。
    width: 20
    # 显示高度，单位为 GUI 像素。
    height: 20
    # 使用命名空间和文件路径，省略 assets/ 和命名空间目录。
    path: "example:textures/ui/badge.png"
```

1. 改过菜单 YAML 后由管理员执行 `/neigeengine reload`。仅修改本地目录、配置或文件时，客户端按 **F3+T** 重载。用 `/neigeengine open welcome-demo` 打开菜单，检查右上角徽章。
2. 禁用当前服务器资源包后重新连接，徽章仍应可见。启用含同名贴图的玩家资源包并重载，应看到玩家版本。撤下测试用玩家包后应恢复底包版本。
3. 底包只读，在启动时自动挂载并隐藏在资源包列表之外，退服和切服时保留。临时会话包可覆盖底包。仅当实际可见的底包文件长度和 SHA-256 都匹配服务端清单时，才用它免下载。过期远端缓存不参与临时包覆盖。主动导入的开发文件仍可显示，同路径下载成功时清除该开发标记。手动选择的资源包保留原有优先级。

没有服务端清单时，用 `isLocalPackLoaded()` 和 `has("assets/example/textures/ui/badge.png")` 检查底包和可见资源。状态中的 `local-pack-loaded` 与会话包的 `pack-loaded` 分开。重载会更新 `getPackRevision()`，供贴图和动画缓存失效。服务端清单和指纹仍为空。

### 撤销底包

恢复原来的 `neige-engine/local-pack.properties`。若之前没有该文件，移走它即可恢复默认目录。要完全停用底包，移走自定义配置并将默认的 `neige-engine/local-pack/` 临时改名，按 **F3+T**，确认 `local-pack-loaded` 为 `false`。恢复菜单原有的 `badge` 或移除本次新增条目，再执行 `/neigeengine reload`。保留下载缓存和玩家选包设置。

## 清单如何决定下载

服务端启动或重载时扫描目录，以相对路径、字节数和 SHA-256 生成清单。客户端只请求当前缺失或摘要不同的项。若把 `.neigeengine-package` 放在某个目录并在第一行写入包 ID，该目录下的文件会参与包级摘要。也支持标记名 `neigeengine.package`。嵌套目录按最近的标记归组。标记文件本身不作为素材传输。

| 边界 | 如何处理 |
| --- | --- |
| 单文件 64 MiB | 超限文件应先压缩素材或拆分。每块最多 256 KiB，接收端校验总长度和摘要 |
| 默认每玩家每 60 秒 8 MiB | 按请求文件的完整大小计费，窗口内还有 64 次请求上限。单文件比整个窗口还大时，等下一个窗口也不够，需调整文件或 `resources.auto-max-bytes` |
| 自动下发 | `resources.auto-sync` 控制自动同步。`auto-window-ms` 和 `auto-max-bytes` 最小按 1 处理 |
| 主动下发 | 服务端 `ResourceCacheManager#push(player, path)` 使用清单中的相对路径，跳过自动限流。主动发送仍受文件大小、摘要和客户端实际加载条件约束 |
| 1.20.1 | 资源块还会按 Paper 插件消息上限分片，客户端重组后再交给同一套缓存逻辑，详见[双版本说明](compatibility-1201.md) |

## 如何加载和撤销

- 文件写入实际游戏目录下的 `neige-engine/resources/`。`assets/neigeengine/` 映射到 `neigeengine:`，其他文件进入缓存的 `files/`。退出后缓存仍在。
- 玩家允许当前服务器的资源包并收到清单后，客户端可临时启用 `neigeengine-local-resources`。临时包只公开当前清单中已同步的文件和本次运行导入的开发文件。服务端移除文件并重载后，磁盘上即使有旧副本也不再由临时包提供。
- 使用“询问”或“禁用”时，不自动改变玩家的选择。手动移除临时包后，本次连接中刷新不会重新勾选。退出时撤销本次临时选择，保留玩家原先手动选中的包。手动选择的本地包会读取完整目录，排查同名资源时同时确认其他资源包的优先级。
- 在本机试用贴图时把文件放入 `neige-engine/dev-resources/textures/ui/badge.png`，客户端执行 `/neigeengine resources refresh`，将其导入并请求最新清单。测试完移走开发文件，再刷新一次，避免把自己的开发文件误当成普通玩家能收到的素材。

两个加载器都使用 `path` 读取贴图。若分别服务 1.20.1 和 26.3，原版材质路径、模型格式及资源包元数据要按游戏版本分别核对。自有资源尽量使用 `neigeengine:` 下的独立路径。

## 已下载但没有显示

先查路径与大小写，再确认服务器端扫描的是正确后端。使用测试 Mod 时分开看 `neige-resources` 的 `pack-registered`、`applied` 和 `pack-loaded`，依次表示注册、清单同步及刷新完成、资源管理器实际加载。清单中的版本与客户端报告的资源版本也要满足[全局设置](server-configuration.md)。最后用另一个没有开发文件的客户端核对。
