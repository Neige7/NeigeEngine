# GUI 变量同步

服务端通过 `GuiManager.setVariable(player, key, value)` 更新当前屏幕，通过 `setOverlayVariable(player, overlayId, key, value)` 更新指定 HUD 或世界投影。已有脚本里的 `guiManager.setVariable` 调用无需改动。直接修改 `GuiInstance.variables` 不会触发同步。

同一个玩家、同一个已打开的界面实例，在同一刻连续写入 100 次，普通自动更新至多发送一次完整状态。同名变量取最后一次写入的值，不同变量一起送达。两个使用同一份界面定义的投影按各自的实例独立更新。

屏幕、HUD 和世界投影各自比较整份变量。相同值连写或在同一批内改回原值，自动更新可以省下整包。这个优化只适用于逐帧刷新、没有输入框、映射槽位或私有 `sections` 的界面，组件也须沿用逐帧刷新。使用手动或冷却刷新、关联槽位、更新输入源的界面仍可用同值写入触发刷新。组件交互和 post 前后的显式刷新保留待发包，首次打开及未确认补发也保留。

## 附属插件回写原界面

例如玩家刚打开商店就发起查价，结果返回前又打开了同名商店。`setVariable(player, ...)` 会写入调用时打开的窗口。需要把结果限定在最初发起请求的界面时，用 `engine.guiManager().setSessionVariable(player, guiId, sessionId, key, value)`。这里的 `engine` 是启用后的 NeigeEngine 插件实例。该方法返回 `CompletableFuture<Boolean>`。

从服务端组件动作或 post 的 `ActionContext` 取出 `gui-instance`，在延迟处理前保存原玩家、实例 ID 和会话 ID。屏幕使用定义 ID，HUD 和世界投影使用 `overlayId`。投影的 `guiId()` 是模板 ID，一份模板可以同时对应多个投影。

```java
static CompletableFuture<Boolean> showPrice(GuiManager gui, ActionContext context,
                                             CompletableFuture<String> price) {
    var params = context.getParams();
    if (params == null || !(params.get("gui-instance") instanceof GuiInstance source)) {
        return CompletableFuture.completedFuture(false);
    }
    var player = source.player;
    var guiId = source instanceof GuiOverlaySession overlay ? overlay.overlayId : source.guiId();
    var sessionId = source.sessionId;
    return price.thenCompose(value -> gui.setSessionVariable(player, guiId, sessionId, "price", value));
}
```

没有动作上下文时，可在发起请求时调用 `gui.findInstance(player, guiId)`，找不到就跳过。屏幕与投影同名时它优先返回屏幕，需要区分来源时从各自的动作上下文取实例。结果返回后重新查询会拿到新会话。脚本参数 `guiManager` 是动作管理器，可通过 `guiManager.getPlugin().guiManager()` 取得上述管理器。

- 在玩家所属线程调用会立即完成，跨线程调用由玩家实体调度器执行，写入前再次核对原实例和当前连接。在任意线程都应使用异步衔接，避免在服务器刻线程阻塞等待。完成回调可能运行在调用、实体退出或插件停用的线程上，操作 Bukkit 对象时需自行回到所属线程。
- `true` 表示服务端已接受写入，包括值相同而省略发送的情况。普通更新没有客户端确认，送达和绘制仍取决于后续同步。该接口沿用现有协议。
- 两个 ID 中任一缺失、空白或不匹配，界面关闭或同名重开，投影替换，世界投影跨世界，玩家离线、重连或切服，写入任务被拒绝或执行前玩家退出、插件停用，都返回 `false`。其他执行异常由 future 传递。玩家、变量名和变量值均须非空引用。

## 时序

- 在玩家所属线程调用时，服务端立刻能读到新值。第一次写入安排下一刻发送，发送时读取最新变量和槽位。如果下一刻有写入抢先执行，会先发送上一刻的状态。
- 其他线程调用时，先绑定当时的会话，再交给玩家的实体调度器执行。以所属线程执行写入的刻为准。Folia 下读取背包和发包都回到玩家所属区域。
- 有效组件交互和 post 是同步分界。先发此前的待更新状态，再处理请求。槽位实际变化时立即同步。post 的处理动作写入变量时，先同步当前实例，再发送响应。
- 已接收的 post 处理完毕时，若玩家已离线或原实例已关闭、被替换，服务端丢弃这次回执。此检查只约束回执，处理动作本身仍会继续执行。
- 客户端关闭或替换屏幕、HUD 或世界投影时，只取消该实例尚未完成的 post。断线时取消全部请求。取消会停止结果回调和后续动作，不报告业务超时。仍在使用的实例继续按原来的 30 秒超时处理。
- 屏幕关闭、同名重开、替换、投影移除或玩家退出会丢弃旧实例尚未发出的批次。配置重载保留已打开的会话，新开界面使用新定义。
- 普通更新沿用原协议和序号，取消固定 20 刻后重复发送。打开包仍保留一次未确认补发。补发前核对会话，并从当前实例重取变量和槽位，避免首次打开丢失时恢复旧状态。

## 验收

在一个玩家实体任务内给屏幕、HUD 和世界投影各写 100 次。核对服务端发包序号、客户端真实收包计数和三份最终值，首批应有一个 `update` 和两个 `overlay-update`。之后验证点击、旧重试窗口、重载、同名重开、换界面与关闭。独立的 post 界面还会核对同一请求的变量更新先于回执到达，关闭重开后旧请求不再发包。

结果中的 `gui-sync.traffic` 分别记录单键、百键、百键同值和百键改回的服务端编码字节及客户端实收包数。前两组每个实例各收到一个更新，后两组应为零。另检查映射槽、输入框和手动缓存的同值刷新。

验证原会话写入。核对方法返回值与实际同步结果，尤其检查延迟 post、投影替换和切服后的旧任务不能改动新界面。
