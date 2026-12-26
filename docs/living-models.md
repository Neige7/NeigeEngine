# 生物模型与动作

服务端可以指定某位观察者看到的生物外观。目标需要已经出现在客户端世界里。引擎只改变绘制，服务端碰撞、实体位置、名称和伤害判定保持原样。添加独立效果请使用 `play-effect` 和 `attach`。

## 直接读取 YSM 玩家工程

实验功能。使用本版客户端与服务端，给模型预设填写单个 `ysm` 路径，指向明文 spec 2 目录中的 `ysm.json`。资源目录示例为 `resources/assets/neigeengine/ysm/red/`。保留清单里的相对路径，使用小写英文、数字、下划线、点、短横线和斜杠。客户端从清单读取角色、独立手臂、基础贴图和动画。缓存按模型预设 ID 区分，加载时在内存中换算坐标与动作，无需另外导出自由模型、几何或动作文件。与 `geometry`、`animations`、`texture` 互斥。

```yaml
# 按清单显示默认外观。
ysm_red:
  # 明文工程清单。
  ysm: neigeengine:ysm/red/ysm.json
# 同一工程的另一种外观。
ysm_plain:
  # 复用原工程清单。
  ysm: neigeengine:ysm/red/ysm.json
  # 仅覆盖清单声明的复选框。
  ysm-options:
    # 隐藏示例中的头饰。
    red_bow_headdress: false
```

用现有外观命令 `entity-model: set ysm_red` 和 `entity-model: restore` 试穿和还原。第二个预设对应默认角色的头饰。只有清单表单中声明的简单复选框变量可覆盖，键去除 `v.`。需要时用 `ysm-texture` 选一张清单中的 PNG 文件名（去扩展名）。具有标准手和手持定位组时默认使用原版剑、弓、盾的掌心校准。弓跟随物品定位骨的显隐、位移和缩放。遇到符合标准层级、持弓落到身后或满弓拉弦手越过躯干的动作时，加载器会在内存中调整末段手臂姿态。快速开弓会结束取弓动作。设 `ysm-grip: false` 可保留作者的原始动作及挂点，关闭这几种物品的校准。更新资源后执行 `neigeengine resources reload` 并重新穿戴。

观察 `model-format`、`ysm-manifest`、`ysm-missing` 与 `ysm-partial`。动作集以有效的 `idle` 为入口，支持 main、arm、extra、有限的第一人称与并行轨道。仅支持等比缩放及一张基础贴图，拒绝镜像和旋转 UV。目录资源经 NE 明文同步。加密成品、直接 ZIP、完整控制器与脚本、可视轮盘、附属模组和载具等超出本入口范围。

## 自动选择生物外观

在 `entity-models/` 下用多个 YAML 文件定义外观规则，模型资源仍放在 `models/`。配套客户端会根据生物的名称、类型、分类、当前生命值和生命上限选择模型。默认的 `guardian-demo` 处于关闭状态。启用后，去色名称恰好为「守卫」且匹配 `hostile-mob` 的怪物会显示为内置的 `guardian`。

例如，只想把血量低于 100 的守卫尸壳变成晶体，可以保持默认示例关闭，新建 `entity-models/guards.yml`。

```yaml
# 规则 ID 在 entity-models 目录内唯一。
wounded-guard:
  # 启用这条外观规则。
  enabled: true
  # 数值越大越优先，范围为 0 到 1024，默认 0。
  priority: 20
  # 引用 models 目录中的模型预设。
  model: guardian
  # 只对本条规则生效的条件。
  entity-condition:
    # 只匹配尸壳。
    entity-type: "minecraft:husk"
    # 名称正文必须完整匹配。
    name: "equals: 守卫"
    # 允许任意名称颜色。
    ignore-color: true
    # 治疗到 100 点时退出此规则。
    health: "<: 100"
  # 同时要求匹配本条条件和 entity-conditions 中的 hostile-mob。
  rule: "this && hostile-mob"
```

执行 `/neigeengine reload` 后，剩余 99.5 点生命的红名「守卫」尸壳会显示晶体。同名村民、生命值回到 100 的尸壳和改名后的守卫都不再命中。只写 `entity-condition` 或只写 `rule` 也可以。两者同时出现时以表达式为准，`this` 代表本条内联条件。详细写法见[实体条件](entity-rules.md)。

