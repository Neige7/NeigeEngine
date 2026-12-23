# 动作速查

这里列出引擎添加的服务端动作、客户端动作以及客户端的结构化写法。服务端仍可使用所装 NeigeItems 提供的动作。先看[上下文与脚本](actions-and-scripting.md)。同一个按键或按钮可以分设 `actions.server` 和 `actions.client`，但同一效果同时写在两层会重播。

## 字符串格式

`"动作名: 参数"` 中第一个英文冒号后有一个空格，整段在 YAML 中加引号。无参数可用 `"client-close: "`。下面的尖括号参数表示要换成自己的值，方括号表示可选。实际的节点写法另见[表达式](expressions.md)。

## 两端都能发起

场景类动作影响当前观察者。服务端调用时会校验玩家和协商能力，客户端调用时只能使用已下发的预设。绝对坐标属于当前世界。涉及其他观察者、他人实体或长期数据时使用[服务端 API](server-api.md)。

| 动作和参数 | 例子与效果 |
| --- | --- |
| `play-effect: <ID>` | `play-effect: focus`。从头播放同名的[预设](effects.md#预设与播放) |
| `play-effect-at: <ID> <x> <y> <z>` | `play-effect-at: impact 12.5 64 -8.5`。给支持位置的预设设置世界坐标 |
| `attach-effect: <ID> [UUID]` | `attach-effect: comet`。跟随自己或指定实体，参见[轨迹](trails.md) |
| `animate-model: <ID> [动作]` | `animate-model: crystal pulse`。不重置锚点和到期时间。省略动作恢复状态选择 |
| `stop-effect: <ID>` | `stop-effect: crystal`。星号批量停止，通常只停止自己创建的预设 |
| `entity-model: <操作>` | `entity-model: set guardian`。还有 `restore`、`hide`、`show`、`animate`、`layer`、`layer-set`、`layer-clear`。详见[骨骼与分层](living-models.md) |
| `costume: <部位> <外观或 restore>` | `costume: head crystal-gear`。改[穿戴外观](item-models.md)，不写玩家装备栏 |
| `costume: <部位:名称@层号> <外观或 restore> [颜色...]` | `costume: head:hat@2 hat ring=FF8844 @r=00FFFF`。使用[命名槽和局部染色](item-models.md#costume-layers)，用 `costume: head:hat@2 restore` 单独撤回 |
| `block-model: <模型或 restore> <x> <y> <z> [replace]` | `block-model: crystal 10 65 20 replace`。隐藏原版网格，仅改外观 |
| `block-animation: play <x> <y> <z> <动作>` | `block-animation: reset 10 65 20` 恢复[方块默认动作](item-models.md#方块坐标) |
| `camera: <操作>` | `camera: focus look-at 10.5 72 -31.5`。还可用 `record`、`mark`、`finish`、`edit`、`remove`、`play`、`stop`、`clear`。[录制与对焦](camera.md) |
| `navigate: <x> <y> <z> [半径]` | `navigate: ~8 ~ ~ 1`。相对位置以触发时为准，`navigate: stop` 提前结束 |
| `navigate-style: <样式> <x> <y> <z> [半径]` | `navigate-style: guide ~8 ~ ~ 1`。[导航预设](navigation.md) |
| `client-event: <操作>` | `client-event: emit quest 到达目标`。还可对订阅 ID 使用 `subscribe`、`unsubscribe`、`cancel`。[事件和信号](events.md) |
| `js: <表达式>` | 客户端和服务端各用自身绑定和执行权限。返回布尔 `false` 会停止客户端当前动作链 |
| `close` | 服务端关闭玩家的当前 GUI。客户端是 `client-close` 的别名，发起本地关闭 |

## 服务端回执与外部插件

| 写法 | 作用 |
| --- | --- |
| `gui-record: button-click` | 记录当前玩家的动作标记，便于本机联调 |
| `set-output: title 欢迎回来` | 在当前 post 处理器中写入字符串。键和值用第一个空格分开 |
| `set-output-int: count 2`、`set-output-long: id 42`、`set-output-double: ratio 0.5` | 写入对应数字。转换失败会保留字符串，消费时仍需校验类型 |
| `npc-model: citizens 42 set guardian` | 对指定 NPC 应用模型。`npc-model: citizens 42 restore` 恢复显示 |
| `npc-model: mythicmobs <UUID> set guardian` | 用实体 UUID 定位，最后两项可改为 `restore` |
| `cast-skill: mythicmobs FlameStrike` | 通过[可选接入](integrations.md)请求施法。依赖缺失、权限不足或调用失败时不要发放成功奖励 |

客户端只通过已声明的通道上传数据。服务端要在同一玩家的有效会话中重新检查权限、数量、价格和库存。参见[表单提交](gui-inputs.md#提交所选字段)。

## 客户端本地状态

| 写法 | 作用 |
| --- | --- |
| `client-set-variable: hint 已选择` | 更新当前界面中的 `<hint>`。服务器后续同步可能覆盖本地状态 |
| `client-set-global: tab home`、`client-set-global-int: page 2` | 向当前动作上下文的 `global` 写字符串或整数。另有 `client-set-global-long`、`client-set-global-double`。数值解析失败按 0 处理 |
| `client-del-global: tab` | 移除键。全局值系列也可写作 `set-global`、`set-global-int`、`set-global-long`、`set-global-double`、`del-global` |
| `client-show: info`、`client-hide: info`、`client-toggle: info` | 改变目标组件的可见性 |
| `client-set-input: subject 新标题` | 指定框的内容整体替换。省略新值清空，不重复触发用户输入事件 |
| `client-set-checked: agree true` | 设置复选框，传 `false` 取消 |
| `client-translate: icon 12 -4` | 写入 X、Y 位移。别名 `client-move`，再次调用设置新偏移 |
| `client-scale: icon 1.2 1.1` | X、Y 缩放，省略第二个数时等比缩放 |
| `client-rotate: icon 30`、`client-alpha: icon 0.5` | 旋转角度、透明度。`client-reset-transform: icon` 清除变换 |
| `client-sound: minecraft:ui.button.click 1 1 70` | 两版均在客户端播放本地界面音效。按顺序填写事件 ID、音量（默认 1，范围 0～4）、音高（默认 1，范围 0.5～2）和同一事件的最小间隔毫秒数（默认 0）。省略命名空间时用 `neigeengine:`。缺失事件或冷却中会跳过。脚本可调用 `client.playSound(id)` 或 `client.playSound(id, volume, pitch, cooldownMs)` |
| `client-close`、`client-record: marker` | 关闭当前屏幕，或写入客户端诊断事件 |
| `map: toggle` | 另有 `show`、`hide`、`zoom 4`。需先获得[地图授权](map.md) |
| `delay: 20` | 延迟 20 刻，约一秒。会话或订阅取消后应丢弃旧回调 |
| `sync`、`async` | 调整后续调度上下文。非异步安全处理器仍回到客户端线程，不会并行执行后面的列表 |
| `return: done`、`return-weight: 2 done` | 停止动作链，携带可选标签。后者首项是返回优先级，默认 1 |

## 客户端结构化动作

字符串列表按顺序执行。任一步停止，后续动作不再执行。把下例作为某个按钮的 `actions.client.click` 值，目标组件 ID 为 `icon`。先放大并降低不透明度，稍后复原。若快速重复点击会启动多条链，应结合[事件取消](events.md)管理。

```yaml
# 等比放大图标。
- type: scale
  # 组件 ID。
  component: icon
  # 横向倍率，省略 y 则纵向相同。
  x: 1.2
# 半透明显示。
- "client-alpha: icon 0.5"
# 等待半秒。
- "delay: 10"
# 清掉该组件的变换。
- "client-reset-transform: icon"
```

| `type` | 字段与执行顺序 |
| --- | --- |
| `list` | `actions` 是子动作。也可直接使用 YAML 列表 |
| `string`、`raw`、`raw-string` | 显式写处理器的 `key` 与 `content`。普通字符串会解析内容中的节点，raw 原样传给处理器 |
| `condition` | `condition` 填布尔脚本。通过时顺序执行 `async`、`sync`、`actions`，未通过走 `deny` |
| `key` | `key` 的字符串值选择 `actions` 中的同名分支，命中先执行 `match-action`，未命中用 `default-action` |
| `contains` | 判断 `key` 是否在 `elements` 中，分别执行 `contains-action` 或 `default-action` |
| `int-tree`、`double-tree` | 用 `key` 的数值和 `action-type` 选取 `actions` 的一个阈值分支。命中及默认动作同 `key`，比较方向见[求值器](expressions.md) |
| `weight`、`condition-weight` | `actions` 列表的每项写 `weight` 和 `actions`，后者还判断 `condition`。按正权重不放回选 `amount` 项，默认 1，`order: true` 按原顺序执行已选项 |
| `repeat` | `repeat` 填次数，`actions` 为循环体。`global-id` 默认为 `i`，下标从 0 开始 |
| `while` | 每轮按 `while` 判断，执行 `actions`，退出走 `finally`。有 10000 次保护上限，建议显式限次和延迟，避免卡住客户端 |
| `label` | 执行 `actions`，若停止标签与 `label` 相同则在此层消化停止结果 |
| `post` | 向当前 GUI 的 `channel` 发送 `input`，回包后执行 `handler`。调用方通过 `output` 读取数据。示例见[输入表单](../server-plugin/src/main/resources/gui/input-form.yml) |
| `translate`、`move`、`set-translation` | `component` 或 `id` 选目标。`x`、`y` 填偏移，支持节点 |
| `scale`、`set-scale`、`rotate`、`set-rotation`、`alpha`、`set-alpha`、`reset-transform` | 缩放用 `x`、`y`，旋转用 `degrees`，不透明度用 `alpha`，重置只需组件 ID |

这些字段属于客户端动作系统。服务端分支以对应版本 NeigeItems 的动作定义为准。处理器和扩展入口见[源码导航](source-guide.md)。
