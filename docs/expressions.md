# 求值器、条件和节点

从要写的字段开始选语法。同样的文字写在 `condition`、`text` 和 `actions` 下，读取它的代码不同。

| 需要做什么 | 选用 | 一个最小值 |
| --- | --- | --- |
| 在点击时做一件事 | [Action](action-reference.md) | `"client-set-variable: tab home"` |
| 得到标签、位置或颜色的当前值 | Evaluator | `text: "第 <page> 页"` |
| 在文本中插入值 | Node | `<gui::input_subject>` |
| 允许玩家执行操作 | 服务端 NeigeItems Condition | `condition: "perm('town.enter')"` |
| 检查当前物品或生物 | [物品](item-matching-audit.md)或[实体条件](entity-rules.md) | `rule: "this && diamond"`，另写本条的 `item-condition` |

## 先做一个动态标签

在[第一个菜单](first-menu.md)中，保留 `message` 的 `text` 和按钮动作，把 `message.color` 的单个数值换成下面的映射。初始文字是白色，点过后变成浅绿色。`condition` 直接填写布尔脚本，`then` 和 `else` 分别返回颜色数值。这个判断只控制本地显示。

```yaml
# 写在 label 的 color 字段中。
color:
  # 按条件选择一个颜色。
  type: condition
  # 读当前界面中 hint 的值。
  condition: "variables.hint == '已在本地点击'"
  # 点过后的浅绿色。
  then: -7405729
  # 初始白色。
  else: -1
```

初次编写时把两条分支分别换成常量测试。若文字会变而颜色不变，检查组件的刷新策略、字段类型和执行端。`color` 必须返回能转换为整数的值。一般的业务权限必须另在服务端验证。

## 客户端如何取得一个值

- 固定数字、布尔和可直接转换的常量在编译时处理。带节点的字符串在求值时展开。`raw: <page>` 可以把尖括号当普通文字。
- `js: 表达式` 使用受限 Nashorn。字段要求数字时应返回数字，要求逻辑值时返回布尔。写在条件字段中的脚本省略 `js: ` 前缀。可用绑定随调用场景变化，参见[脚本上下文](actions-and-scripting.md)。
- **单值字段收到列表**时，按顺序取第一个非空返回值。数值 0、布尔 false 及空字符串也能作为值。**列表字段**如贴图序列的 `frames` 则逐项求值。
- 模板里的 `<prop::caption>` 由服务端展开，必须独占字段。客户端变量 `<caption>` 在实例运行时读取。需要拼接字符串时使用后者。

### 结构化求值器

| `type` | 输入与输出 |
| --- | --- |
| `condition` | 按 `condition` 的布尔结果选 `then` 或 `else` |
| `key` | 将 `key` 算成字符串，在 `evaluators` 映射中精确取值。未命中使用 `default-evaluator` |
| `contains` | 判断 `key` 是否属于 `elements` 列表，返回 `contains-evaluator` 或 `default-evaluator` |
| `int-tree`、`double-tree` | 读取数值 `value`，按 `action-type` 在 `evaluators` 中查一个阈值，未命中走 `default-evaluator` |
| `weight` | 从 `evaluators` 列表按正权重抽一个，每项填写 `weight` 和 `evaluator` |
| `condition-weight` | 每项再写 `condition`。只在本次满足条件且权重大于 0 的项中选择 |

树的键是阈值。默认 `LOWER` 选严格小于输入的最大键，`FLOOR` 允许相等。`HIGHER` 选严格大于输入的最小键，`CEILING` 允许相等。以 0、10、20 为键，输入 10 时依次得到 0、10、20、10。下面是存有 `points` 变量的标签片段。每次重绘都会重新求值的字段避免直接用随机权重，若只想抽取一次，可在打开时将结果写入变量。

```yaml
# label 的文字，积分不足 0 时走默认分支。
text:
  # 积分使用整数。
  type: int-tree
  # 读取变量。数值树求值器使用 value，数值树动作使用 key。
  value: "<points>"
  # 含下界。
  action-type: FLOOR
  # 各档最低积分。
  evaluators:
    # 0 至 9。
    "0": 旅人
    # 10 至 19。
    "10": 向导
    # 20 以上。
    "20": 领队
  # 无可用档位时显示。
  default-evaluator: 未评级
```

把第二段作为另一个 `label` 的文字配置，并在 `variables` 下加入 `points: "10"`。下图把这个标签放在面板内的 X=175、Y=26。按下确认后，左边的文字变绿，右边按积分显示档位。

![点击确认后的绿色反馈与积分档位](./images/forge-int-tree.png)

**Forge 1.20.1 实测**　积分 9 显示「旅人」，10 和 19 显示「向导」，20 显示「领队」，−1 使用「未评级」。左下角的绿色聊天消息来自服务端动作。

## 节点的作用域

`<key>` 用于私有节点或变量，`<var::key>` 明确取变量。`<节点::参数_参数>` 使用下划线分隔，字面下划线用 `\_` 转义。YAML 需要保留反斜杠时优先单引号。嵌套节点从内向外解析。`${key}` 在这里保留为普通文字。

| 来源 | 实际用途 |
| --- | --- |
| `gui`、`component`、`original-screen` | 读取[界面组件](gui-schema.md)、[输入框](gui-inputs.md)和[原版窗口](native-gui.md)。`screen`、`gui-info` 是 `gui` 的别名，`original`、`vanilla-screen` 指原版窗口，`gui-component` 指组件 |
| `player` | 本地玩家只读信息，别名 `player-info`、`client-player`。开服前或切服中不保证始终有玩家对象 |
| `amount`、`damage`、`item_id`、`type`、`lore_size`、`whole_lore` | 读取当前组件所提供的属性。组件没有该字段时没有对应值 |
| `input`、`output` | 当前 [post](gui-inputs.md#提交所选字段) 的输入和回调数据 |
| `number`、`calculation`、`calc`、`fastcalc`、`chance`、`gaussian`、`weight` | 数值、运算、概率及带权选取 |
| `string`、`strings`、`string-list`、`repeat`、`join`、`regex`、`gradient`、`format` | 字符串、组合、格式与颜色 |
| `default`、`when`、`inherit`、`js`、`var` | 兜底、条件、继承、受限脚本和变量读取。私有定义写在 GUI 的 `sections`，优先参考[内置 GUI](../server-plugin/src/main/resources/gui/agent-test.yml) |

客户端的 `check`、`data`、`lore`、`name`、`nbt`、`papi` 保留了名称，解析时会报告 `client-node-unsupported`。需要后端数据时，先在服务端求值，再将玩家有权看见的结果用[变量同步](gui-sync.md)或 post 回包给客户端。不要让玩家直接指定任意 PAPI 表达式交给服务器执行。

## 同一个计算放在哪一端

按需启用 [`server-nodes`](variables.md)、[`client-nodes`](client-nodes.md) 或 [`papi`](../server-plugin/src/main/resources/papi/example.yml) 中的 `necalc`。各有独立配置，启用一份不会复制到另外两处。节点 `<necalc::double_3>` 和 PAPI `%necalc_d_3%` 的预期都是 6。再传一个超出范围的数字，检查各自的失败分支。不要通过显示结果推断另一端已执行。

服主的资格判断由服务端执行。`condition` 必须是非空脚本字符串，返回布尔值。按键、区域、定时器和自定义方块调用频率不同，避免在条件里查询数据库或产生副作用。作用域与重验时机见[玩家条件](server-configuration.md#玩家条件)、[动态授权](dynamic-access.md)和[定时器](regions.md)。