- 每个生物只采用一条规则。先比较优先级，同级按规则 ID 升序选第一条。每次重载最多启用 128 条规则，规则和引用的命名条件合计不超过 128 KiB。
- 客户端每 4 刻检查观察者周围 64 格内已加载的 `Mob`，不自动替换玩家或盔甲架。最多同时使用 32 个自动外观，名额不足时依次优先保留高优先级、近距离、实体数字 ID 较小的目标。手动指定的模型、方块和场景特效可优先使用总共 128 个实例名额。
- 同一实体继续使用同一预设时，动画与手动分层继续播放。自动外观在隐身、死亡、卸载后释放。恢复可见时重新匹配，切服时清空旧配置。命中模型的几何、贴图或初始动作损坏时保留原版外观，资源刷新后再尝试加载。
- 手动 `set` 优先于自动匹配，只影响指定观察者。`restore` 解除手动覆盖，下一次检查时按最新条件重新选择。旧客户端不会收到自动规则，原有手动命令继续可用。

可复用[实体匹配规则](entity-rules.md)。每个目标独立判断，名称相同的生物可以有不同外观。观察者权限等服务端决定的差异仍通过手动命令控制。

## 手动指定外观

使用配套 Mod，在 [models/example.yml](../server-plugin/src/main/resources/models/example.yml) 中确认已有 `guardian`。在按键的服务端或客户端动作中配置 `"entity-model: set guardian"`，切到第三人称观察自己。使用 `"entity-model: restore"` 恢复。只在需要的绑定里添加动作。

插件或服务端按键脚本可调用 `effects.model(viewer, targetUuid, "set guardian")`。第一个参数是观察者 Player，第二个参数是目标 UUID，第三个参数使用下表中的命令。调用前按业务规则检查权限和目标，使用观察者的区域线程。返回 true 表示请求已发送。客户端必须已就绪并声明能力位 8。客户端不接收服务端脚本和权限配置。

| 命令 | 作用 |
| --- | --- |
| `set guardian` | 替换当前外观，预设必须为 model。持续至还原、死亡、卸载或会话清理 |
| `restore` | 释放该目标的模型和动作，重新参与自动匹配。没有匹配时恢复原版绘制 |
| `hide ring` / `show ring` | 隐藏或显示 ring 及其子树，手持物随对应定位器显隐 |
| `animate pulse` / `animate` | 播放指定基础动作，省略名称恢复自动状态选择 |
| `emote wave` / `emote` | 播放已登记的轮盘动作，省略名称取消。需要 `PLAYER_CONTROLLERS` |
| `flight 0 1` | 远端玩家当前未飞行，但具有飞行权限。需要 `PLAYER_CONTROLLERS` |
| `layer ring pulse` / `layer` | 替换全部手动层或清空手动层 |
| `layer-set ring pulse 4 1.5 60` | 在 ring 及其后代播放 pulse，过渡 4 刻，速度 1.5 倍，持续 60 刻。其他手动层继续播放 |
| `layer-clear ring` / `layer-clear` | 移除该骨骼的手动层，省略名称移除全部手动层。配置的自动层在下一刻恢复 |

每个实体最多同时控制 8 个分支。几何、双手、粒子、声音和乘客定位器共用当前姿态。整组实例的资源按预设 ID 编译并复用，多个实体独立计时。指定模型缺少几何或纹理、初始动作不可用或模型刷新失败时恢复原版。已隐身或旁观的目标交回原版判断，死亡或卸载后需要重新指定。

### 玩家动作与手部挂点

在模型预设中设置 `state-clips` 以启用自动动作。将以下字段放入动作文件，与 `animations` 同级。示例假设模型有 `RightHand` 和 `LeftHand` 两根骨骼。

```json
{
  "neigeengine:player_motion": {"version": 2},
  "neigeengine:player_rig": {
    "version": 1,
    "anchors": {
      "right_palm": {"bone": "RightHand"},
      "left_palm": {"bone": "LeftHand"}
    },
    "right": {
      "anchor": "right_palm",
      "items": {
        "minecraft:bow": {
          "hold": {"grip": [0, 0, 0]},
          "using": {"grip": [0, 0, 0], "support": [0, 0, 8], "draw_ticks": 20}
        }
      }
    },
    "left": {"anchor": "left_palm"}
  }
}
```

在 `animations` 中为右臂添加 `hold_mainhand:bow` 和 `use_mainhand:bow`，左臂对应 `hold_offhand:bow` 和 `use_offhand:bow`。版本 2 只覆盖各轨道实际写入的通道。按物品全名定义的 `hold_mainhand$minecraft:bow` 优先于按类别定义的动作。

