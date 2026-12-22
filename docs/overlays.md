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

## 1.20.1 客户端 HUD 缩放、图层隐藏与圆环

1.20.1 客户端上的 `hud` Overlay 共享 `sections.ui-motion`、`sections.ui-texture` 和 `sections.ui-text` 能力（见[组件参考](gui-schema.md)与[资源字体](resource-fonts.md)），并额外支持以下声明式变量与语法：

- **物理像素锚点缩放**：配置 `ne-hud-anchor`（`bottom-center`、`bottom-left`、`bottom-right`、`top-center`、`top-right`、`center`、`left`、`right` 等）、`ne-hud-scale`（如 `fit-960x540`、`fit-<W>x<H>` 或浮点倍率）及 `ne-hud-offset-x` / `ne-hud-offset-y`，使 HUD 在不同分辨率与 `guiScale` 下保持一致的视觉占比。
- **隐藏原版 HUD 图层**：设置逗号分隔的 `ne-hud-hide` 变量，可选值包括 `player_health`（`health`）、`armor_level`（`armor`）、`food_level`（`food`）、`air_level`（`air`）、`experience_bar`（`exp` / `experience`）、`hotbar`、`boss_event_progress`（`boss`）和 `crosshair`。Overlay 关闭或断开连接时自动恢复原版图层。
- **程序化圆环**：在 `texture` 组件中将 `path` 设为 `ring:<style>:<ratio>`（`<style>` 支持 `norm`、`cyan`、`warn`、`dim`；`<ratio>` 支持数值、`var:<key>` 或 `motion:<channel>`），客户端会直接绘制顺时针进度圆环，并叠加 `ui-texture` 的透明度。

## 设计边界

- Overlay 不抢夺 Screen 焦点，不阻塞玩家移动和原版界面。
- 组件仍通过 `GuiComponent` 基类和 `GuiComponentContext` 渲染，普通 GUI、HUD、世界 GUI 共用组件实现。
- Overlay 的客户端 Action 只能修改当前 Overlay 的本地变量、可见性、选中状态和测试事件；服务器状态变更仍需走服务端动作。
- 世界 GUI 的空间定位是二维屏幕投影，不是三维实体模型渲染；实体模型和复杂粒子属于后续模块。
