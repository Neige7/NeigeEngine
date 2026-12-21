# 场景预设与播放

从[第一个按键](#三步看到效果)开始。两个游戏版本的预设与调用方式相同，安装前先查[版本对照](compatibility-1201.md)。声音、贴图与定位器的配套写法见[空间声音与世界贴图](world-media.md)。

查看[聚焦、录制与回放](camera.md)、[世界轨迹、震波与 GIF](trails.md)、[导航](navigation.md)。内置预设按[类型分目录](#预设与播放)保存。

## 三步看到效果

1. 首次启动后打开 `plugins/NeigeEngine/keys/example.yml`，将 `crystal-preview.enabled` 改为 `true`。先确认 K 键可用。
2. 在控制台执行 `neigeengine reload`。视角前方留出约三个方块的空地，关闭菜单。
3. 按住 K。插件通过服务端 Action 控制旋转晶体，客户端 Action 同时收窄视场、轻微翻滚并生成粒子。松开后恢复。按住不放时，示例最长持续 120 刻。默认资源已放在 Mod 中。

[默认键位](../server-plugin/src/main/resources/keys/example.yml)和[默认模型](../server-plugin/src/main/resources/models/example.yml)及[镜头](../server-plugin/src/main/resources/cameras/example.yml)都是可直接使用的完整样例。服主已有的文件会保留。实际按键以服务端的 `keys/` 配置与玩家改键为准。

## 玩家改键

1. 输入 `/neigeengine keys` 查看 ID、分类、按键与可修改状态。服务端在 `keys/` 中的绑定下设置 `remappable: true` 后才允许修改主键，`display-name` 与 `category` 用于展示。
2. 输入 `/neigeengine keys bind crystal-preview v` 将示例改到 V。也可使用完整键名 `key.keyboard.v`。修饰键保持不变。先松开功能键再修改。同组内其他绑定的当前组合和默认组合均保留。请自行避开原版游戏与其他 Mod 的快捷键。
3. 输入 `/neigeengine keys reset crystal-preview` 恢复服务器设定的主键。

设置保存在客户端游戏目录的 `neige-engine/keybindings`，按连接地址和 `client.key-profile` 分开保存。重载后若新增绑定和已有偏好冲突，冲突项本次使用默认键。客户端只上报绑定 ID 和按压状态。修改主键不会改变动作、冷却和服务端条件。

## 启用条件

进服、配置重载或服务端清单变化后会重新协商。自动同步时，客户端下载缺失文件并成功加载对应资源包后才会注册按键。仅刷新同一份资源时保留场景进度。手动模式会读取本机已加载资源包的版本。内置 `assets/neigeengine/resource-version.txt` 为 1，可用同路径的纯文本整数覆盖。不要把 Mod 的三段版本号写入此文件。

若服务端提示版本过低，分别检查 Mod 和资源包。限流后请在限流窗口结束后执行 `/neigeengine resources refresh`。旧客户端没有就绪回报时会在 400 刻后收到提示，后续成功回报仍可恢复。GUI 与物品提示独立工作。

## 键位与脚本

按键使用 Minecraft 键名，例如 `key.keyboard.k`。同一主键可分别绑定普通键与组合键。每个主键及其修饰键组合只能配置一次。引擎监听游戏内键盘事件，不拦截原游戏操作。打开聊天、背包或其他屏幕时不触发新的按下事件。失焦或打开界面时释放已按住的键。

`modifiers` 是可选列表，支持 `shift`、`control`、`alt`、`super`，顺序无关。优先精确匹配全部修饰键，找不到时回退到同一主键的普通绑定。例如只配置 K、Shift+K 时，Ctrl+Shift+K 会走 K。松开时使用按下时选中的绑定，即使先松 Shift，仍然结束 Shift+K。

```yaml
# 可单独放在 keys/camera.yml。已有同键组合时请先换键。
preview-orbit:
  # 示例使用 K。
  key: key.keyboard.k
  # 同时按住 Shift。
  modifiers: [shift]
  # 关联模型和镜头。
  actions:
    # 模型与标记由服务端控制。
    server:
      # 模型自带定位器粒子和声音。
      press: ["play-effect: orbit", "play-effect: marker"]
      # 松开时连同挂件一起结束。
      release: ["stop-effect: orbit", "stop-effect: marker"]
    # 本地镜头无需等待服务端。
    client:
      # 在玩家眼睛上方移动。
      press: "play-effect: flyby"
      # 允许提前取消。
      release: "stop-effect: flyby"
```

使用随包配置可直接测试。自行管理预设时，请确认已定义 `orbit`、`tip-trail`、`chime`、`marker` 和 `flyby` 五个预设。

```yaml
# 可单独放在 keys/scene.yml。
inspect:
  # 默认关闭，确认按键无冲突后再启用。
  enabled: false
  # 示例使用 G 键。
  key: key.keyboard.g
  # 服务端按下间隔，单位为 50 毫秒。
  cooldown-ticks: 10
  # 仅具备权限的玩家可执行服务端动作。
  condition: "player.hasPermission('example.inspect')"
  # 按端区分的动作。
  actions:
    # 服务端保留业务判断。
    server:
      # 原生动作和 Nashorn 可以放在同一个列表中。
      press:
        - "play-effect: crystal"
        - "js: guiManager.record(player, 'opened-' + keyId); true"
      # 松开后移除。
      release: "stop-effect: crystal"
    # 本地反馈可独立执行。
    client:
      # 本地镜头无需等待服务器。
      press:
        - "play-effect: focus"
        - "js: client.record('focused'); true"
      # 恢复原视角。
      release: "stop-effect: focus"
```

服务端以玩家为执行者，提供 `keyId`、`keyAction`、`effects` 和 `guiManager`。服务端校验本次绑定版本、ID、按下与松开顺序、冷却和 Condition。每次执行相应动作前都会检查条件。重复按下不会重新发送。客户端不会收到服务端条件和动作。按键包不能指定脚本、玩家或预设内容。

客户端使用已有 ActionManager、变量、Nashorn 和异步动作链。按键作用域没有界面组件，使用 `client.record(...)` 或本地变量，不调用 GUI 组件方法。客户端动作可以在服务端拒绝时照常产生本地反馈。需要授权后才显示的效果放在 `actions.server`。涉及业务的脚本仅写在服务端。不要把私有数据放进公开预设或客户端动作。

### 短按与长按

同一个按键可以同时配置四种动作。短按和长按使用按键下的 `threshold-ticks`，默认 10 刻，范围 1 至 72000。服务端使用玩家所在区域的刻数，客户端使用本地刻数。网络延迟或卡顿可能使临界时刻两端的结果不同，需要同步的反馈由服务端播放。

| `actions.server` 或 `actions.client` 下的字段 | 触发时机 |
| --- | --- |
| `press` | 首次按下立即调用，按住期间的重复事件忽略 |
| `short` | 未到阈值就松开，先执行短按动作 |
| `long` | 达到阈值仍在按住时调用一次。继续按住不再触发，松开时不触发短按 |
| `release` | 每次有效松开，包括短按和长按后的松开 |

```yaml
# 额外绑定一个键来切换正在播放的晶体动作。
change-animation:
  # 在游戏中按 L。
  key: key.keyboard.l
  # 长按 14 刻后切回旋转。
  threshold-ticks: 14
  # 选择动作的执行端。
  actions:
    # 由服务端判断按住时长。
    server:
      # 短按后缩放。
      short: "animate-model: crystal pulse"
      # 长按时旋转。
      long: "animate-model: crystal spin"
```

## 预设与播放

在下表对应的目录中按顶层 ID 定义公开预设。服务端按目录补全预设的 `type`，默认示例均省略该字段。也可以显式填写同值的 `type`。显式留空或填写其他类型会拒绝整批重载，原有预设继续生效。预设内部的嵌套字段不受影响。全部预设共用一组 ID，不能有空格，`*` 保留给批量停止。预设内容会下发给玩家。

点号是预设 ID 的一部分。例如可以在 `cameras/` 定义 `preview`，在 `environments/` 定义 `preview.snow`，再用 `play-effect: preview.snow` 播放后者。环境和屏幕特效的 `condition` 与 `permission` 仅在服务端检查，未通过检查的玩家不会收到对应预设。条目内部仍按原有字段路径读取嵌套内容。

| 目录与完整示例 | 类型 | 内容 |
| --- | --- | --- |
| [cameras](../server-plugin/src/main/resources/cameras/example.yml) | camera | 相机、缩放、路径 |
| [models](../server-plugin/src/main/resources/models/example.yml) | model | 模型几何、定位器和动画 |
| [particles](../server-plugin/src/main/resources/particles/example.yml) | particle | 基岩粒子 |
| [sounds](../server-plugin/src/main/resources/sounds/example.yml) | sound | 空间音效 |
| [sprites](../server-plugin/src/main/resources/sprites/example.yml) | sprite | 世界贴图与序列帧 |
| [trails](../server-plugin/src/main/resources/trails/example.yml) | trail | 实体轨迹 |
| [shockwaves](../server-plugin/src/main/resources/shockwaves/example.yml) | shockwave | 方块震波 |
| [gifs](../server-plugin/src/main/resources/gifs/example.yml) | gif | 世界动图 |
| [environments](../server-plugin/src/main/resources/environments/example.yml) | environment | 天气、时间、雾和六面天空 |
| [screen-effects](../server-plugin/src/main/resources/screen-effects/example.yml) | screen | 屏幕转场、叠色、模糊与后处理 |

各专属目录递归加载多个 YAML，文件顶层键为预设 ID。首次安装生成各类示例。不同目录共享 ID，同名会使整批刷新失败，日志列出两份来源，原配置继续生效。使用[第三方客户端工厂](extension-guide.md#客户端自定义世界特效)时，可自行创建 `effect-extensions/` 并显式指定自定义 `type`。该目录拒绝内置类型。

下列动作也能用于现有 GUI 的客户端或服务端动作列表。

| 动作 | 行为 |
| --- | --- |
| `play-effect: focus` | 按 ID 播放，重复播放相同 ID 会重置时间，相机同时只有一个 |
| `play-effect: crystal` | 默认在播放时的玩家视线前方固定位置显示世界模型 |
| `animate-model: crystal pulse` | 保留原模型锚点和到期时间，从新动作第 0 帧开始播放 |
| `animate-model: orbit` | 省略动作名，恢复绑定实体的状态选择。没有状态映射时恢复静态姿态 |
| `play-effect: sparks` | 创建发射器，发射停止后已有粒子继续运动至寿命结束或实例到期 |
| `stop-effect: crystal` | 移除该实例，`stop-effect: *` 清除全部实例及镜头 |

所有类型使用 `duration-ticks`，范围为 1 到 72000，默认 60。世界特效通过 `distance` 设置初始前向距离，默认 3。可用 `offset-x`、`offset-y`、`offset-z` 设置世界坐标偏移。

- **camera** 使用 `fov-scale`、`yaw`、`pitch`、`roll`、`shake`、`fade-ticks` 和第三人称 `distance`。角度相对当前相机，淡入淡出使用平滑插值。主动停止立即复原，不改玩家朝向或选项。
- **model** 使用 `geometry`、`texture`、可选的 `animations`、`clip` 和 `scale`。按每方块 16 个模型像素计算，附加模型不改变碰撞箱，也不隐藏原实体。
- **particle** 的 `particle` 指向粒子 JSON。发射器使用自己的材质，面片始终朝向玩家相机。
- **sprite** 使用 `texture` 显示单张图，也可用 `frames` 指定 1 到 256 张有序贴图。`frame-ticks` 默认为 2，`loop` 默认为 true，关闭循环就停在最后一帧。面片朝向镜头，`width`、`height` 以方块计，`roll` 以度计。
- **sound** 的 `sound` 填声音事件标识，例如 `minecraft:block.amethyst_block.chime`。走游戏的玩家声音分类，音量 `volume` 取 0 到 4，音高 `pitch` 取 0.5 到 2。默认播放一次，设 `loop: true` 后可循环到实例停止。声音随实体或骨骼定位器更新位置。

### 路径相机

在 `cameras/` 的预设中写 `path` 后，位置、偏航、俯仰、翻滚和视场改由路径节点控制。每个节点的 `tick` 是 0 到 `duration-ticks` 之间的整数，须严格递增，共 2 至 512 个。其余字段 `x`、`y`、`z`、`yaw`、`pitch`、`roll` 默认零，`fov-scale` 默认 1。首尾节点以外保持最近节点的值。节点间默认缓入缓出，`smooth: false` 切换为线性插值。偏航和翻滚走短弧。路径的 `fade-ticks` 默认 0，可设置过渡回游戏镜头所需的刻数。

- `space: relative` 以当前观察实体的眼睛为原点，坐标沿世界轴，偏航和俯仰相对当前视角。可打开 `collision`，从眼睛向目标点检测方块并在撞墙前停下，单个节点的偏移长度上限为 128 格。
- `space: world` 使用绝对坐标与角度。只在客户端已加载的世界范围内取景。它不会移动玩家或请求服务器加载区块。使用前将 `survey` 的坐标替换成本服地点。

### 状态动作和动画事件

通过 `effects.attach(viewer, 'orbit', targetUuid)` 绑定实体后，`state-clips` 可按以下优先级选择动作。死亡用 `death`，缺省退回待机。存活时依次检查 `hurt`、`attack`、`use`、`ride`、`swim`、`sneak`、`heal`、当前移动状态、`air`、`sprint`、`walk`。未配置的状态跳过，最后回到 `idle` 或预设的 `clip`。手动指定动作会暂停自动选择。模型的 `blend-ticks` 可设 0 到 20，默认立即切换。切换过程中再次换动作，会从当时的姿态继续过渡，旧动作的粒子和声音立即回收。

主动作和 `animation-layers` 内各骨骼的 `state-clips` 共用同一实例每游戏刻的采样结果，可以为同一状态分别指定动作。默认 [acrobat 模型](../server-plugin/src/main/resources/models/example.yml) 起跳时通过 `lift` 拉伸晶体，圆环层同时通过 `expand` 展开。没有配置起跳或下落的层仍可使用 `air`。

| 状态键 | 触发和结束 |
| --- | --- |
| `jump` | 从地面向上离开时触发，最多持续 6 刻，开始下落或着地时结束 |
| `fall` | 在空中高度下降时触发，持续下落可使用循环动画 |
| `land` | 跳跃或下落后着地时触发，最多持续 6 刻 |
| `climb` | 生物处于梯子等可攀爬方块中时保持 |
| `heal` | 同一存活目标连续两刻生命上限不变、当前生命值增加时触发，持续 6 刻。连续回血只触发一次，扣血时立即结束 |

起跳、落地和治疗建议使用简短的非循环动作。首次绑定、暂时失去目标或更换实体时重新记录生命值。骑乘、游泳、处于液体中、玩家飞行和鞘翅滑翔期间不触发上述移动状态。客户端根据同步的位置和生命值选择动作，表现不参与服务端的治疗判定。

模型骨骼的 `locators` 可填三维偏移数组，也可填包含 `offset` 和 `rotation` 的对象。动画中的 `particle_effects` 与 `sound_effects` 按秒索引，每个时间点可写对象或数组。以下片段放在一个动画内。

```json
{
  "particle_effects": {
    "0": {"effect": "tip-trail", "locator": "tip"},
    "0.2": {"effect": "sparks", "locator": "tip", "bind_to_actor": false}
  },
  "sound_effects": {"0.15": {"effect": "chime", "locator": "tip"}}
}
```

`effect` 必须引用同类型的公开预设，省略 `locator` 使用模型锚点。事件由客户端按游戏刻处理，时间零在播放和每次循环开始时执行。跨过多个时间点会依次补发，渲染多帧不会重复触发。声音位置每刻更新，粒子默认随定位器移动和转向。在粒子事件中设置 `"bind_to_actor": false` 可让发射器保持触发时的世界位置和朝向，例如落地扬尘。省略定位器时使用当时的模型锚点。发射器仍受父实例管理，切换主动作或停止父实例时清理，声音不受此字段影响。带事件的动作长度在 0.05 到 3600 秒之间，默认最多 128 个事件。事件只控制本地表现，伤害和物品操作仍由服务端裁定。

## 资源格式与边界

将资源放在 `plugins/NeigeEngine/resources/assets/neigeengine/` 下，使用 `neigeengine:子目录/文件名` 引用。执行 `neigeengine resources reload` 更新资源清单。使用 `neigeengine reload` 重载预设和动作会清空活跃实例并重新下发绑定。开发期可使用客户端 `/neigeengine resources refresh` 验证资源重载。

| 格式 | 当前支持 | 示例 |
| --- | --- | --- |
| [Bedrock geometry](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.12.0?view=minecraft-bedrock-stable) | 第一个几何体、父子骨骼、枢轴、旋转、定位器、立方体的 origin、size、inflate、盒式及逐面 UV。逐面可省略面或用负 uv_size 翻转 | [crystal.geo.json](../client-mod/src/main/resources/assets/neigeengine/models/crystal.geo.json) |
| 骨骼动画 | 正数 animation_length、布尔 loop、按秒排列的线性数值关键帧、rotation、position 和 scale | [crystal.animation.json](../client-mod/src/main/resources/assets/neigeengine/animations/crystal.animation.json) |
| [Bedrock particle](particles.md) | 瞬发与稳态、循环、点球盘盒、局部空间、运动和碰撞、尺寸与着色曲线、序列帧 | [sparks.particle.json](../client-mod/src/main/resources/assets/neigeengine/particles/sparks.particle.json) |

定向点源的写法见 [tip.particle.json](../client-mod/src/main/resources/assets/neigeengine/particles/tip.particle.json)。资源中的运动和动画数值不执行 MoLang、JEXL 或 Aria。动态选择资源用 NeigeItems 条件或 JS 分支。运行时按预设缓存网格和排序后的关键帧。资源重载会先核对模型、动作、定位器和活跃子效果。粒子所在组校验失败时释放，成功时粒子从头发射，模型保留时间进度，单次声音不会重新开始。

每个客户端同时最多 128 个主实例，其中附加场景最多 16 个。默认合计 32 个动画子效果，每个主实例最多 16 个子效果。超出子效果额度会跳过新事件。每个发射器最多 256 个粒子。距离相机超过 128 方块的附加实例跳过绘制。[替换生物外观](living-models.md)使用原版生物的可见范围，资源失效时恢复原版外观。

### 基岩动画事件上限

在启动器的**客户端 JVM 参数**中按需添加选项，重启生效。无效值恢复该项默认值。服务端预设和资源包无法提高这些上限。

| 参数示例 | 用途 | 允许的整数范围 | 默认值 |
| --- | --- | --- | --- |
| `-Dneigeengine.bedrock.maxAnimationEvents=256` | 单个动作的粒子与声音事件总数 | 1–512 | 128 |
| `-Dneigeengine.bedrock.maxParticleChildrenPerModel=32` | 每个主实例的同时活动子效果 | 1–512 | 16 |
| `-Dneigeengine.bedrock.maxParticleChildren=64` | 客户端同时活动的动画子效果合计 | 1–1024 | 32 |

动作事件总数超限会导致解析失败。同一时间的数组按元素计数。播放时两个活动额度同时生效，声音与粒子共用额度，只有粒子能使用新增的名额。提高额度会增加模拟和渲染开销，尤其是很多模型同时播放或发射器持续时间较长时。

### 基岩模型的复杂度上限

26.3 和 1.20.1 每个模型默认最多 256 根骨骼和 2048 个立方体。立方体按全部骨骼合计，至少需要一个。需要加载更复杂的模型时，在启动器的**客户端 JVM 参数**中按需添加以下选项，重启客户端生效。

| 参数示例 | 允许的整数范围 | 默认值 |
| --- | --- | --- |
| `-Dneigeengine.bedrock.maxBones=512` | 1–1024 | 256 |
| `-Dneigeengine.bedrock.maxCubes=4096` | 1–8192 | 2048 |

两项独立生效。删除参数或填写无效值时，该项恢复默认值。服务端预设和资源包无法提高本机上限。提高上限可能增加内存占用和绘制开销。骨架深度仍限 64 层，定位器仍限 512 个。

在游戏实例的 `logs/latest.log` 里搜索 `Bedrock geometry`，按资源路径定位模型。`bones=257, limit=256` 表示多了一根骨骼。`cubes=0, minimum=1` 表示模型没有立方体。看到 `duplicate bone` 时，按日志给出的名称检查重名骨骼和相关引用，调高上限无法解决重名。

## 同服换世界

换维度后，旧坐标和实体编号在新世界可能再次有效。客户端卸载世界时会撤销旧模型、粒子、定位器声音、时装和[世界投影](overlays.md)。有需要时请在抵达新世界后重新播放。HUD、按键绑定、普通物品规则、资源缓存和当前服务器连接继续使用。跨服仍按新会话处理。

在同一后端用测试玩家往返主世界与下界，途中不重载配置。先确认固定坐标模型、粒子、定位器声音、附着模型、实体外观及两类投影已生效，再核对 `neige-effects`、`neige-overlays` 和服务端 `overlays` 已释放旧实例。保留原 HUD 并更新变量，在新世界重新按键播放同名效果，返程后再次检查。测试结束还原位置、游戏模式和配置。

`neige-effects.scene-sounds` 统计场景已启动且尚未释放的声音实例，包含定位器发出的声音。`items.costumes` 统计拥有临时时装的目标数。换世界后这两项和 `particle-textures`、`particle-pixels` 一同归零。使用空音频设备时只核对播放、更新与停止流程。

### 地形碰撞

参考[基岩粒子碰撞组件](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/particlesreference/particlecomponents/minecraftparticle_motion_collision?view=minecraft-bedrock-stable)。在粒子 JSON 的 components 下设置 `minecraft:particle_motion_collision`。见[反弹示例](../client-mod/src/main/resources/assets/neigeengine/particles/bounce.particle.json)和[接触消失示例](../client-mod/src/main/resources/assets/neigeengine/particles/expire.particle.json)。没有该组件或 enabled 为 false 时沿用原有解析运动，不查询方块。

启用后，客户端按每秒 20 步模拟独立粒子，使用已加载地形的方块碰撞形状，画面在两步之间插值。collision_radius 为包围盒半径，范围 0 到 0.5 格。coefficient_of_restitution 控制反弹速度，collision_drag 在接触时减速，expire_on_contact 可直接移除粒子。数值应为有限非负数。客户端限制初速和反弹后速度到每秒 80 格，限制加速度长度为 160。单次不会补算超过四刻的不可见历史，超出时舍弃过期粒子。该子集不执行 MoLang 或碰撞事件脚本，也不模拟与其他实体的碰撞。

## 扩展接口

在玩家所属线程通过 `NeigeEnginePlugin#getEffects()` 获取服务端管理器。以 `viewer` 为接收者，管理器提供 `play(viewer, id)`、`playAt(viewer, id, x, y, z)`、`attach(viewer, id, targetUuid)`、`animate(viewer, id, clip)` 和 `stop(viewer, id)`。目标 UUID 由客户端在当前世界内解析。目标暂时不可见时跳过绘制，计时继续。方法的返回值表示是否接受播放请求，实际渲染需以客户端观察为准。

客户端附属在初始化时调用 `NeigeEngineMod.registerEffectType(type, factory)` 注册唯一的自定义世界类型。工厂读取公开预设并返回 `EffectAsset`，可提供自己的纹理、渲染类型、动画片段和绘制实现。绘制阶段只使用提取好的矩阵、时间、相机朝向和资源，避免访问游戏世界或加载文件。重复注册以及覆盖内置类型会报错。

联调方法见[测试与排障](testing-and-troubleshooting.md)。
