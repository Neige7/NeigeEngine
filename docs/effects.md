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
- **model** 使用 `geometry`、`texture`、可选的 `animations`、`clip` 和 `scale`。[自由模型](#blockbench)可内嵌贴图和动作。按每方块 16 个模型像素计算，附加模型不改变碰撞箱，也不隐藏原实体。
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

## 同一预设同时播放多次 {#scene-placement}

1.7.0 起可在玩家所属线程调用 `EffectManager.playScene`。下面让一个晶体在世界坐标处出现，沿 X 轴每刻移动 0.02 格，最多持续 100 刻。再次播放时换一个 UUID。需要提前撤下时，在后续任务中调用 `effects.stopScene(viewer, "crystal", instance)`。

```java
UUID instance = UUID.randomUUID();
ScenePlacement placement = new ScenePlacement(instance, null,
    x, y, z, 0.02, 0, 0, 0, 0, 0, 1, 1, 1, 100, false);
boolean sent = effects.playScene(viewer, "crystal", placement);
```

- `ScenePlacement` 位于 `pers.neige.engine.common.network`。第二个参数为目标 UUID 时，位置变为沿世界轴的相对偏移，末尾的 `true` 让朝向跟随身体。速度后依次为偏航、俯仰、翻滚角度和三轴缩放。寿命范围为 1 至 72000 刻。
- 模型、粒子可直接使用。第三方世界资源需在预设中声明 `allow-placement: true` 并在本地注册工厂。旧端没有 `scene-placement-v1` 时两项调用均返回 `false`。普通播放继续使用原接口。
- 用 `per-target: true` 按目标 UUID 区分同名挂载。可用 `follow-yaw`、`show-in-first-person` 和 `render-range`（1 至 128 格）控制朝向、第一人称可见性和范围。`linked-clip` 与 `commit-tick` 可在动作提前中断时撤销场景。按目标和按实例播放合计最多 64 份。

## 资源格式与边界

将资源放在 `plugins/NeigeEngine/resources/assets/neigeengine/` 下，使用 `neigeengine:子目录/文件名` 引用。执行 `neigeengine resources reload` 更新资源清单。使用 `neigeengine reload` 重载预设和动作会清空活跃实例并重新下发绑定。开发期可使用客户端 `/neigeengine resources refresh` 验证资源重载。

| 格式 | 当前支持 | 示例 |
| --- | --- | --- |
| [Bedrock geometry](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.12.0?view=minecraft-bedrock-stable) | 第一个几何体、父子骨骼、枢轴、旋转、定位器、立方体的 origin、size、inflate、盒式及逐面 UV。逐面可省略面或用负 uv_size 翻转 | [crystal.geo.json](../client-mod/src/main/resources/assets/neigeengine/models/crystal.geo.json) |
| 骨骼动画 | 正数 animation_length、布尔 loop、按秒排列的关键帧，rotation、position 和 scale 各轴可用数字或 [MoLang 表达式](#model-molang) | [crystal.animation.json](../client-mod/src/main/resources/assets/neigeengine/animations/crystal.animation.json) |
| [Bedrock particle](particles.md) | 瞬发与稳态、循环、点球盘盒、局部空间、运动和碰撞、尺寸与着色曲线、序列帧 | [sparks.particle.json](../client-mod/src/main/resources/assets/neigeengine/particles/sparks.particle.json) |

对于需要逐帧切换的模型，NeigeEngine 另支持在动作的各骨骼通道内写 `"visible": {"0": false, "0.2": true, "0.5": false}`。也可写固定布尔值。第一个时间点之前默认可见，到达时间点时立即切换。隐藏会跳过该骨骼及其子树的网格绘制，定位器和时间轴继续更新。

#### 基岩关键帧 {#bedrock-keyframes}

下面是 `bones.root.position` 的值。第一秒线性移向 X = 4。恰好到第 1 秒时跳到 8，保持到第 2 秒再从 12 沿曲线移向 16。

```json
{
  "0": [0, 0, 0],
  "1": {"pre": [4, 0, 0], "post": [8, 0, 0], "lerp_mode": "step"},
  "2": {"post": [12, 0, 0], "lerp_mode": "catmullrom"},
  "3": [16, 0, 0]
}
```

前一段以 `pre` 为目标，时间到点及之后使用 `post`。只填一侧时两侧共用它。两侧都可以用模型表达式。默认线性插值。起点的 `lerp_mode` 为 `step` 时保持到下一帧，否则只要区间任一端设为 `catmullrom` 就使用曲线。某个骨骼通道无效时，加载器记录警告并单独降级，其他有效通道继续播放。

定向点源的写法见 [tip.particle.json](../client-mod/src/main/resources/assets/neigeengine/particles/tip.particle.json)。粒子只支持[受限数值表达式](particles.md)。模型还支持[初始化和动画前脚本](#model-molang)。动态选择资源用 NeigeItems 条件或 JS 分支。运行时按预设缓存网格和排序后的关键帧。资源重载会先核对模型、动作、定位器和活跃子效果。粒子所在组校验失败时释放，成功时粒子从头发射，模型保留时间进度，单次声音不会重新开始。

每个客户端同时最多 128 个主实例，其中附加场景最多 16 个。默认合计 32 个动画子效果，每个主实例最多 16 个子效果。超出子效果额度会跳过新事件。每个发射器最多 256 个粒子。距离相机超过 128 方块的附加实例跳过绘制。[替换生物外观](living-models.md)使用原版生物的可见范围，资源失效时恢复原版外观。

### 基岩动画事件上限

在启动器的**客户端 JVM 参数**中按需添加选项，重启生效。无效值恢复该项默认值。服务端预设和资源包无法提高这些上限。

| 参数示例 | 用途 | 允许的整数范围 | 默认值 |
| --- | --- | --- | --- |
| `-Dneigeengine.bedrock.maxAnimationEvents=256` | 单个动作的粒子与声音事件总数 | 1–512 | 128 |
| `-Dneigeengine.bedrock.maxParticleChildrenPerModel=32` | 每个主实例的同时活动子效果 | 1–512 | 16 |
| `-Dneigeengine.bedrock.maxParticleChildren=64` | 客户端同时活动的动画子效果合计 | 1–1024 | 32 |

同一时间的数组按元素计数。事件总数超限时严格解析会拒绝该动作。游戏中的容错加载会发出警告，保留骨骼动画并跳过该动作的所有粒子与声音事件。播放时两个活动额度同时生效，声音与粒子共用额度，只有粒子能使用新增的名额。提高额度会增加模拟和渲染开销，尤其是很多模型同时播放或发射器持续时间较长时。

### Blockbench

1.1.0 起，26.3 和 1.20.1 均可直接读取 Blockbench 4.x、5.x 的**自由模型（Generic Model）**。在 Blockbench 里新建自由模型，给需要做动作的组命名，导入 PNG，在动画面板创建动作。启用嵌入贴图后将工程保存为普通、未压缩的 `.bbmodel`。请先确认工程类型是 `free`，其他工程也用同一扩展名。版本区别见 [Blockbench 的格式说明](https://blockbench.net/wiki/docs/bbmodel/)。

**先试内置样例**。新装服务器有 [prism 预设](../server-plugin/src/main/resources/models/example.yml)和 [prism.bbmodel 工程](../client-mod/src/main/resources/assets/neigeengine/models/prism.bbmodel)。在现有客户端按键动作中写 `play-effect: prism`，再用 `animate-model: prism pulse` 切换动作，`stop-effect: prism` 停止。升级时如果没有此预设，复制示例中的 `prism` 段到独立文件即可。

![1.20.1 中蓝色三角网格与环绕的金色晶体](./images/blockbench-prism.png)

在 Forge 1.20.1 中，测试服下发了同一模型的 4.10 工程。蓝色晶体使用内嵌贴图，金色环绕部件使用工程旁的 `amber.png`。如果只看到一种颜色，先检查每个面的贴图索引和外置 PNG 路径。

![26.3 中盔甲架、手持物品和快捷栏使用同一自由模型](./images/blockbench-equipment.png)

在 NeoForge 26.3 中，内置 5.x 工程通过[物品模型规则](item-models.md)同时显示在盔甲架、玩家手中和快捷栏上。可以为各视角单独调整缩放和偏移。

**使用自己的工程**。把 `wings.bbmodel` 放在 `plugins/NeigeEngine/resources/assets/neigeengine/models/`，再新建 `plugins/NeigeEngine/models/wings.yml`。如果工程没有动作，删去 `clip`。

```yaml
# 可供场景、生物、物品或方块引用的预设名称。
wings:
  # 从资源包读取完整工程，推荐将 PNG 嵌入工程。
  geometry: neigeengine:models/wings.bbmodel
  # 填写工程中的动画名，大小写要一致。
  clip: idle
  # 每方块默认对应 16 个模型像素。
  scale: 1.0
```

执行 `neigeengine resources reload` 和 `neigeengine reload`，等资源包应用后再触发。资源会分发到玩家电脑，发布前检查工程里的路径、备注、脚本和贴图授权。保留原件，在用于发布的副本上清理不希望公开的内容。

- **贴图**。省略 `texture` 使用内嵌 PNG。未嵌入时按工程的 `relative_path` 查找同命名空间资源，缺少该字段时按贴图文件名查找。4.10 之前的相对路径按老格式计算。只使用小写资源路径，不读取电脑绝对路径或远程链接。显式设置 `texture` 会用指定 PNG 覆盖所有材质。未指定材质的面默认显示白色，空面不绘制。
- **几何**。支持立方体、逐面 UV 与 90° 倍数旋转、盒式 UV、三角形和四边形网格。网格按面计算法线。多张 PNG 在加载时合成一张图集，各面的 UV 需落在所属贴图内。按每张贴图的 UV 尺寸计算，旧工程回退到全局分辨率。隐藏或关闭导出的组和元素不参与绘制。
- **骨骼和动作**。组名作为骨骼名，要求唯一，保留 `$root`。定位器也要单独命名。可使用 `main-hand`、`off-hand`、`sit0` 等定位器约定和[动作层](living-models.md)。支持局部欧拉旋转、位移、缩放、双值关键帧、循环、线性和阶梯插值。Catmull-Rom 和贝塞尔曲线在加载时每段分成 64 份近似采样。非循环动作停在最后一帧。显式提供 `animations` 会合入外部基岩动作，同名时外部动作优先。声音和粒子事件按 `effect` 引用对应的引擎预设。
- **使用范围**。把同一预设用于世界特效、[实体和挂件](living-models.md)、[物品 GUI 图标、装备、手持和方块](item-models.md)以及[导航箭头](navigation.md)。导航箭头沿用静态朝向模型。没有独立的自由模型 GUI 组件。不执行工程脚本、时间线指令或外部音频路径。
- **排错**。客户端日志搜索 `Blockbench model` 和工程路径。组和立方体沿用下方限制，三角面和四边面各计一个面，包含立方体在内总面数上限为立方体上限的 6 倍。每个工程不超过 16 MiB、64 层、512 个定位器、512 个动作、32,768 个关键帧及 131,072 个编译采样点。每个预设最多 32 张 PNG，合计不超过 16 MiB，图集单边最多 4096 像素、面积最多 8,388,608 像素。同时存活的图集合计最多 512 张、33,554,432 像素。另需满足[服务器资源限制](resources.md)。

### 模型动画与材质 {#model-animation}

[羽翼工坊实机对照](gallery.md#wing-skinning)提供可下载的 `pinion.bbmodel`。对照同一轮振翅的两个姿态，再切到 [Iris 与 Oculus 实拍](gallery.md#wing-shaders)看发光和光影材质。

1.2.0 的两种客户端内置 [aurora.bbmodel](../client-mod/src/main/resources/assets/neigeengine/models/aurora.bbmodel)。在 `plugins/NeigeEngine/models/aurora.yml` 写入以下内容，执行 `neigeengine reload`，再用已绑定的客户端动作 `play-effect: aurora` 试播。用 `animate-model: aurora pulse` 切换动作，`stop-effect: aurora` 停止。

```yaml
# 自定义预设名。
aurora:
  # 工程内已包含贴图、骨架与动作。
  geometry: neigeengine:models/aurora.bbmodel
  # 晶体顶端弯曲，外圈保持独立方向。
  clip: spin
  # 持续十秒。
  duration-ticks: 200
  # 将晶体中心对齐视线。
  offset-y: -0.25
```

![NeoForge 26.3 的青色过渡帧与品红色自发光外圈](images/blockbench-aurora.png)

图中为 26.3 会话包容错测试。额外加入的无效缩放通道被跳过，其余动作与材质继续显示。

#### 从 Blockbench 保存自由模型

- **旋转**。线性旋转键打开 `quaternion_interpolation` 后，按两端姿态和静态旋转做短弧球面插值。170° 到 −170° 只转约 20°。需要整圈旋转时使用欧拉键或补中间姿态。开启 `rotation_global` 后，子骨骼的朝向相对于模型，仍跟随整个实体或物品。阶梯与双值键保留。带表达式或四元数的曲线通道退回线性或球面插值并提示。
- **蒙皮**。在 Armature 下放置网格和骨骼。骨骼原点相对父骨，网格顶点相对网格原点。客户端读取每根 `armature_bone` 的 `vertex_weights`，优先查 `网格 UUID 前六位:顶点键`，再查旧式顶点键。权重须为有限非负数，每顶点取最大的四个正权重归一化。未加权点保留原位。只对网格做 CPU 线性混合蒙皮，使用变形后的面法线。立方体继续跟随普通组。
- **竖排帧**。例如 16 × 32 的 PNG 和 16 × 16 的 UV 表示两帧。设置 `frame_time` 为每帧游戏刻数，`frame_order_type` 可用 `loop`、`backwards`、`back_and_forth` 或 `custom`。自定义 `frame_order` 写 `0:8 1:4 0`，索引从零开始，省略时长就沿用默认值。播放序列循环，切换动作不会重置贴图。静态长图要把 UV 比例设为整张图的比例。
- **帧间插值**。`frame_interpolate: true` 在加载时按刻混合相邻帧，包括末帧到首帧。播放时只移动 UV。序列总时长最多 65,536 刻，插值超出单张图的尺寸或面积预算时保留离散帧。错误帧号或时长使用第一帧。
- **独立发光**。基岩贴图 `gem.png` 旁放 `gem_e.png`，透明处不发光。自由模型使用相同 `group` 的 `pbr_channel`，基础色为 `color`，引擎扩展的 `emissive` 提供独立 RGBA，或用 `mer` 的绿通道控制基础色的发光强度。两者都有时优先独立图。遮罩宽度与基础图一致，高度可为单帧或整条帧带。显式覆盖 `texture` 将替换整个工程材质。发光层使用全亮渲染，不改变方块亮度或照亮附近实体。

#### 模型泛光 {#model-bloom}

26.3 从 1.8.0 起、1.20.1 从 1.9.0 起可以给世界模型和生物外观的指定区域加光晕。在 `models/` 的模型预设中加入与 `geometry` 同级的 `bloom`。默认关闭。下例启用泛光，其余数值使用默认值。

```yaml
# 预设 ID。
glowing-gem:
  # 基岩模型文件。
  geometry: neigeengine:models/gem.geo.json
  # 基础贴图，独立遮罩与它放在同一目录。
  texture: neigeengine:textures/models/gem.png
  # 本模型的泛光参数。
  bloom:
    # 开启模型泛光。
    enabled: true
    # 整体强度。
    intensity: 1.3
    # 在近远光晕之间分配亮度。
    radius: 1.0
    # 近光晕强度。
    near-strength: 0.68
    # 远光晕强度。
    far-strength: 0.52
```

基岩模型优先读取与基础图等大的 `gem_bloom.png`。白色完全参与，黑色或透明不参与。遮罩强度取最大 RGB 分量乘以透明度，光色和覆盖范围来自基础图。遮罩缺失或尺寸不符时，使用显式 `emissive` 或同名 `gem_e.png`，并应用 `emissive-intensity`。自由模型沿用上面的动态 `emissive` 或 `mer` 发光层。没有光源时不产生光晕。独立遮罩不会新增全亮层。

`intensity` 控制整体强度（0 至 4）。`near-strength` 与 `far-strength` 分别控制近、远光晕（各 0 至 2）。`radius` 在 0.25 至 4 之间调节两者的比例，越大越偏向远光晕，保持总强度不变。只开一层时调节比例无效。强度为零或两层都为零时停用。数值越界时保留原模型，跳过泛光。

执行 `neigeengine reload` 后用客户端动作 `play-effect: glowing-gem` 试播。模型可单独启用泛光。它与[普通辉光](item-models.md)共用距离、强度、模糊参数和深度检测，每个模型只采集一次。`entity-glow: start` 同时开启普通辉光，`entity-glow: stop` 关闭两者并保留全亮层，`entity-glow: default` 恢复配置。关闭模型泛光时原有普通辉光仍可作用于发光层。

客户端 JVM 参数 `-Dneigeengine.bloom=medium` 控制档位。默认近晕为半分辨率，随全局质量和分辨率上限调整。`low` 将两层强度合并至近晕，`medium` 按需增加宽高各为近晕一半的远晕，`high` 再减半绘制外晕。`off` 或未知档位关闭辉光后处理。每帧最多为模型泛光预留 128 次绘制和 262,144 个四边形顶点。超额模型整件跳过泛光，普通辉光已开启且仍有空间时回退到原发光层。界面预览、启用 Iris 或 Oculus 光影包或渲染目标不兼容时仅保留原发光效果。

#### 两种格式通用的 MoLang

在基岩动画的 `bones` 中，或自由模型关键帧的 `data_points` 各轴上使用 [MoLang](https://learn.microsoft.com/en-us/minecraft/creator/documents/molang/syntax-guide) 表达式。每个轴最终取一个数值。下面的基岩动作每两秒上下移动一次。时间单位为秒，三角函数使用角度。建议显式设置 `animation_length`，省略时按最后一个时间键推断，纯表达式使用 3600 秒。

```json
{
  "animation_length": 2,
  "loop": true,
  "bones": {
    "root": {
      "position": [0, "math.sin(q.anim_time * 180) * 6", 0],
      "rotation": [0, "t.speed = q.is_sneaking ? 90 : 180; return t.speed * q.anim_time;", 0]
    }
  }
}
```

| 内容 | 可用写法 |
| --- | --- |
| 时间与速度 | `q.anim_time` 当前动作时间，`q.life_time` 实体年龄或独立播放时间，`q.ground_speed`、`q.vertical_speed` 按每秒方块数计算 |
| 实体快照 | `q.health`、`q.max_health`、`q.head_x_rotation`、`q.head_y_rotation`、`q.body_y_rotation`、`q.body_x_rotation`（取俯仰） |
| 状态 | `q.is_alive`、`q.is_on_ground`、`q.is_sneaking`、`q.is_moving`、`q.is_sprinting`、`q.is_swimming` |
| 运算 | 四则、余数、括号、比较、`!`、`&&`、`\|\|`、三元选择、`true`、`false`、赋值和 `return` |
| 数学 | `math.pi`、`sin`、`cos`、`asin`、`acos`、`atan`、`atan2`、`abs`、`floor`、`ceil`、`round`、`trunc`、`sqrt`、`exp`、`ln`、`pow`、`min`、`max`、`mod`、`min_angle`、`clamp`、`lerp`、`lerprotate`，函数均用 `math.` 前缀 |

`q.` 可写为 `query.`。临时变量 `t.` 或 `temp.` 只在本次表达式求值期间有效。普通变量 `v.` 或 `variable.` 在同一场景播放实例中保留，不跨实体或资源重载共享。物品视图按次求值，不保存跨帧变量。无实体时使用播放时钟，血量、速度与朝向等实体值为零。用时间控制周期，避免靠绘制次数累加计时。

表达式在加载期编译，单条最多 1024 字符、128 个表达式节点、32 层和 32 个临时变量。每个实例最多保留 128 个普通变量。单条表达式的循环和掷骰共用 1024 次额度，同一轮骨骼采样累计上限 16384 次。超出执行额度、除零或最终结果非有限时返回零。粒子、动作系统和服务端 JS 保持原来的规则。

同一时刻的模型、发光层和定位器各自从同一份变量初值开始计算。定位器只访问部分骨骼，未访问的变量仍会保留到下一帧。达到 128 个不同变量名后，已有变量仍可更新，新名称的写入会被忽略。

#### 1.3.0 模型表达式 {#model-molang}

两版客户端共用编译器。[数学库](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/molangreference/examples/molangconcepts/mathfunctions?view=minecraft-bedrock-stable)的 61 个名称均可用，含常量 `math.pi`。表中常用函数之外还有 `math.sign`、`math.copy_sign`、`math.inverse_lerp`、`math.hermite_blend`、`math.random`、`math.random_integer`、`math.die_roll`、`math.die_roll_integer`。缓动函数写作 `math.ease_in_out_quad(起点,终点,进度)`。方向选 `in`、`out`、`in_out`，曲线选 `sine`、`quad`、`cubic`、`quart`、`quint`、`expo`、`circ`、`back`、`elastic`、`bounce`。随机序列在同一播放实例的同一时刻重复求值时保持稳定。

**给模型提供初值**　下面是 NeigeEngine 扩展字段。将它放入自由模型工程或基岩几何 JSON 的最外层，与 `textures` 或 `minecraft:geometry` 并列。可省略整个字段。外部编辑器可能丢弃扩展字段，发布前请核对导出文件。

```json
{
  "neigeengine:molang": {
    "arrays": {"height": [2, 6]},
    "properties": {"mode": "wave"},
    "initialize": ["v.index = 1;"],
    "pre_animation": ["v.limit = q.property('mode') == 'wave' ? array.height[v.index] : 0;"]
  }
}
```

把 `root` 的位置 Y 轴写成 `math.sin(q.anim_time * 180) * v.limit`。首帧执行初始化，各次取样在骨骼之前执行预处理。重复绘制同一时刻从相同的初值重算。每组脚本最多 32 条，数组和属性各最多 128 项，每个数组最多 128 个数值、布尔或字符串。字符串保留大小写，表达式中用单引号。数组下标截去小数，负数归零，超长循环取余。

- `t.p.a=3; v.copy=t.p; t.p.a=4; return v.copy.a;` 返回 3。点号访问结构体字段，赋值保留原结构的值。
- `t.n=0; loop(10,{t.n=t.n+1; t.n>=4?break;}); return t.n;` 返回 4。支持嵌套花括号、条件中提前返回和 `continue`。循环体写成代码块。
- `for_each(t.r,c.riders,{t.total=t.total+t.r->q.health;}); return t.total;` 汇总最多 32 个直接乘客的生命。也可用 `c.vehicle` 和 `c.player`。箭头只读，访问的是位置、年龄、生命、朝向及基本状态快照。不能修改其他实体。
- `q.timer_flag_2 ?? 9` 在没有对应值时返回 9。零是有效值。`q.any`、`q.all`、`q.approx_eq`、`q.in_range`、`q.count`、`q.combine_entities` 可组合使用。运算符短路，不执行被跳过的分支。

**查询范围**　`context.` 可缩写为 `c.`。脚本应按使用场景选择数据。没有目标实体的世界模型可以通过 `c.player->q.health` 读取本地玩家血量。

| 场景 | 例子与边界 |
| --- | --- |
| 时间和相机 | `q.state_time` 按动作开始计时，`q.delta_time` 为相邻快照间隔，`q.frame_alpha` 为渲染插值，`q.key_frame_lerp_time` 为相邻关键帧进度。支持 `q.camera_rotation(1)`、`q.distance_from_camera`、`q.camera_distance_range_lerp(2,8)`、`q.time_of_day`、`q.moon_phase` |
| 骨骼与位置 | `q.position(0)`、`q.position_delta(1)`、`q.movement_direction(2)` 分别以 0、1、2 指定 XYZ。`q.bone_origin('root').y`、`q.bone_rotation('root').x`、`q.bone_aabb('root').max.z` 读取该骨骼的初始姿态及自身网格包围盒。`q.get_locator_offset('tip',1)` 取模型定位器的原始偏移 |
| 装备与生物 | `q.is_item_equipped('off_hand')`、`q.is_item_name_any('slot.weapon.mainhand',0,'minecraft:bow')`、`q.equipped_item_any_tag('slot.weapon.mainhand','minecraft:swords')`、`q.hurt_time`、`q.is_riding`、`q.is_on_fire`、`q.is_gliding` 等。使用 Java 版物品 ID 和标签，特殊生物状态依赖客户端同步 |
| 数据缺失 | [官方查询目录](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/molangreference/examples/molangconcepts/queryfunctions?view=minecraft-bedrock-stable)中的名称可识别。实际数据由客户端的 `Molang`、`MolangSnapshot`、`BedrockModel.bindGeometry` 提供。基岩独有组件组、行为包、世界种子、部分服务端 AI、控制器及渲染状态没有对应值，直接参与数值计算时为 0。用 `??` 处理未提供的值。拼错的查询名仍触发通道回退 |

**跨帧查询**　`q.bone_orientation_trs('root').r.y` 读取基础层上次绘制完成的模型空间旋转角度。`.t` 是位移，`.s` 是缩放。`q.bone_orientation_matrix('root')[13]` 读取列主序矩阵的 Y 平移。最多跟踪 32 个请求过的骨骼，首次可用 `??` 回退。重复渲染和定位器不会提前改变同一时刻的输入。隐藏骨骼、独立蒙皮关节与无持久实例的物品视图不保证有姿态。镜像、奇异缩放的分解可能丢失方向。

**环境和实体**　`q.heightmap(q.position(0),q.position(2))` 读世界表面高度。`q.above_top_solid(x,z)` 使用 Java 版阻挡移动的高度图。`q.relative_block_has_any_tag(0,-1,0,'minecraft:logs')` 检查下方一格。位置请求在下一次快照采集，每次最多 32 个，只访问已加载区块。`q.block_state('axis')` 和 `q.has_block_state('axis')` 读取当前坐标。帧时间以当前实例相邻快照为准，保留 30 次，`q.average_frame_time(4)` 取最近五次。计分板只读客户端同步的前 128 个目标，如 `q.scoreboard('coins') ?? 0`。护甲槽 0 至 3 对应头至脚，材质和纹理按 Java 装备资源名处理。1.20.1 用离地上升估计跳跃，生物变种编号、跳跃、挥手和游泳能力均可能与基岩版不同。

**移植时如何补值**　1.3.0 识别 306 个稳定查询名，240 个有专门的计算或取值逻辑。没有可用数据的查询可以在 `initialize` 或 `pre_animation` 中提供模型局部值。例如 `v.query.timer_flag_2=q.anim_time<1;` 使原关键帧里的 `q.timer_flag_2` 在前一秒为真。`v.query.get_pack_setting.size=4;` 对应 `q.get_pack_setting('size')`。补值不会取代已有的 0 或 false，也不跨箭头传给乘客。模型表达式不会执行 JS、读文件或发网络请求，不能直接运行整套基岩行为包和动画控制器。

<details>
<summary>1.3.0 尚未直接提供数据的 66 个查询名（省略 q.）</summary>

```text
block_face can_damage_nearby_mobs cape_flap_amount
client_memory_tier cooldown_time cooldown_time_remaining
effect_emitter_count effect_particle_count equipped_item_is_attachable
eye_target_x_rotation eye_target_y_rotation facing_target_to_range_attack
get_actor_info_id get_level_seed_based_fraction get_pack_setting
had_component_group has_any_leashed_entity_of_type heartbeat_interval
heartbeat_phase is_attached is_attached_to_entity
is_avoiding_block is_avoiding_mobs is_bribed
is_celebrating_special is_cooldown_category is_delayed_attacking
is_emoting is_ghost is_idling
is_jump_goal_jumping is_lingering is_on_screen
is_orphaned is_pack_setting_enabled is_pack_setting_selected
is_persona_or_premium_skin is_ram_attacking is_selected_item
is_stalking item_slot_to_bone_name kinetic_weapon_damage_duration
kinetic_weapon_delay kinetic_weapon_dismount_duration kinetic_weapon_knockback_duration
last_hit_by_player leashed_entity_count life_span
log out_of_control server_memory_tier
shield_blocking_bob skin_id spellcolor
structural_integrity surface_particle_color surface_particle_texture_coordinate
surface_particle_texture_size ticks_since_last_kinetic_weapon_hit time_since_last_vibration_detection
timer_flag_1 timer_flag_2 timer_flag_3
total_emitter_count total_particle_count touch_only_affects_hotbar
```

</details>

#### 排查缺失动作

在客户端日志中搜索 `animation/texture fallback`，按资源路径、动作、骨骼和通道检查。单个无效通道退回原姿态，其他通道继续。无效的同名外部动作优先保留有效的内嵌动作。识别出名字但无法读取内容的动作可显示静止姿态。拼错的动作名仍然报错。模型结构、基本贴图、几何和容量限制继续严格校验。多次换包时，检查图集数与像素总量是否在停播并释放缓存后归零。

自由模型可选的发光遮罩缺失、尺寸不符或 PNG 解码失败时，受影响的材质仍显示基础色。若动画帧设置无效，先检查 `frame_time` 和 `frame_order` 的值与类型。

#### LabPBR 与第三方光影 {#pbr-study}

1.3.0 为自由模型的运行时图集提供可选的 [LabPBR](https://shaderlabs.org/wiki/LabPBR_Material_Standard) 材质。客户端自行安装光影加载器和光影包。未安装时仍绘制基础色和发光层。服务端无需添加光影依赖。

| 实测游戏版本 | 加载器及渲染组件 | 光影设置 |
| --- | --- | --- |
| 26.3 NeoForge | Iris 1.12.3、Sodium 0.9.4 | Complementary Reimagined r5.10.1，RP Support 选 labPBR |
| 1.20.1 Forge | Oculus 1.8.0、Embeddium 0.3.31 | 同上。旧版加载器可能提示新版群系或环境变量缺失 |

**自由模型**　在 Blockbench 中给同一材质的贴图设置相同的 `group`，面指向 `color`。每张贴图按 `pbr_channel` 选择用途。宽度要和基础图一致，高度可以与整张图或单帧一致。单帧数据在所有帧复用。材质与基础色共用 UV、帧序和时钟。使用预设的 `texture` 覆盖整个工程时，不再套用工程中的材质分组。

| 通道 | 读取方式 |
| --- | --- |
| `normal` | 自由模型的 OpenGL 切线空间法线。保留 X，翻转 Y，输出 DirectX 方向 |
| `height`、`ao` | 各取灰度图的红通道，分别写入法线图的 A、B。白色最高，白色 AO 表示无遮挡。转换时高度最小为 1 |
| `mer` | 红通道 ≥ 128 选通用金属 255，否则选介质 F0 约 4%。绿通道发光量映射至 0–254。蓝通道按线性粗糙度处理，平滑度为 `1 - sqrt(B / 255)` |
| `labpbr_normal`、`labpbr_specular` | 本引擎扩展，各自优先于分通道转换。直接使用已打包的 RGBA，适合预设金属、次表面散射、指定 F0 或已经处理过的法线。保留 PNG 的透明像素颜色 |

普通基岩模型的独立 PNG 由光影加载器按资源包规则处理，可在基础图旁放置同名 `_n.png`、`_s.png`。原有 `_e.png` 仍是单独发光层。检查发光遮罩和材质发光是否叠加。[不同光影包的材质标准](https://shaders.properties/current/how-to/pbr_standards/)不同，需确认光影包支持实体材质。光照、切线重建、视差、反射和阴影由加载器和光影包决定。开启某个通道不保证光影包会使用它。

**成本和排查**　图集按基础色、法线、镜面三份像素计入 32 Mi 像素总额。额外两张超出预算时只分配基础图集。2048 × 2048 的三张 RGBA8 图约占 48 MiB，另计解码、重载缓存和驱动开销。错误的附图按通道回退。先检查分组、尺寸和光影包设置，再看 `blockbench-pbr` 是否注册、`blockbench-pbr-loads` 是否随首次采样或重载增长、`blockbench-pbr-failures` 是否为 0。客户端换包或切服后检查旧图集是否释放。其他版本的加载器、光影包及不同显卡后端应分别验证。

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

启用后，客户端按每秒 20 步模拟独立粒子，使用已加载地形的方块碰撞形状，画面在两步之间插值。collision_radius 为包围盒半径，范围 0 到 0.5 格。coefficient_of_restitution 控制反弹速度，collision_drag 在接触时减速，expire_on_contact 可直接移除粒子。数值应为有限非负数。客户端限制初速和反弹后速度到每秒 80 格，限制加速度长度为 160。单次不会补算超过四刻的不可见历史，超出时舍弃过期粒子。粒子只支持[列出的数值运算](particles.md)，不执行碰撞事件脚本，也不模拟与其他实体的碰撞。

## 扩展接口

在玩家所属线程通过 `NeigeEnginePlugin#getEffects()` 获取服务端管理器。以 `viewer` 为接收者，管理器提供 `play(viewer, id)`、`playAt(viewer, id, x, y, z)`、`attach(viewer, id, targetUuid)`、`animate(viewer, id, clip)` 和 `stop(viewer, id)`。目标 UUID 由客户端在当前世界内解析。目标暂时不可见时跳过绘制，计时继续。方法的返回值表示是否接受播放请求，实际渲染需以客户端观察为准。

客户端附属在初始化时调用 `NeigeEngineMod.registerEffectType(type, factory)` 注册唯一的自定义世界类型。工厂读取公开预设并返回 `EffectAsset`，可提供自己的纹理、渲染类型、动画片段和绘制实现。绘制阶段只使用提取好的矩阵、时间、相机朝向和资源，避免访问游戏世界或加载文件。重复注册以及覆盖内置类型会报错。

联调方法见[测试与排障](testing-and-troubleshooting.md)。
