# NeigeEngine 服务端 API

附属在 `plugin.yml` 的 `depend` 加入 `NeigeEngine`，编译时引用同版本的服务端 JAR，依赖范围用 `compileOnly`。引擎启用后取得 `NeigeEngineApi`。监听事件时也要提供事件基类所属的 NeigeItems、MySQLSaferModified 编译依赖。不要把这些依赖打进附属。

## 为玩家显示内容

下面的代码在玩家所属线程执行。导入 `pers.neige.engine.NeigeEnginePlugin`，`player` 为当前玩家，`destination` 为目标 Location。取得的 `EnginePlayer` 仅绑定这次登录。换服或重连后重新获取。涉及世界坐标时传入玩家所在世界的有效位置。操作其他区域的实体时使用 UUID，不跨区读取实体。

```java
var api = NeigeEnginePlugin.getInstance().getApi();
var view = api.player(player);
var link = view.link();
if (link == null || !link.ready()) return;
if (api.navigationIds().contains("compass")) {
    view.navigate(destination, 1.5, "compass");
}
view.showHud("overlay-test", "quest", 100);
view.setOverlayVariable("quest", "target-name", "前往目标");
```

场景操作返回 `true` 表示当前会话接受了发送请求。客户端可能因资源缺失、距离、目标未加载或能力差异而不绘制。玩家进度和奖励必须由服务端判断。找不到 GUI 定义时会抛出参数异常，动态 ID 可先查询 `guiIds()`。

| 需求 | 入口 |
| --- | --- |
| 查询可用内容 | `api.guiIds()`、`presetTypes()`、`itemModelIds()`、`keyIds()`、`navigationIds()` 均返回当前配置快照，重载后重新获取 |
| 连接与界面 | `view.link()`、`open`、`close`、`currentScreen`、`session`、`setVariable` |
| HUD 与世界 GUI | `showHud`、`showWorldGui`、`setOverlayVariable`、`overlayIds`、`hideOverlay`。同一定义可用不同实例 ID 同时显示。世界 GUI 支持固定位置或同区实体及高度偏移 |
| 镜头 | `focus(preset, location)` 或 `focus(preset, entityUuid)`、`stopCamera()` |
| 场景预设 | `play`、`playAt`、`attach`、`animate`、`stop`、`stopAll`。按[预设类别](effects.md#预设与播放)选择位置或挂载方式，访问条件照常检查 |
| 实体外观 | `setModel`、`animateEntity`、`setBoneVisible`、`setLayer`、`clearLayer`、`restoreModel`。动画层按骨骼指定，参数依次为动作、混合刻数、速度和持续刻数 |
| 时装 | `costume(uuid, EnginePlayer.CostumeSlot.HEAD, modelId)`。可选 HEAD、CHEST、LEGS、FEET。传入空引用恢复原装备 |
| [时装叠穿与染色](item-models.md#costume-layers) | 在观察者所属线程通过 NeigeEngine 插件实例调用 `plugin.getEffects().costume(viewer, uuid, "head:hat@2 hat ring=FF8844 @r=00FFFF")`。用 `"head:hat@2 restore"` 撤回。`true` 表示指令已发出，客户端另行检查目标和资源 |
| 方块 | `setBlockModel`、`animateBlock`、`restoreBlock` 只改变当前观察者的外观。持久方块身份使用 [api.blocks()](custom-blocks-api.md)，在区块所属线程操作 |
| 导航 | `navigate`、`follow`、`stopNavigation`。目的地是 Location 或目标 UUID。到达半径 0.25 至 32，样式传入空引用使用默认路线 |
| 客户端事件 | `emit`、`subscribe`、`unsubscribe`、`cancelEvent`。参见[客户端事件](events.md) |
| 匹配 | `api.matchesItem(rule, stack)` 复用物品规则。用 `matchesEntity(id, livingEntity)` 在实体所属线程匹配命名条件，或传入自备的 `EntityView`。可用 `itemConditionIds()` 和 `entityConditionIds()` 枚举命名条件 |
| 区域与时钟 | `view.region()`、`api.regions()`、`api.schedulers()`。参见[区域事件](regions.md#附属查询与事件) |

异步查询完成后只应更新原界面。先在所属线程保存 `view.session(id)`，若非空，异步回调用 `view.setSessionVariable(id, session, key, value)`，返回的 Future 在原实例已失效时得到 `false`。同 ID 的主界面优先于投影。详见[会话写入](gui-sync.md#附属插件回写原界面)。

## 槽位和按键

```java
@EventHandler
public void onSlot(SlotClickEvent event) {
    if (!event.getGuiId().equals("warehouse")) return;
    for (var target : event.getTargets()) {
        if ("vault".equals(target.getContainer()) && !event.getPlayer().hasPermission("vault.use")) {
            event.setCancelled(true);
            return;
        }
    }
}
```

事件来自 `pers.neige.engine.event`。拖拽只触发一次点击前事件，务必检查全部目标。见[取消、写入和结果](storage.md#槽位交互事件)。主动访问命名容器时，先用 `view.slotsReady()` 检查玩家数据。用 `getSlot(container, index)` 读取副本，`setSlot(operator, container, index, item, amount)` 写入，`clearSlot(operator, container, index)` 清空。操作方传入当前附属插件实例。写入成功后自动刷新引用该槽位的界面和投影。空槽返回空引用，尚未就绪或锁忙时抛出 `IllegalStateException`，应在后续玩家刻重试，避免阻塞。

按键通过会话、冷却及 NeigeItems Condition 后发送 `ClientKeyEvent`。用 `getKeyId()` 和 `getPhase()` 区分 PRESS、SHORT、LONG、RELEASE。取消只阻止该阶段的服务端连招和动作。取消 PRESS 还会放弃本次按住计时。客户端已经执行的本地动作不回滚。

## 选择接口

监听持久槽位写入时使用 `SlotChangeEvent` 和 `SlotChangedEvent`。处理点击时另外订阅槽位点击事件。扩展接口的稳定性与线程要求见[第三方 API 审查](extension-guide.md#第三方-api-审查)。
