# 自定义物品提示框

用一条规则挑选物品，用一个 GUI 决定提示框长什么样。规则 ID 可以按业务命名。先看[内置提示规则](../server-plugin/src/main/resources/tooltips/example.yml)和[对应的提示界面](../server-plugin/src/main/resources/gui/item-tooltip.yml)。全新安装时钻石和绿宝石共享 `diamond` 规则。

## 给带名称的道具加提示

新建 `tooltips/quest.yml`。以下条目可以匹配不同材质的道具。若已启用默认宝石规则，用重命名的木棍测试能避开它。

```yaml
# 业务 ID，同目录树内不重复。
quest-pass:
  # 复用下方的 GUI。
  gui: pass-tip
  # 直接在本条内定义筛选。
  item-condition:
    # 颜色、加粗或删除线不参与比较。
    ignore-color: true
    # 只选中名称含这段文本的道具。
    name: "contains: 通行证"
```

在 `gui/pass-tip.yml` 创建界面。这里使用两个版本都能显示的基础标签。

```yaml
# 供规则的 gui 字段引用。
id: pass-tip
# 清空默认标题，避免界面 ID 和第一行名称重叠。
title: ""
# 提示框宽度。
width: 160
# 提示框高度。
height: 46
# 不透明的底板。
background-color: -15392729
# 只展示信息。
components:
  # 第一行显示真实名称。
  name:
    # 文本标签。
    type: label
    # 左边距。
    x: 8
    # 上边距。
    y: 9
    # 客户端注入物品名称。
    text: "<tooltip-name>"
    # 黄色。
    color: -256
  # 第二行显示一组中有几件。
  amount:
    # 文本标签。
    type: label
    # 对齐第一行。
    x: 8
    # 第二行纵坐标。
    y: 26
    # 客户端注入数量。
    text: "副本入口 · 持有 <tooltip-count> 张"
    # 白色。
    color: -1
```

这里的 `pass-tip` 是 GUI 定义的 ID。服务端发给客户端时，运行中的界面 ID 为 `tooltip:quest-pass`，后半段来自命中的规则。省略 `title` 会显示原 GUI 定义的 ID。如果要把第一行留给物品名称，像上例一样将标题设为空字符串。

重载后在背包悬停“通行证”和一件普通木棍。前者显示两行，后者不应命中本规则。再把鼠标移到右下角，检查提示框是否仍在可见区域。

## 多个条件和冲突

| 需要 | 写法 |
| --- | --- |
| 一次性判断 | 仅写完整 `item-condition` 映射 |
| 多个目录共用 | 在 `item-conditions/` 定义命名条件，用 `rule: diamond` 等表达式引用 |
| 本条加公共约束 | 同时写 `item-condition` 与 `rule: "this && rare-tag && !stone-custom"`。表达式中的 `this` 指本条内联判断 |

两个入口至少有一个。内联条件和规则并用时，把内联判断明确写入表达式。按相对路径和文件内顺序用**首个命中**的条目。命名靠前的通用规则会挡住后面的特殊规则。调整时用一件能同时命中两条的物品检查。新配置直接从条目 ID 开始，不套 `mappings`，也无需用原版物品 ID 作键。完整语法见[物品匹配](item-matching-audit.md)。

## 显示时能读取什么

- 两端基础变量为 `<tooltip-item>`、`<tooltip-name>`、`<tooltip-count>`，分别是注册 ID、显示名、数量。
- 还可以使用 `tooltip-x`、`tooltip-y`、`tooltip-width`、`tooltip-height`、`screen-width`、`screen-height`。兼容别名 `tipX`、`tipY`、`tipW`、`tipH`。组件坐标以调整后的提示框左上角为原点。靠边时会尝试换到左侧或上方，并为屏幕边界留出空间。
- 悬浮展示没有普通窗口的服务端点击会话。操作物品或发奖励要回到[有会话的窗口](first-menu.md)或服务端玩法。名称匹配只负责展示，不能证明物品来源。

## 显示原物品图标

在提示框的 `components` 下加入下面的物品组件。把 `item` 直接写成 `"<tooltip-item>"`，客户端就会用当前悬停的物品绘图，保留药箭颜色、自定义模型数据和其他物品信息。

```yaml
# 显示悬停物品的图标。
icon:
  # 物品组件。
  type: item
  # 放在右边，给左侧文字留空间。
  x: 136
  # 距离顶边的像素数。
  y: 8
  # 图标宽度。
  width: 16
  # 图标高度。
  height: 16
  # 直接引用悬停物品。
  item: "<tooltip-item>"
  # 使用背包里的实际数量。
  count: "<tooltip-count>"
```

写成 `count: 2` 只改变图标上的数量，背包里的堆叠不变。写成 `item: minecraft:tipped_arrow` 会画普通药箭，即使悬停的是染色药箭。其他表达式求出的注册 ID 也走普通物品绘制。