挂点的 `bone` 与 `locator` 二选一。可选的 `offset` 用模型像素，`rotation` 用角度。使用物品时，`grip` 保持在掌心，`support` 在 `draw_ticks` 指定的刻数内向另一只手对齐。如果主手已匹配到专用手持模型且能取得定位器，优先使用该模型。

### 可选玩家控制器

在动作 JSON 的根对象中加入以下字段。请在同文件的 `animations` 或原模型内提供 `blink`、`focus` 和 `wave`。示例每隔 48 刻眨眼 5 刻，瞄准可以立即打断眨眼。

```json
{
  "neigeengine:player_motion": {"version": 2},
  "neigeengine:player_controllers": {
    "version": 1,
    "controllers": [{
      "name": "face",
      "initial": "open",
      "states": [
        {"name": "open", "blend_ticks": 2, "transitions": [
          {"to": "aim", "when": "aiming"},
          {"to": "blink", "after_ticks": 48}
        ]},
        {"name": "blink", "clip": "blink", "transitions": [
          {"to": "aim", "when": "aiming"},
          {"to": "open", "after_ticks": 5}
        ]},
        {"name": "aim", "clip": "focus", "blend_ticks": 2,
         "transitions": [{"to": "open", "when": "!aiming"}]}
      ]
    }],
    "emotes": [{"clip": "wave", "duration_ticks": 65, "cancel_when": "moving || using || hurt"}]
  }
}
```

控制器按声明顺序覆盖 v2 动作和轮盘动作。只替换实际写入的局部旋转、位置和缩放，后写的通道优先。状态省略 `clip` 时让出该层。控制器共用的配置在加载时检查，计时和中断姿态按目标单独保存。缺少动作或骨骼、含全局旋转、四元数、可见性或事件、条件非法或配置越界时，客户端会记录警告并停用该控制器区段。基础动作和挂点仍可使用。

- 最多 4 个控制器，每个最多 16 个状态。每状态最多 8 条转移，总计最多 128 条。每刻按顺序取首个匹配项，每控制器最多切换一次。`when` 和 `after_ticks` 至少填一个，同时存在时均须满足。
- `when` 和 `cancel_when` 接受以下信号和 `!`、`&&`、`||`，优先级依次降低。最多 128 个字符和 8 项。`after_ticks` 与 `duration_ticks` 取 1–1200，`blend_ticks` 取 0–20，状态默认 0，轮盘默认 2。
- 每个控制器和整个轮盘各最多涉及 64 根不同骨骼。最多 16 项轮盘动作，同一刻取最后的有效请求。手动基础动画期间停用控制器并丢弃轮盘请求，使用 `animate` 恢复。

可用信号

`moving` `forward` `backward` `left` `right` `turn_left` `turn_right` `sprint` `sneak` `ground` `air` `rise` `descend` `jump` `fall` `land` `climb` `ride` `fly` `can_fly` `glide` `swim` `water` `lava` `sleep` `hurt` `attack` `using` `aiming` `blocking` `helmet` `chestplate` `leggings` `boots` `main_hand` `off_hand` `left_handed` `left_hand` `right_hand` `use_left` `use_right` `attack_left` `attack_right` `bow` `crossbow` `sword` `shield`

在观察者所属线程使用 `api.player(viewer)` 的 `playModelEmote(uuid, "wave")` 和 `stopModelEmote(uuid)`。为其他玩家应用模型后以及飞行状态变化时，在目标所属线程读取实际飞行和权限两个标记，再切到观察者所属线程核对会话和模型后调用 `setModelFlight(uuid, flying, canFly)`。普通 `state-clips.fly` 映射与玩家动作中的 `fly` 片段都能收到飞行状态，无需声明控制器。本人直接读取本地能力。远端缺少通知时只能使用客户端可见的信息。换装、重载后需重新下发。返回值仅表示是否发出指令。

### 分层控制

分层命令要求观察者具有能力位 8192。服务端动作和客户端动作都可写 `"entity-model: layer-set ring pulse 4 1.5 60"`。骨骼和动作名必填。其余参数依次为过渡刻数（0 到 20，默认 0）、速度（0.05 到 4，默认 1）、持续刻数（0 到 72000，默认 0 表示手动清除）。播放速度影响采样及粒子、声音事件，持续时间按游戏刻计算。手动层优先于同名骨骼的自动层。子骨骼使用最近一层的局部动作，仍会跟随父骨骼在空间中的变换。

在 `models/` 的模型预设中加入下面的设置，让晶体根节点继续旋转，圆环单独响应武器动作。

