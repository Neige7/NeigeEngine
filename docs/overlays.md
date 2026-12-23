# HUD 与世界 GUI

NeigeEngine 的 Overlay 是不打开 `Screen` 的客户端 GUI 会话，适合 HUD、怪物血条、伤害数字、目标名称和世界提示。

同一服务器内换世界时，`hud` 继续显示，`world` 随旧世界关闭，包括持续时间为 0 的投影。服务端只为存在世界投影的玩家每刻检查一次所在世界，兼容 Folia 异步传送。世界变化时会按旧投影的会话标识关闭，调用关闭动作时原因为 `world-change`。新世界可复用相同投影 ID。复测步骤见[同服换世界](effects.md#同服换世界)。

## 服务端调用

附属可先考虑[玩家 API](server-api.md) 的 `showHud` 和 `showWorldGui`。需要精细控制投影参数时，在引擎启用后通过 `NeigeEnginePlugin.getInstance().guiManager()` 取得 `GuiManager`。示例中的 `player` 是观察者，`entity` 是同一世界内的目标生物。在玩家所属线程操作，Folia 需确认此线程同时拥有目标生物。

```java
var origin = entity.getLocation();
guiManager.openOverlay(
    player,
    "overlay-test",       // GUI 定义 ID
    "world",              // hud 或 world
    "mob-health-123",     // 玩家范围内唯一的 Overlay ID
    entity.getEntityId(),
    origin.getX(), origin.getY(), origin.getZ(),
    0.0D, entity.getHeight() + 0.4D, 0.0D,
    0L                     // 0 表示不按时间自动过期
);
```

`hud` 使用 `overlay.x` / `overlay.y` 作为 GUI 坐标。`world` 优先使用 `overlay.entity-id`，没有实体绑定时使用 `world-x/y/z`。客户端每帧把世界坐标投影到屏幕；目标在视野外、背后或尚未加载时该实例暂不绘制。

如需在固定坐标显示导航点，先取得目标位置的 `x`、`y`、`z`。这里继续使用 `overlay-test` 模板，另起实例 ID。

```java
guiManager.openOverlay(
    player, "overlay-test", "world", "spawn-point", -1,
    x, y, z, 0.0D, 0.0D, 0.0D, 0L,
    true,       // distanceScale：是否按相机距离缩放
    1.0D,       // scaleReferenceDistance：该距离对应原始尺寸
    5.0D,       // scaleMinDistance：缩小下限按该距离计算，超过该距离不再继续缩小
    true        // throughWorld：是否穿透方块和实体显示
);
```

- `distance-scale` 默认关闭，打开后尺寸按 `scaleReferenceDistance / distance` 缩小，并且不会小于 `scaleReferenceDistance / scaleMinDistance`。例如参考距离为 1、缩小下限距离为 5 时，最小尺寸为原尺寸的 1/5。
- `through-world` 打开时世界投影层会忽略方块和实体遮挡，适合远距离导航点；它仍位于所有 GUI/HUD 层之前，因此会被 GUI 和 HUD 覆盖。为保持旧 API 行为，旧调用和缺少该字段的消息默认开启穿透。
- `through-world` 关闭时，客户端会对相机到目标执行方块视觉射线和可拾取实体包围盒检查，被遮挡的投影不会绘制。
- 世界 GUI 支持 `binding: location|entity`。`location` 使用固定 `world-x/y/z`，`entity` 使用 `entity-id` 跟随实体；绑定实体时实体移动会自动带动投影。
- `offset-mode: absolute` 将 `offset-x/y/z` 解释为世界坐标偏移；`offset-mode: relative` 将三个值解释为相对实体/观察者的左、上、前偏移。
- `orientation: face-player` 会让 GUI 始终朝向当前玩家；`orientation: fixed` 使用 `fixed-yaw` 和 `fixed-pitch` 的固定方向。缺省为面向玩家，旧 API 的固定位置和默认渲染行为仍可用。
- 世界投影层通过 NeoForge 的 `registerBelowAll` 注册，HUD 投影层通过 `registerAboveAll` 注册；这保证世界投影可以覆盖在三维世界之上，同时不会覆盖原生 HUD、引擎 HUD 或打开的 GUI。

## 配置示例

```yaml
# 定义 ID。
id: mob-health
# 默认宽度。
width: 120
# 默认高度。
height: 24
# 初始变量。
variables:
  # 当前生命值。
  health: "100"
  # 最大生命值。
  max-health: "100"
components:
  # 血条背景。
  background:
    # 颜色组件。
    type: color
    # X 坐标。
    x: 0
    # Y 坐标。
    y: 12
    # 宽度。
    width: 120
    # 高度。
    height: 6
    # 背景颜色。
    color: -16777216
  # 当前血量。
  health:
    # 颜色组件。
    type: color
    # X 坐标。
    x: 0
    # Y 坐标。
    y: 12
    # 按变量计算宽度。
    width: "js: 120 * Number(variables.health) / Number(variables['max-health'])"
    # 高度。
    height: 6
    # 血条颜色。
    color: -16711936
```

服务端修改血量时调用 `setOverlayVariable(player, overlayId, "health", value)`。这只发送变量更新，客户端保持进程和 Overlay 实例不变。

## 协议

Overlay 复用 `neigeengine:main` payload：

| kind | 作用 |
| --- | --- |
| `hud-open` | 创建或替换一个 HUD Overlay |
| `world-open` | 创建或替换一个世界 GUI Overlay |
| `overlay-update` | 更新指定 Overlay 的变量 |
| `overlay-close` | 关闭指定 Overlay |

`guiId` 是 Overlay 实例 ID，不是必须与 YAML 定义 ID 相同；二进制 NBT 数据中的组件仍由 YAML 定义生成。

客户端 `/state` 的 `neige-overlays` 会返回每个实例的 `renderable`、`projection`、`distance`、`scale`、`through-world`、`occluded` 和 `layer` 状态。世界 Overlay 只有在投影计算完成、目标位于当前视野内且未被遮挡时才会变为可渲染；这些字段也可用于自动化测试，不需要读取屏幕像素。

## HUD 锚点、图层和圆环 {#ui-hud}

26.3 和 1.20.1 的 HUD 都能使用[纹理与动效](gui-schema.md#ui-stage)及[文字样式](resource-fonts.md#ui-text)。下面的示例将半圈进度固定在左上角。

```yaml
# 设计宽度。
width: 56
# 设计高度。
height: 52
# 可由服务端更新的变量。
variables:
  # 在左上角定位。
  ne-hud-anchor: top-left
  # 按参考分辨率等比缩放。
  ne-hud-scale: fit-960x540
  # 向右偏移八个设计单位。
  ne-hud-offset-x: "8"
  # 向下偏移六个设计单位。
  ne-hud-offset-y: "6"
  # 初始进度。
  ratio: "0.5"
# HUD 内容。
components:
  # 从顶部沿顺时针方向绘制进度。
  arc:
    # 使用纹理组件绘制圆环。
    type: texture
    # 相对 HUD 左边缘的位置。
    x: 8
    # 相对 HUD 顶部的位置。
    y: 6
    # 圆环宽度。
    width: 40
    # 圆环高度。
    height: 40
    # 颜色为青色，变量为 ratio。
    path: "ring:cyan:var:ratio"
```

- 设置 `ne-hud-anchor` 或 `ne-hud-scale` 会启用锚点定位。水平位置支持 `left`、`center`、`right`，垂直位置用 `top-` 或 `bottom-` 前缀指定，例如 `bottom-center`。无前缀时垂直居中。偏移随缩放变化，负值向左或向上。`fit` 等于 `fit-960x540`，也可写 `fit-宽x高`。纯数字倍率相对游戏当前 GUI 缩放。
- `ne-hud-hide` 用逗号分隔需要隐藏的原版图层，如 `"health,armor,food,air,exp,hotbar,boss,crosshair"`。还可用 `player_health`、`armor_level`、`food_level`、`air_level`、`experience_bar`、`experience`、`boss_event_progress`。多个 HUD 的隐藏请求会合并。只有最后一个请求关闭或撤销后才恢复该层，断开连接时清空请求。
- `ring:<样式>:<进度>` 支持 `norm`、`cyan`、`warn`、`dim`。进度可以是 0～1 的数值、`var:变量名` 或 `motion:通道名`。`sections.ui-texture` 中同 ID 的 `alpha` 会同时调整底环和进度的透明度。

## 设计边界

- Overlay 不抢夺 Screen 焦点，不阻塞玩家移动和原版界面。
- 组件仍通过 `GuiComponent` 基类和 `GuiComponentContext` 渲染，普通 GUI、HUD、世界 GUI 共用组件实现。
- Overlay 的客户端 Action 只能修改当前 Overlay 的本地变量、可见性、选中状态和测试事件；服务器状态变更仍需走服务端动作。
- 世界 GUI 的空间定位是二维屏幕投影，不是三维实体模型渲染；实体模型和复杂粒子属于后续模块。
