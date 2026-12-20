# 轨迹、方块震波和世界 GIF

在 `plugins/NeigeEngine/` 下将 `comet`、`impact`、`flare` 分别保存到 `trails/`、`shockwaves/`、`gifs/` 内的 YAML 文件，保存后执行 `/neigeengine reload`。同一名玩家再次播放同一 ID 会替换旧实例，其他观察者独立。使用配套客户端，服务端仅向声明了 `WORLD_MOTION` 能力的客户端发送这三类播放指令。带 `locator` 的轨迹还要求 `LOCATOR_TRAILS`（67108864），缺少该能力的客户端收不到这类预设及播放指令。

## 可用预设

```yaml
# 在 trails/ 下定义移动实体的渐隐带状轨迹。
comet:
  # 实例最长保留十秒。
  duration-ticks: 200
  # 每两个游戏刻采样一次。
  sample-ticks: 2
  # 每个采样点保留两秒。
  lifetime-ticks: 40
  # 位移超过八格时断开旧轨迹。
  break-distance: 8
  # 轨迹宽度，单位为格。
  width: 0.25
  # 相对实体脚底抬升一格。
  offset-y: 1
  # 轨迹的 ARGB 整数颜色。
  color: -1
  # 采样纹理，省略时使用原版白色混凝土。
  texture: minecraft:textures/block/white_concrete.png
```

```yaml
# 在 shockwaves/ 下定义地表方块抛起后依次落地的效果。
impact:
  # 震源到边缘的距离，单位为格。
  radius: 4
  # 最高抬升距离，单位为格。
  height: 0.8
  # 从中心扩散到外圈所需的游戏刻。
  travel-ticks: 20
  # 每个方块从离地到落回原位所需的游戏刻。
  lift-ticks: 16
  # 弧线最高点的倾斜角度。
  tilt-degrees: 12
  # 从震源向下找地面的最大格数。
  ground-search: 8
  # 整体超时，最后一个方块落地时也会提前结束。
  duration-ticks: 60
```

```yaml
# 在 gifs/ 下引用客户端随附的 GIF 资源。
flare:
  # 资源包内的 GIF，使用命名空间路径。
  texture: neigeengine:media/test.gif
  # 显示宽度，单位为格。
  width: 2
  # 显示高度，单位为格。
  height: 2
  # 动图结束后循环播放。
  loop: true
  # 相机距离超过此值时暂停绘制。
  render-range: 64
  # 五秒后释放实例。
  duration-ticks: 100
```

## 世界 GIF 的朝向

省略 `facing` 或填写 `camera` 时，动图始终面对镜头。选择 `fixed` 时，朝向相对于世界固定。用 `play-effect-at` 可把它放在墙面、地面或斜坡上，用 `attach-effect` 可让动图随目标移动，同时保持原来的朝向。两种模式都支持 `roll`。

随包的 [gifs/example.yml](../server-plugin/src/main/resources/gifs/example.yml) 已包含 `demo-flare` 和 `demo-fixed-flare`。已有 `gifs/` 目录不会被覆盖，可以将下面的预设放到 `gifs/sign.yml`，已有同名预设时只保留一份。

```yaml
# 相对世界固定的动图，玩家转动镜头时画面不跟随旋转。
demo-fixed-flare:
  # 使用客户端随附的 GIF。
  texture: neigeengine:media/test.gif
  # 显示宽度，单位为格。
  width: 2
  # 显示高度，单位为格。
  height: 2
  # 固定朝向，省略则始终面对相机。
  facing: fixed
  # 正面水平角，0 朝南，90 朝西，180 朝北，-90 朝东。
  yaw: 30
  # 正面俯仰角，向下为正，-90 朝天，90 朝地。
  pitch: 15
  # 从正面观察，正值使画面逆时针旋转。
  roll: 20
  # 循环播放。
  loop: true
  # 超过 64 格暂停绘制。
  render-range: 64
  # 十秒后释放实例。
  duration-ticks: 200
```

角度以度为单位，省略时均为 0。`yaw` 与 `roll` 可以超过一圈。`pitch` 范围为 -90 到 90，含两端。`yaw` 和 `pitch` 仅在 `facing: fixed` 时可写。只想倾斜始终面向镜头的动图时，只填 `roll`。不支持的模式、空值、非有限数字和越界俯仰会拒绝整批重载，错误信息包含文件和预设名。

服务端对缺少固定朝向能力的客户端跳过相应预设和播放指令。需要兼容这些客户端时，可另备一个始终面向相机的预设。

## 骨骼和武器刀光

随包的 [trails/example.yml](../server-plugin/src/main/resources/trails/example.yml) 已包含 `demo-blade`。需要独立文件时可把下列内容放到 `trails/blade.yml`，已有同名条目时只保留一份。

```yaml
# 为持武器的骨骼附加短刀光。
demo-blade:
  # 使用几何文件的定位器名称，区分大小写。
  locator: tip
  # 最长持续十秒。
  duration-ticks: 200
  # 每刻采样，捕捉快速挥动。
  sample-ticks: 1
  # 最近八刻的采样点逐渐淡出。
  lifetime-ticks: 8
  # 传送或刀尖跳动超过四格时从新位置重新采样。
  break-distance: 4
  # 刀光宽度，单位为格。
  width: 0.12
```