```yaml
# 按骨骼指定自动层。
animation-layers:
  # 对应几何中的 ring 骨骼。
  ring:
    # 自动切换时从当前姿态过渡两刻。
    blend-ticks: 2
    # 按资源原速播放。
    speed: 1
    # 与基础层使用相同的状态名。
    state-clips:
      # 未匹配其他状态时的必填动作。
      idle: pulse
      # 普通挥动。
      attack: spin
    # 按物品选择挥动和使用动作。
    weapon-clips:
      # 挥动铁剑时优先于普通挥动。
      "minecraft:iron_sword":
        # 只改变圆环分支。
        attack: slash
```

层切换中再次打断会保留当时的姿态。移除没有自动控制的层后立即恢复父层。基础动作与分支动作各自触发资源中的事件，同一特效只应放在一个动作时间轴内。模型预设中的新字段会被旧 Mod 忽略。

### 可选动态骨骼

在生物外观预设的 `animations` 文件根对象加入 `neigeengine:player_dynamics`，已有的 `animations` 动作表照常保留。这个区段可单独使用。先在模型中把需要摆动的部分分组，把轴心放在固定端，将示例的 `tip` 换成真实骨名。示例中向前走时发梢向后偏，Y 轴锁定。模型的朝向、轴心和余量不同，先用小角度试走和急停。

```json
{
  "animations": {},
  "neigeengine:player_dynamics": {
    "version": 1,
    "bones": {
      "tip": {
        "frequency": 2.4,
        "damping": 0.65,
        "response": 0.1,
        "min": [-6, 0, -4],
        "max": [2, 0, 4],
        "forward": [-0.75, 0, 0],
        "right": [0, 0, -0.5],
        "up": [-0.3, 0, 0],
        "turn": [0, 0, 0.01]
      }
    }
  }
}
```

每个角色按客户端游戏刻推进二阶跟随。每轴将速度乘以对应系数后求和，得到该轴的目标角度。例如以每秒 4 格向前直行时，上例的 X 轴目标是 −3°。动作混合后绕关节自身的局部轴追加旋转，基础动作、关节轴心和缩放保持原设定，子骨骼自然继承父骨骼变换。模型、发光、蒙皮和定位器只读取前后两刻的插值。避免在同一部件再叠一套相同的 `math.second_order` 跟随。

| 每根骨骼的字段 | 含义和取值 |
| --- | --- |
| `frequency`、`damping` | 必填，频率 0.1–8 Hz，阻尼比 0.05–4。降低阻尼通常会增加回摆 |
| `response` | 目标速度响应系数 −4 至 4，默认 0。正值提前响应，负值可产生初始反向摆动 |
| `min`、`max` | 必填，各为 X、Y、Z 三个局部附加角度，单位为度。最小值在 −90 至 0，最大值在 0 至 90。两端写 0 锁住该轴。目标和每个积分子步都限幅，触限时卸掉向外速度 |
| `forward`、`right`、`up` | 按实体当前偏航取向前、向右及世界向上的速度，单位为格/秒 |
| `turn`、`pitch` | 向右转和向下看为正，单位为度/秒，偏航跨 ±180° 取短弧 |

五项驱动都是 X、Y、Z 三元系数，每个分量为 −32 至 32，省略为零。每根骨骼至少有一个未锁定且有驱动的轴。版本为数字 1，每个模型可配置 1–32 根骨骼。使用标准 JSON 和唯一键。骨名不存在、重复设置、未知字段、类型或范围错误会记录警告，停用该模型的整个动态区段，其他有效动作继续播放。

首刻、断刻、单刻移动超过 8 格、上下坐骑、睡眠切换、重新指定模型和世界卸载都会丢弃历史。较小的位置修正会按观察者实际看到的位移响应。没有额外的逐刻同步，双方角度可能因网络插值略有差异。通过效果诊断中的 `player-dynamics` 查看 `tick`、`reset` 和 `bones` 的本刻角度。修改文件后执行 `neigeengine resources reload`，按需重新指定外观。移除此区段即可关闭。此功能只模拟摆动，未提供布料或身体碰撞求解。

## 自动动作与动画库 {#clip-library}

1.7.0 起，`state-clips` 可以把后退、左移和右移分别映射为 `walk-back`、`walk-left`、`walk-right`。先设置基础状态 `ride`、`swim`、`fly` 或 `sneak`，再按需加 `-walk`。骑乘、飞行和潜行还可加 `-sprint`。滑翔使用 `glide`，潜行后退使用 `sneak-back`。保留 `idle` 与 `walk` 作为回退。