保持鼠标不动，替换同一格的物品。名称或数量变化时，提示框会在下一次布局前更新求值缓存。只改颜色时，图标也会使用新物品。两个游戏版本都需要更新客户端 Mod。

Forge 1.20.1 的提示框绘制在背包物品和数量之上。检查层级时，给提示框设置不透明背景，再让它盖住相邻格的物品。底下的图标和数字应被完全遮住。

## 没有 Lore 的物品

在 26.3 上用支持物品节点的客户端测试。先确认 `field-map` 和 `map-tip` 未被占用。保留已有文件和规则，记录修改前的内容。规则按顺序匹配，先命中的规则可能接管测试物品。

在后端 `plugins/NeigeEngine/tooltips/map.yml` 的顶层添加以下规则。

```yaml
# 本目录树内唯一的规则 ID。
field-map:
  # 引用下方的界面。
  gui: map-tip
  # 在这条规则内筛选物品。
  item-condition:
    # 从物品的自定义数据根节点匹配。
    nbt:
      # 用反引号分层，要求 kind 等于 map。
      'item`ui`kind': 'equals: map'
```

在后端新建 `plugins/NeigeEngine/gui/map-tip.yml`。若该文件已用于其他界面，另选空闲文件名，保留下方的 `id`。

```yaml
# 与规则的 gui 字段一致。
id: map-tip
# 提示框宽度。
width: 170
# 标题和留白共 28，每个列表项增加 10。
height: '<calc::28+10*<nbt::item.ui.lines|size>>'
# 从自定义数据组件读取标题。
title: '<data::minecraft:custom_data.item.ui.title>'
# 使用不透明底色。
background-color: -15392729
# 提示框中的显示组件。
components:
  # 用一个标签展示整个列表。
  lines:
    # 使用文本标签。
    type: label
    # 距左边缘 8。
    x: 8
    # 在标题下方开始绘制。
    y: 18
    # 两侧各留 8。
    width: 154
    # 左对齐并启用多行布局。
    align: left
    # 单引号保留 \n，节点用换行符连接列表项。
    text: '<nbt:item.ui.lines|join=\n>'
```

### 重载与验证

保存两份配置后，执行 `/neigeengine reload`，确认返回 `NeigeEngine reloaded`。若提示配置错误，先检查后端日志。`/neigeengine resources reload` 只刷新资源，不会重读这两份定义。

在 26.3 的测试客户端以有权限的玩家执行以下命令。

```text
/give @s minecraft:paper[minecraft:custom_data={item:{ui:{kind:"map",title:"雪原",lines:["北门","North gate"],stats:[{label:"风速"}]}}}]
```

1. 在背包悬停这张纸，预期标题为“雪原”，下面分两行显示“北门”和“North gate”。提示框高度为 `28 + 10 × 2 = 48`。
2. 将命令中的 `lines` 改成 `[]`，重新生成一张纸。两张纸交替悬停，空列表应只显示标题，高度为 `28`，切回原物品应恢复两行。
3. 悬停没有自定义数据的普通纸。它不会命中 `field-map`，其他规则、物品 ID 或 `*` 映射仍可能接管提示。

### 节点用法与兼容范围

- `<nbt::item.ui.stats[0].label>` 读出“风速”。`<nbt:item.ui.note|暂无>` 在字段缺失时显示“暂无”。空字符串和空列表是已有值。`|size` 返回列表长度，`|join=, ` 用逗号和空格拼接。
- `<data:minecraft:custom_name>` 读组件的持久化值。点号或斜杠可分隔路径，完整组件 ID 优先。显式分隔可写 `` <data::minecraft:custom_data`item`ui`title> ``，此时点号属于键名。反斜杠转义下一字符，例如 `<nbt::item.ui.a\.b>`。
- 推荐双冒号。单冒号简写先查同名私有节点和变量。物品值只作文字输出，公式中仅使用本地计算的 `|size`。数据只在本次提示绘制中可读，普通 GUI、无效路径和未同步的字段使用缺省值，未指定时为空。
- 使用支持这些节点的客户端。旧版协议和物品匹配语法不变。1.20.1 仅能读取原始标签和[已有组件映射](compatibility-1201.md)，上面的物品命令用于 26.3。
- `<nbt::>` 和 `<data::>` 缺少路径时返回空串。屏幕和提示框中的 `<gui::width>` 只需属性名，无需附加参数。缺少属性名的 `<gui::>` 和缺少变量名的 `<gui::variable>` 按未解析节点保留原文。键盘动作会话没有 GUI，不能依赖这些无参查询。

### 撤销示例

从 `plugins/NeigeEngine/tooltips/map.yml` 移除本次添加的 `field-map`，再移除本次新建的界面文件（默认路径为 `plugins/NeigeEngine/gui/map-tip.yml`，另选文件名时以实际路径为准）。仅为示例新建的空规则文件也可移除。已有文件恢复原内容，保留其他规则。再次执行 `/neigeengine reload`，确认重载成功，两张测试纸都恢复到修改前的提示行为。
