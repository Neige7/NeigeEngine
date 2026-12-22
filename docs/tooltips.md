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