在模型的动画 JSON 顶层加入以下两个字段。这里的 `spin` 指向单个基岩动作对象，文件中直接写 `animation_length`、`bones` 等字段，不再包一层 `animations`。引用名称不能与内嵌动作重复。

```json
{
  "variable-playback": true,
  "clip-resources": {"spin": "demo:animations/spin.json"}
}
```

现在可在生物主动作中使用 `idle: spin@1.5`。完整同名动作优先，倍率须大于 0 且不超过 16。包含声音或粒子事件的动作只允许原速。单个动作中的 `smooth_time` 以毫秒指定切换过渡，最多 20 刻。外观指令先于实体到达时，客户端最多暂存 64 个 UUID，每个保留最新一次替换，等待最多 40 刻。

## 模型配置

可用[基岩数值型几何和动作](effects.md)或 [Blockbench 自由模型](effects.md#blockbench)。自由模型里的组名就是骨骼名，手持物和乘客使用定位器名称。出生点以脚底为原点，朝向随身体旋转。按需在 model 预设上添加下列字段。

```yaml
# 设为 true 时关闭原版名牌，默认遵循游戏的可见性。
hide-name: true
# 主手定位器在几何的 locators 中定义，省略时不渲染主手。
main-hand: tip
# 副手定位器同理。
off-hand: top
# 启用自动动作。
state-clips:
  # 普通状态的动作。
  idle: spin
  # 没有匹配到武器时的挥动动作。
  attack: pulse
# 根据物品的注册名覆盖自动攻击或使用动作。
weapon-clips:
  # 铁剑专属动作。
  "minecraft:iron_sword":
    # 主手挥动时触发。
    attack: slash
```

手持物使用游戏的第三人称左右手渲染。武器规则按主手挥动或当前使用的物品匹配 `attack` 或 `use`，受伤动作优先。需要同时启用 `state-clips`。定位器的偏移以模型像素计，手持物跟随骨骼旋转和缩放。

在几何中按游戏乘客顺序声明连续的 `sit0` 至 `sit19`。每个已定义座位控制对应生物乘客的绘制偏移与姿态。未定义、被隐藏的定位器使用游戏原始位置。该功能不创建骑乘关系，也不改变玩家的实际视点。过大的视觉偏移可能与选取框不一致。

内置晶体的第一座 `sit0` 在根骨骼上，第二座 `sit1` 在圆环上。隐藏 `ring` 时，第二位乘客跟随原版位置，第一位仍跟随根骨骼。第一位离开后，余下的乘客按新的游戏顺序重新占座。坐骑或乘客处于隐身、旁观状态时保留原版位置。见[实测步骤](render-load.md)。

当前使用原版 LivingEntityRenderer 的生物绘制流程。完全接管渲染器的其他 Mod、自定义装备层及描边效果需单独适配。

## 第一人称手臂

从 1.10.0 起，Forge 1.20.1 和 NeoForge 26.3 都能从模型动画 JSON 中选择两棵独立的手臂骨骼子树。将下面的字段和 `animations` 放在同一级。骨名区分大小写，左右按角色身体部位确定。空手挥动与双手地图继承游戏的手部变换，物品模型仍使用各自的第一人称姿态。没有独立手臂绘制的道具不会额外出现一只手。

```json
{
  "neigeengine:first_person": {
    "version": 1,
    "right": {"bone": "RightArm", "scale": 1.05},
    "left": {"bone": "LeftArm", "offset": [0, 0, 0], "rotation": [0, 0, 0]}
  }
}
```

肩轴对应原版手臂轴心，不继承全身缩放、躯干和第三人称武器动作。每侧必填 `bone`，可指定已有的 `clip`。片段按穿戴时间采样，只控制骨骼姿态。每侧的 `scale` 默认 1，取 0.25 至 2，`offset` 为三个模型像素分量，每轴绝对值至多 16，`rotation` 为 XYZ 度数，每轴绝对值至多 180。向量默认全零。

单贴图基岩模型可在版本字段旁提供选填的 `geometry` 对象，内含 `description.texture_width`、`description.texture_height` 和 `bones`，坐标沿用 NE 的几何约定。两棵子树不能重叠，总计至多 64 根骨骼与 256 个方块。独立几何也受客户端本地上限约束。关闭此功能时移除整个区段。区段非法时查看客户端日志中的资源名与字段，原版手臂继续可用。
