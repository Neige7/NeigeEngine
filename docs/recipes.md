# 配置实例

以下例子按要实现的效果组合现有功能。路径相对于 `plugins/NeigeEngine/`。请先在测试服保留原文件，检查引用的 ID 和权限，完成一组后执行一次 `/neigeengine reload`。默认示例只在对应目录首次创建时补齐，旧服可以按链接查看随包原文。

## 进城时出现一条路线

适合从城门走到传送点。先确认 [`navigations/example.yml`](../server-plugin/src/main/resources/navigations/example.yml) 中存在 `guide`。选择一片 Y=64 的平地，起点在 X=0 附近，传送点在 X=12。服务端给刚进门的玩家下发一个目标，客户端依据自己已收到的区块计算路线。

保存为 `regions/arrival.yml`，按实际世界名、地面高度和终点改坐标。

```yaml
# 覆盖从城门到目的地的一段道路。
arrival-road:
  # Bukkit 的世界名。
  world: world
  # 方块坐标的长方体区域。
  type: aabb
  # 包含在区域中的第一个角。
  point-a:
    # 西侧边界。
    x: 0
    # 最低脚部高度。
    y: 63
    # 北侧边界。
    z: -3
  # 对角。
  point-b:
    # 东侧覆盖终点。
    x: 14
    # 最高脚部高度。
    y: 67
    # 南侧边界。
    z: 3
  # 进入时只给当前玩家开一条路线。
  enter-actions:
    # 使用同时带箭头与亮线的样式，距终点 1 格时结束。
    - "navigate-style: guide 12.5 64 0.5 1"
  # 中途离开时结束当前导航。
  leave-actions: "navigate: stop"
```

从 X=-1 走到 X=0。看到方向条但没有亮线时，检查终点脚下支撑、头顶空间和中途危险地面。再向西退出一次，确认旧路线消失。若城门与其他[区域](regions.md)重叠，先核对优先级。每个玩家同时只有一个导航目标，其他任务接管导航后不要在旧任务中无条件停止它。样式、距离和改道限制见[玩家导航](navigation.md)。

![从西侧进入后出现的地线、箭头和 12 米距离](./images/forge-gate.png)

**Forge 1.20.1 实测**　在测试世界中将区域和终点的 Z 坐标一起增加 72 格。测试角色从 X=−0.5 传送到 X=0.5，触发进区动作，显示距离 12 米。返回西侧后，导航停止。

## 给一批任务道具换提示框

1. 先照[通行证提示框](tooltips.md)创建 `gui/pass-tip.yml`。下例单独使用，不要同时保留先前较宽泛的提示规则。
2. 在 `item-conditions/travel.yml` 放一条命名条件，让不同材质共享名称约定。
3. 在 `tooltips/travel.yml` 写业务规则，只对带描述的证件使用自定义 GUI。

```yaml
# item-conditions/travel.yml 中的共用筛选。
travel.pass:
  # 不要求显示名颜色一致。
  ignore-color: true
  # 从名称前缀筛选。
  name: "starts: 通行证"
```

```yaml
# tooltips/travel.yml 中的提示条目。
show-town-pass:
  # 引用已经安装的提示界面。
  gui: pass-tip
  # 仅供这条规则使用。
  item-condition:
    # 只看描述正文。
    ignore-color: true
    # 至少一行含城镇名。
    lore: "contains: 雪城"
  # 同时满足本地筛选和上面的名称约定。
  rule: "this && travel.pass"
```

拿两种不同材质、名称和描述都满足条件的道具，再拿一件同名但没有描述的物品。前两件显示新提示，最后一件应落到其余规则或原版提示。要让同一组道具拥有[物品模型](item-models.md)，在模型条目复用 `travel.pass`。不要根据显示名判断证件真伪。

![通行证物品的自定义提示框，显示名称与持有数量](./images/forge-tooltip.png)

**Forge 1.20.1 实测**　图中是金色加粗的「通行证 · 旅人」。把纸换成书仍显示同一个 160 × 46 的提示框。去掉含「雪城」的描述后，再悬停同名的纸就不再命中这条规则。

## 把首领和普通小怪区分开

1. 先从[血条原文](../server-plugin/src/main/resources/health-bars/example.yml)保留 `mob` 和 `layered`。找一只名称为「百管首领」的怪物并在可见范围内观察。
2. 对一只实际生命上限 200 的生物，确认满血 x100、181 点时 x91。若想一管固定十点，把 `bars` 换成 `health-per-bar: 10`，不要让两个字段共存。
3. 需要在半血时换模型，按[生物外观示例](living-models.md)添加 `health: "<: 100"` 并核对目标类型。用正好 100、低于 100 和治疗到 100 三次验证。上限不同的怪物请分别设计阈值。

## 做一个带工具限制的水晶矿

先在空地用[庭院石](custom-blocks.md)验证物品放置确实登记。然后检查 [`crystal-ore`](../server-plugin/src/main/resources/custom-blocks/example.yml) 所引用的 `stone-custom`、`rare-tag` 和 `crystal`，开启该条。它要求放置、采集条件和钻石镐的自定义数据。普通钻石镐可能被拒绝。先用不合格工具验证拒绝，再用满足条件的工具完整开采，观察裂纹、掉落、耐久及模型撤销。关闭这条规则前先读[停用与恢复](custom-blocks.md#停用与恢复)。

## 只在本机预览一段演出

先按[按键示例](effects.md#三步看到效果)启用 K。分别测试短按、持续按住、切到聊天框三种情况。再给 V 加[声音和贴图](world-media.md)。最后用[录制与回放](camera.md)确定机位，按[导出草稿](camera-drafts.md)保存。同步给其他玩家前先移除开发目录里的贴图，从另一份客户端检查[资源下发](resources.md)。
