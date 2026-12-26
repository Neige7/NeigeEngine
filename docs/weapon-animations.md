# 按手持物切换武器动作

在 `weapon-animations/` 下新建 YAML 文件，为使用[生物模型](living-models.md)的玩家或生物指定挥动和使用动作。每个顶层标识是一条规则，可以跨文件添加。规则只改变观察者看到的动作。攻击伤害、连击窗口和 NeigeItems Action 仍由服务端处理，见[特殊武器和连续动作](weapons.md)。

## 试用

把 [example.yml](../server-plugin/src/main/resources/weapon-animations/example.yml) 的 `practice.enabled` 改为 `true`，重载配置并给自己执行 `entity-model: set guardian`。切到第三人称，挥动改名为“练习斧”的斧头会播放 `slash`。举起改名为“练习盾”的盾牌时播放 `pulse`，放下后恢复自动动作。使用 `entity-model: restore` 还原外观。

## 规则

| 字段 | 含义 |
| --- | --- |
| `enabled` | 默认开启，随包示例已关闭 |
| `priority` | 整数，默认 0。数值越大越先尝试，同值按文件路径和文件内声明顺序选择 |
| `model` | 引用 `models/` 中的模型预设。手动设置与自动匹配到该模型时都适用 |
| `bone` | 只适用于 `attack` 和 `use`。省略时这两项控制主动作，要求模型定义 `state-clips`。填骨骼名时须已为它配置 [`animation-layers`](living-models.md#分层控制) |
| `hand` | 默认 `any`。`main-hand` 或 `off-hand` 仅匹配实际挥动或使用的那只手，支持简写 `main` 和 `off` |
| `item-condition`、`rule` | 至少写一项。前者写完整[物品条件](item-matching-audit.md#配置入口)，后者引用 `item-conditions/` 的标识。两者同时填写时按表达式计算，用 `this` 引用内联条件 |
| `attack`、`use` | 重定向已有动作。前者对应挥动，后者对应持续使用物品，例如拉弓或举盾。挥动期间优先检查 `attack` |
| `strike`、`charge`、`release` | 独立的挥击、蓄力和松弦动作。包含这些字段的规则不能指定 `bone`。每条规则从这三项和 `attack`、`use` 中至少选择一项 |

例如，在 `guardian` 模型中加入[圆环自动层](living-models.md#分层控制)，再把下列规则保存到 `weapon-animations/rare.yml`。同材质的铁剑只有在自定义数据中带有 `rare-tag` 要求的稀有标记时，副手挥动才会切换圆环动作。主动作仍由自己的规则选择。

```yaml
# 可自定义的规则标识。
rare.sword:
  # 比默认优先级更早尝试。
  priority: 20
  # 指向晶体守卫模型。
  model: guardian
  # 只改变已配置自动层的圆环。
  bone: ring
  # 仅在实际挥动副手时生效。
  hand: off-hand
  # 内联条件限定铁剑。
  item-condition:
    # 使用 Bukkit 的大写材质名。
    material: IRON_SWORD
  # 同时满足内联条件和示例中的稀有标记。
  rule: "this && rare-tag"
  # 只重定向挥动，使用物品时仍尝试其他规则。
  attack: spin
```

## 独立武器阶段

`strike`、`charge` 和 `release` 配置独立的一次性武器动作，不占用主动作或骨骼分层。剑的 `strike` 在本机观察到挥动时触发，蓄力和松弦由服务端确认后发给本人及跟踪者。

独立动作应为 0.05 至 3600 秒的非循环片段。蓄力保持末帧，直到松弦、取消或达到 72,000 刻上限。只写 `release` 时也会在蓄力开始时记录物品匹配结果，以便投出后仍能选中该动作。若观察端看到的角色持物与蓄力消息不符，客户端会忽略本次蓄力，松弦时可按当时的物品重新匹配。

```yaml
# 将模型、动作和轨迹 ID 换成自己资源中的名称。
ranger.sword:
  # 角色模型预设。
  model: ranger
  # 仅主手。
  hand: main-hand
  # 检查挥动的物品。
  item-condition:
    # 仅匹配钻石剑。
    material: DIAMOND_SWORD
  # 挥击片段。
  strike: ranger_strike
  # 带有定位器的轨迹预设。
  strike-trail: ranger_blade_trail

# 主手射箭。
ranger.bow:
  # 角色模型预设。
  model: ranger
  # 仅主手。
  hand: main-hand
  # 检查蓄力的物品。
  item-condition:
    # 仅匹配弓。
    material: BOW
  # 蓄力片段。
  charge: ranger_charge
  # 确认射出后的片段。
  release: ranger_release
  # 直接跟踪投射物的轨迹，不填定位器。
  projectile-trail: ranger_arrow_trail
```

`strike` 可带 `strike-trail`，该轨迹必须引用配置了 `locator` 的轨迹预设并协商定位器轨迹能力。松弦动作可带 `projectile-trail`，轨迹跟随服务端确认的投射物 UUID，客户端须能读取该轨迹预设。动作中的粒子和声音事件按动作时间只触发一次。

换物品、切换手别、取消射击、卸载模型或离开世界时清除蓄力状态及子特效。服务端只同步视觉动作，不替代原版射击、投射物或伤害结算。旧客户端忽略此附加能力，既有 `attack`、`use`、`weapon-clips` 和 `state-clips` 继续工作。

## 覆盖与回退

每个游戏刻按当前手里的物品判断一次，候选规则与各层共用本次读取的物品组件。主动作和每个骨骼分支各自选择第一条匹配且有可用动作的规则。自定义数据须已同步到观察者的客户端，私有服务端数据无法参与客户端判断。

- `animate` 指定动作时接管主动作，`layer` 或 `layer-set` 接管指定骨骼。手动层被清除或到期后恢复自动选择。
- 挥动结束、停止使用、换物或受伤时重新判断。受伤期间跳过武器规则和旧 `weapon-clips`，沿用模型的自动状态。持续使用期间发生挥动，挥动结束后可重新命中 `use`。
- 空手、不满足物品条件、未配置当前动作或资源中缺少指定片段时继续尝试后续规则。都未命中时先查同一层的旧 `weapon-clips`，再使用 `state-clips`。动作切换沿用对应层的过渡和速度设置。
- 启用的条目引用了未知模型、自动层或命名条件，或者使用了无效字段时，服务端拒绝整批重载并沿用旧配置。动作名对应的资源由客户端在选择时检查。

客户端需要同时具备武器动作、实体模型、物品规则和物品组件能力。缺少动画分层能力时只接收主动作规则。旧客户端继续按模型中的 `weapon-clips` 与 `state-clips` 工作。

查看 `neige-effects.world` 对应实体的 `weapon-rule`、`weapon-layers`、`weapon-hand` 和 `weapon-action`，并与实际 `clip`、`layers` 核对。仅有骨骼层命中时 `weapon-rule` 为空，仍可看到命中的手和动作。
