# 客户端事件

在 `plugins/NeigeEngine/events/` 内按功能拆分 YAML 文件。每个顶层 ID 对应一个监听，同一目录及子目录不能重名。新装服会生成默认关闭的 `example.yml`。服务端重载时校验整个目录，有重复 ID 或字段错误时保留原配置。仅协商了 EVENTS 能力的客户端会收到事件定义。

## 用按键播放一次镜头

把下面的片段放入 `events/preview.yml`。在 `keys/` 中启用已有的 `crystal-preview` 键，或将 source 改成本服的按键 ID。执行 `neigeengine reload` 后按下对应按键。

```yaml
# 监听名称，在所有事件配置中唯一。
preview-hint:
  # 监听自定义键的首次按下。
  event: key-press
  # 仅响应该绑定 ID，玩家改键后仍生效。
  source: crystal-preview
  # 每二十刻只接受第一次触发。
  throttle-ticks: 20
  # 直接填写客户端动作，复用已有 focus 预设。
  actions:
    - "play-effect: focus"
    - "js: client.record('preview-' + value)"
```

| event | 触发时机 | Nashorn 的 value |
| --- | --- | --- |
| ready | 当前会话的按键和监听加载完成时触发一次 | 空字符串 |
| tick | 当前会话每个客户端刻触发一次 | 从 1 开始的刻数字符串 |
| key-press、key-release | 已绑定的键首次按下或松开时，开界面导致释放时也会触发 | 按键绑定 ID |
| key-short、key-long | 按 keys 中的 threshold-ticks 判断，短按在松开时触发，长按在到达阈值时触发 | 按键绑定 ID |
| signal | 收到匹配的 `client-event: emit` 时 | 信号附带的文本，未指定时为空字符串 |

动作沿用客户端 ActionManager，加载时编译一次，可组合条件、列表、Nashorn 和已有的显示动作。脚本中 `component` 是监听 ID，`action` 是事件名，`value` 是本次触发的字符串。使用与按键相同的会话变量和 global，没有当前 GUI 组件。只在 `actions` 中写允许公开的客户端逻辑。不要把权限、奖励、服内私有值放入事件脚本。

## 信号和按需订阅

下面示例仅在订阅期间监听通知，连续触发时保留最后一条。服务端或客户端的 Action 都可调用控制动作。附属插件也能在观察者所属线程调用 `plugin.getEffects().event(player, "emit quest 到达目标")`，返回值表示服务端是否接受发送请求。

```yaml
# 任务反馈监听。
quest-hint:
  # 是否启用，false 时不下发。
  enabled: true
  # 监听命名信号。
  event: signal
  # 匹配信号名称。
  source: quest
  # 收到订阅动作后才开始监听。
  auto-subscribe: false
  # 十刻内收到新值就重新等待。
  debounce-ticks: 10
  # 防抖结束后额外等待两刻。
  delay-ticks: 2
  # 信号始终作为文本参数使用。
  actions: "js: client.record('quest-' + value)"
```

| Action | 行为 |
| --- | --- |
| `client-event: subscribe quest-hint` | 开始监听。重复订阅保持一个实例，不重置计时 |
| `client-event: emit quest 到达目标` | 触发类型为 signal 且 source 匹配的监听。支持含空格的文本 |
| `client-event: cancel quest-hint` | 取消当前等待和执行链，重置节流，保留订阅状态 |
| `client-event: unsubscribe quest-hint` | 同时取消任务和订阅。再次订阅后只接收新事件 |

## 时间与取消

- enabled 和 auto-subscribe 默认均为 true。source 可省略，此时匹配对应类型的所有按键或信号。ready 和 tick 不接受 source。
- 三种时间均使用客户端刻数，默认 0，范围 0 到 72000。throttle-ticks 只接受时间窗内的第一次，debounce-ticks 在最后一次触发后等待指定刻数。两者互斥。每刻触发的 tick 不能使用防抖。
- 每个监听同时只允许一份待执行或正在执行的动作。delay-ticks 等待期间保留第一次触发，配置防抖时改为保留最后一次并重新计时。动作执行期间再次触发会被跳过。每个会话最多配置 128 项监听，嵌套信号深度最多 16。
- 动作列表内的 `delay: 20` 会暂停当前链 20 个客户端刻。取消后不再运行剩余动作，包括异步返回后排队的客户端动作和 post 回调。需要串联异步回调时应把 Future 作为脚本结果返回。取消不会回滚已执行的动作，也不能强制中断用户代码自行启动的线程。
- 服务端只下发预先配置的动作。emit 只能传递信号名和文本，不提供上传或执行客户端脚本的接口。业务仍须由服务端独立校验。重载、切服或断线会清空旧会话，只有新会话配置明确订阅的监听会再次生效。
- 可在单条监听中设置 `unload-actions`，有效订阅结束时同步清理一次。用法、能力要求和附属插件的连接事件见[连接状态与监听卸载](lifecycle.md)。

## 联调目标

检查 `neige-effects.events` 的订阅与执行状态，区分重复订阅、等待、取消和脚本失败。

在测试副本的 `events/` 与 `keys/` 临时增加独立文件，校验按键与服务端信号、节流和防抖、延迟、异步动作取消、脚本异常隔离与重复订阅。重载后新会话不得继续旧监听的动作。退出用例时移除临时文件，重载并核对原有按键和监听数量。

`neige-effects.events.listeners` 按 ID 显示 subscribed、pending、running、started、completed、failed、cancelled、throttled、debounced、last-value 和 error。throttled 包含忙碌期间跳过的触发。error 只保留错误类型。单个脚本抛错后其他监听继续执行。

使用 Velocity 时请安装同版代理桥接。桥接在 debug 级别记录包大小和来源。可以在同一按键动作中连续发送 24 条编号信号，核对客户端脚本收到的完整顺序。若另有代理插件异步处理 PluginMessageEvent，需要在相应环境单独验证转发顺序。
