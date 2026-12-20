# 鼠标、组合键、按键序列与改键页

每个功能是 `keys/` 下 YAML 文件中的一个顶层 ID。随包 [示例](../server-plugin/src/main/resources/keys/example.yml) 默认关闭。启用需要的条目后重载，玩家输入 `/neigeengine keys open` 打开改键页。输入 `/neigeengine keys` 可查看文字列表。

按键 ID 中的点号属于名字。`combat`、`combat.one`、`combat.two` 和 `combat.enabled` 可以同时存在，分别设置分类、显示名称和默认键位。同一 ID 在整个 `keys/` 目录中只能定义一次。条目内的 `actions.server.press` 等仍按字段层级读取。武器连击引用已启用的按键时写完整 ID，例如 `key:combat.one:press`。

省略 `enabled` 时默认启用。要关闭按键，请写 `enabled: false`。带引号的 `'false'`、`'true'`、空值和数字会导致整批重载失败。按日志中的文件名和按键 ID 修正后再重载，修正前仍使用上次成功加载的配置。

| 用法 | 配置 | 触发与松开 |
| --- | --- | --- |
| 键盘或鼠标 | `key` 为 `key.keyboard.k`、`key.mouse.left`、`key.mouse.right`、`key.mouse.middle` 或 `key.mouse.4` 到 `key.mouse.8` | 按下、松开各一次，不吞掉原版交互 |
| 组合键 | 在主键旁写 `chord: [key.keyboard.g, key.mouse.4]` | 先按住全部前置键，再按主键。前置键不分顺序，共 1 至 8 个，不能重复或包含主键。松开其中任一键或主键即结束 |
| 双击 | `sequence: [key.keyboard.r, key.keyboard.r]` | R 按下、松开、再按下触发。按住不放产生的重复事件无效 |
| 限时序列 | `sequence: [key.keyboard.g, key.mouse.right, key.keyboard.t]`，可写 `sequence-ticks: 12` | 连续 2 至 16 次按下，首尾间隔至多指定刻数，默认 12，范围 1 至 1200。任意额外按下都会打断原顺序，后续输入可作为新序列开头 |

`sequence` 和 `key`、`chord` 互斥。`modifiers: [control, shift]` 对主键或序列最后一步生效，可选 `shift`、`control`、`alt`、`super`。先取完整的最长序列，再取前置键最多的组合，再取普通键。同等条件下优先精确匹配修饰键，再回退到未要求修饰键的规则。剩余同级候选按配置加载顺序选首个。相同键位和组合不能重复定义，改变时限也不能消除重复。

匹配成功后消费这段序列，最后一个键的按下和松开继续触发 `press` 和 `release`，并按 `threshold-ticks` 区分 `short`、`long`。单键不会等待未来的双击。例如 R 同时配置单键和双击，第一次按下执行单键，及时松开再按下执行双击。短序列若先完整命中，会立即消费输入，避免把它配置成长序列的开头。

## 玩家修改

左右箭头切换分类，滚轮浏览。点击可修改的键位后按键盘或鼠标，序列需要按顺序录完相同步数。Esc 取消录入，再按一次关闭。点击“重置”恢复服主指定的默认值。也可用 `/neigeengine keys bind mouse-preview key.mouse.5`、`/neigeengine keys bind double-preview t t` 或 `/neigeengine keys reset double-preview`。

`category` 和 `display-name` 指定分组和名称。`remappable` 默认关闭。玩家只能改主键或序列，各功能的默认组合始终保留，包括已被修改的默认值。固定键、组合冲突或保存失败时保留原设置。本地文件按连接地址和 `client.key-profile` 隔离，同代理下希望不同子服使用不同键位时，请配置不同的档案名。

同一档案按完整 ID 保存改键。若两项都是可修改的单键，使用 `/neigeengine keys bind combat.one t` 后再执行 `/neigeengine keys reset combat.one`，`combat.two` 的绑定保持不变。

## 兼容与清理

打开界面或失焦时释放已按下的功能，清空前置键和未完成的序列。改键成功、重载、切服与断开连接都会丢弃旧输入状态。服务端只接收功能 ID、会话与按下或松开状态，继续校验会话、规则、`condition` 和 `cooldown-ticks`。按键顺序仅是本机操作方式，业务授权应由服务端条件决定。

Mod 没有 `KEY_SEQUENCES` 能力时只收到原有键盘和修饰键规则。鼠标、组合及序列整条跳过，服务端同样拒绝这些 ID。
