# 连接状态与监听卸载

## 附属插件接收连接状态

附属插件依赖 NeigeEngine 后，按 Bukkit 的通常方式注册监听器。事件类型为 `pers.neige.engine.event.ClientLinkEvent`，可读取 `getPlayer()`、`getStage()` 和 `getLink()`。事件在玩家所属线程同步发布，不可取消。可用 `plugin.getEffects().link(player)` 查询当前连接，尚未发起协商或玩家离开后返回空值。

```java
@EventHandler
public void onLink(ClientLinkEvent event) {
    if (event.getStage() != ClientLinkEvent.Stage.READY) return;
    if (!event.getLink().supports(ClientCapabilities.EVENTS)) return;
    engine.getEffects().event(event.getPlayer(), "emit quest 已就绪");
}
```

其中 `engine` 是当前 NeigeEngine 插件实例。示例会向[客户端事件](events.md)中的 quest 监听发送信号。若业务需要延迟执行，先保存事件给出的连接对象，在玩家所属线程执行前再次检查 `engine.getEffects().link(player) == saved`。每轮协商都有独立的连接对象，包括等待和超时状态。玩家重连或新一轮协商开始后，即使状态、版本和能力相同也应放弃旧轮任务。

| 阶段 | 触发时机 | 处理建议 |
| --- | --- | --- |
| `RELOAD` | 在线玩家的协商被新一轮替换，状态为 `waiting`。包括配置生效、资源清单变化和超时后主动重试 | 取消上一轮任务，等待后续结果。首次连接和配置校验失败均不发此事件 |
| `READY` | 当前回报通过校验，服务端已发出初始配置 | 可下发当前能力支持的动作。客户端加载完成时另有 `ready` 监听 |
| `REJECTED` | 当前回报未通过协商 | 查看 `event.getLink().status()`。资源错误或资源版本过低时，允许同一轮资源恢复后回报 |
| `TIMEOUT` | 等待 400 个服务端刻仍没有有效回报，状态为 `no-response` | 检查 Mod 和资源加载进度。资源就绪后在客户端执行 `/neigeengine resources refresh` 发起新一轮 |

同一轮内，客户端重载资源后若仍得到完全相同的资源拒绝结果，服务端会再次回复 `client-status`，保留原连接对象，不重复提示或触发 `REJECTED`。例如要求资源版本至少为 3，客户端依次回报 2、2、3，附属插件依次收到一次 `REJECTED` 和一次 `READY`。

超时、就绪和固定拒绝后，同一轮的后续回报失效。新一轮会替换旧的关联编号并取消超时检查。旧玩家对象、旧配置和过期资源清单的回报均无效。能力位只表示客户端支持哪些显示和交互功能，业务权限仍由服务端检查。协议状态见[客户端协议](client-protocol.md)。

## 结束客户端订阅

在 `plugins/NeigeEngine/events/` 的单条监听上添加 `unload-actions`。下例收到信号后播放镜头，取消订阅时停止它。

```yaml
# 此监听独占 focus 镜头。
quest-camera:
  # 监听本地或服务端信号。
  event: signal
  # 只处理任务信号。
  source: quest
  # 会话就绪时自动开始监听。
  auto-subscribe: true
  # 触发时播放已配置的镜头。
  actions: "play-effect: focus"
  # 订阅结束时停止该镜头。
  unload-actions: "stop-effect: focus"
```

- `client-event: cancel quest-camera` 取消当前任务并保留订阅。需要结束订阅时使用 `client-event: unsubscribe quest-camera`。
- 有效订阅结束时，先取消等待、延时和异步动作链，再运行一次卸载动作。重复退订、未订阅和未能编译的监听均不清理。重新订阅后会开始新的周期。
- 客户端加载监听时会编译主动作和卸载动作。任何一处 JS 语法错误（含嵌套动作、条件和 Evaluator）都会使整条监听失效，手动订阅也会失败。已成功订阅的监听即使尚未触发或运行时报错，结束时仍会执行一次卸载。
- 卸载时脚本的 `component` 为监听 ID，`action` 为 `unload`。`value` 为 `unsubscribe`、`reload` 或 `disconnect`。代理切服若仅替换协商则为 `reload`，普通跨维度不会结束订阅。
- 卸载只适合即时本地动作。不能从卸载动作再次操作订阅或发送信号。未同步完成的动作立即取消，后续步骤不会进入新会话。已经执行的副作用和脚本自行启动的外部线程不在取消范围内。
- 配置公开发送给客户端。仅协商 `EVENTS` 和 `EVENT_UNLOAD`（536870912）的客户端收到带卸载动作的监听。旧端仍收到同目录中不含卸载动作的其他监听。

## 联调

检查阶段顺序、所属线程和连接对象。客户端 `neige-effects.events.unloads` 跨会话累加成功执行的卸载次数，按原因区分，缺失项为零。`failed` 统计异常和未同步完成的卸载。用例按计数增量核验退订、重载和退出，并观察取消后是否还有镜头或延时动作。

此事件只发布玩家及当前引擎协商结果。