1. 切到第三人称，在按键的动作列表中按顺序执行 `entity-model: set guardian` 和 `attach-effect: demo-blade`。默认模型的 `ring` 骨骼上有一个名为 `tip` 的定位器。实体原地不动，刀光也会随圆环转动。使用自动选取的生物模型时，请等对应模型出现后再绑定。
2. 执行 `entity-model: animate slash`。单次挥动结束、旧点淡出后，原地静止只保留一个采样点。再执行 `entity-model: layer-set ring slash`，只有圆环骨骼层挥动，刀光仍跟随。用 `stop-effect: demo-blade` 停止刀光，用 `entity-model: restore` 恢复模型。
3. 自定义武器时，将定位器放在需要追踪的骨骼上，例如刀尖。配置值填写几何文件中的定位器名称，`main-hand` 和 `off-hand` 只有在几何文件确实使用这些名称时才有效。模型缩放、骨骼层、动作过渡、朝向和模型偏移均参与采样。轨迹自身的 `offset-x`、`offset-y`、`offset-z` 按世界坐标额外偏移。

省略 `locator` 会跟随原有实体锚点。显式填写空值、空白或非字符串会拒绝重载。目标必须已有当前观察者可见的[实体模型](living-models.md)。没有该模型或定位器时不画轨迹。隐藏所属骨骼、更换或移除模型、目标离开当前世界时停止播放，再显示时需重新绑定。更换手中物品或切换用手时从新位置开始，避免连接前一次挥动。

## 在双端 Action 中调用

将表中动作作为字符串放在 GUI 或按键的服务端、客户端动作列表中。一次触发选择一端，避免同一玩家收到两次播放。

| 动作 | 效果 |
| --- | --- |
| `attach-effect: comet` | 跟踪当前玩家。可在 ID 后加一个已加载实体的 UUID |
| `attach-effect: demo-blade` | 跟踪当前玩家模型的 `tip`。可在 ID 后加目标生物的 UUID |
| `attach-effect: impact` | 以玩家触发瞬间的脚下位置为震源，玩家移动后震源留在原地 |
| `play-effect-at: impact 12.5 64 -8.5` | 以当前世界内指定的坐标为震源 |
| `play-effect: flare` | 在当前视线前方显示 GIF。也可使用上述实体或坐标动作 |
| `play-effect-at: demo-fixed-flare 12.5 65.5 -8.5` | 在世界坐标放置朝向固定的 GIF，转动镜头或走到侧面观察效果 |
| `stop-effect: comet` | 停止指定实例。使用 `*` 会停止全部场景和镜头 |

服务端 Java 入口沿用 `EffectManager.play`、`attach`、`playAt` 和 `stop`，观察者是第一个参数。轨迹要求绑定实体，普通 `play-effect` 默认绑定自己，固定坐标不适用。

## 运行边界与验收

- 轨迹只在游戏刻采样，镜头转动和帧率变化不会增加点数。采样间隔为 1 至 20 刻，最多保留 128 点。原地停留不会积累重复点。传送时重置曲线，目标不可见、死亡或离开当前世界时停止。检查 `neige-effects.world.comet` 的 `samples`、`frames` 和 `vertices`，移动后应有至少两个点、四个顶点。
- 定位器轨迹可检查 `neige-effects.world.demo-blade` 的 `locator`、`samples`、`frames`、`vertices` 和实绘末端的 `x/y/z`。原地旋转应连续绘制，静止并等待八刻后应只剩一个点、零个顶点。隐藏 `ring` 或停止后条目应消失。
- 震波在半径 1 至 8 格的圆形范围内向下搜索最多 16 格。只提交已加载且具有完整碰撞体的普通地表模型，跳过方块实体、含水块和被遮挡表面。由内向外按距离传播，各方块沿抛物线返回。方块发生替换或区块卸载后停止提交对应模型。检查 `blocks`、`lifted-blocks` 和 `submitted`，同时核对服务端方块没变。
- GIF 复用异步媒体解码、原生帧延迟和动态纹理。支持宽高、偏移、朝向和按原帧时长循环。关闭循环时停在末帧直到超时或停止。最多 600 帧，单个世界 GIF 的画布宽 × 高 × 帧数不得超过 16,777,216 像素。检查 `media-status` 为 `ready`，`sprite-frame` 变化且 `vertices` 为 4。
- 同时播放 `demo-flare` 与 `demo-fixed-flare`，观察 `neige-effects.world.<预设名>`。`facing` 是朝向模式。`normal-x/y/z` 和 `right-x/y/z` 分别是完成绘制的平面正面和右边方向。转动镜头并确认两个实例的 `frames` 都继续增长。默认动图的方向应随镜头改变，固定示例的正面应保持约 `(-0.483, -0.259, 0.837)`，右侧方向的 Y 分量应保持约 `0.330`。首次绘制前没有方向向量。之后显示的是上次绘制结果。资源刷新或移出可见范围后，须同时检查 `media-status` 和 `frames` 的增量才能确认已恢复绘制。
- 三类预设默认持续 60 刻，可见距离最多 128 格。缺少资源、目标或可用地表时不会创建空白特效，异步解码失败的实例会回收。检查 `neige-effects.error` 和实例是否已从 `world` 移除。另测重复播放、手动停止、资源重载和切服。

## 显示边界

本项目以 `facing` 分开固定世界角度与跟随镜头两种模式，省略时保留已有的跟随行为。

这里使用本项目的预设、Action 与资源包。轨迹可以采样实体位置或实体模型定位器，不会自动推断原版手持物品的刀尖。震波只绘制地表模型副本，无地形破坏、凹坑和碎屑模拟。GIF 仅加载资源包内文件，暂不支持跟随单独旋转轴、图片 URL 或自定义脚本逐帧变换。
