# 槽位持久化

Neige Engine 的槽位数据按 NeigeWarehouse 的 `Supplier + User + StorageImplementation + StorageMapV2` 模式组织。服务端插件只负责业务模型和 SQL；玩家数据的加载、周期保存、离开保存和锁管理由 MySQLSaferModified 统一调度。

## 运行时对象

```text
SlotUserManager (MySQLSaferModified Supplier)
└── User (一个在线玩家)
    └── SlotContainer (一个命名容器)
        └── StorageMapV2<Integer, EngineSlot> (槽位变更跟踪)
```

- `EngineSlot` 保存一个规范化为数量 1 的 `ItemStack` 和逻辑数量；物品元数据与数量分开保存，数量变化不重复写入物品序列化数据。
- `SlotContainer` 要求调用方先持有写锁，再执行读写操作。这样 GUI、动作和周期保存不会同时修改同一份槽位映射。
- `SlotChangeEvent` 在写入前触发，可以取消或修改物品和数量；`SlotChangedEvent` 在写入后触发。
- `User.exportAllChanges()` 只导出 `StorageMapV2` 的变更，`SlotStorage` 将它们批量写入 MySQL。

## 数据库表

资源文件 [`schema/mysql.sql`](../server-plugin/src/main/resources/schema/mysql.sql) 使用 MySQLSaferModified 的 `{prefix}` 占位符。默认前缀是 `neigeengine`，实际表名为 `<prefix>_slot`。

主键由 `uuid`、`container`、`slot` 组成：

- `uuid`：`BINARY(16)` 玩家 UUID；
- `container`：长度不超过 64 的 `[A-Za-z0-9_-]+` 命名容器；
- `slot`：非负槽位索引；
- `item`：Paper `ItemStack.serializeAsBytes()` 的完整物品数据；
- `amount`：逻辑数量。

## 生命周期

1. 玩家进入后，MySQLSaferModified 在异步线程调用 `SlotUserManager.loadData`。
2. `SlotStorage` 查询该玩家的所有容器和槽位，反序列化后放入 `User`。
3. GUI 或其他附属逻辑通过 `SlotUserManager.INSTANCE.get(uuid)` 获取 `User`，锁定目标 `SlotContainer` 后读写。
4. 玩家离开、周期保存或服务端关闭时，MySQLSaferModified 调用 `saveData`/`cycleSaveData`；数据库连接和玩家锁仍由 MySQLSaferModified 管理。
5. 服务端关闭前 NeigeEngine 也会保存仍在内存中的 User，避免插件单独 reload 时丢失已记录变更。

## 代码示例

在玩家所属线程调用。示例在数据尚未加载、玩家已重连、容器忙碌或事件取消时直接返回。实际写入量可能已由事件监听器修改，业务处理应以读回值为准。

```java
User user = SlotUserManager.INSTANCE.get(player.getUniqueId());
if (user == null || user.getPlayer() != player) return;
SlotContainer container = user.getSlotContainer("warehouse");
if (!container.tryLock()) return;
try {
    if (!container.setSlot(plugin, 0, new ItemStack(Material.DIAMOND), 32)) return;
    EngineSlot slot = container.getSlot(0);
} finally {
    container.unlock();
}
```

不要在没有锁的情况下调用容器方法，也不要在异步线程直接操作玩家或世界对象。槽位本身可以在异步数据库流程中处理；涉及玩家 GUI、物品栏或实体的动作仍须进入玩家调度器。

## GUI 槽位映射

GUI 的 `slot.identifier` 使用 `storage:<container>:<slot>` 映射到 `SlotContainer`。玩家交互时，服务端按当前界面定义解析目标并尝试获取所需的容器锁。所有写入都沿用 `StorageMapV2` 变更跟踪和 MySQLSaferModified 保存流程。

若容器正被保存流程占用写锁，交互会安全地返回未改变，不会先扣除客户端光标物品；测试应把这种结果识别为忙碌/未改变，而不是把客户端旧快照当成成功。

## 槽位交互事件

自定义界面使用自己的输入协议。附属在 `pers.neige.engine.event` 监听以下事件，无需模拟 Bukkit 的物品栏点击。

映射槽位的普通左右键在松开时确定动作。只经过一个槽位时触发 `click` 或 `right`。经过多个可交互的映射槽位时只触发一次 `drag`，不会先单击起点。若松开前有目标被隐藏、禁用或改绑，本次操作取消。Shift 快移仍在按下时触发。原版容器的原生槽位沿用原版交互。

1. `SlotClickEvent` 在服务端检查会话与组件后发送，每个手势一次，空槽也可收到。用 `getClick()` 读取 LEFT、RIGHT、SHIFT_LEFT、SHIFT_RIGHT 或 NUMBER_KEY。数字键的 `getHotbarButton()` 为 0 到 8，其余为 -1。拖拽用 `isDrag()` 和有序的 `getTargets()` 判断左右键和全部目标。
2. `getTarget()` 返回首个槽位，含组件 ID、配置中的 identifier、容器名、槽号、物品副本和独立数量。非持久槽的容器名为空引用。`getCursor()` 返回操作前的光标副本。调用 `setCancelled(true)` 拦截本次写入及组件服务端动作。已执行的客户端本地动作不会撤回。
3. 持久化写入逐格发送可取消的 `SlotChangeEvent`。取消任一格会拒绝整笔拖拽，不扣光标、不写其他目标。全部接受后同时应用本次物品和光标变化，再逐格发送 `SlotChangedEvent`。监听器中对其他数据所做的独立写入由监听器负责。
4. 已接受的操作随后发送 `SlotClickedEvent`，可用 `isChanged()` 区分未移动物品的操作，用 `getResults()` 和 `getResultCursor()` 读取结果。最后才执行组件服务端动作。取消、失效会话和无效输入不会收到成功通知。

`SlotInteractionEvent` 是点击前后两个事件的公共基类。监听器分别注册 `SlotClickEvent` 和 `SlotClickedEvent`。需要审计时，用 `getGuiId()` 与 `getSessionId()` 关联本次界面。`getTargets()` 保存操作前的 `SlotSnapshot` 列表，事后事件仍可同时读取它和 `getResults()`。`getItem()` 可能为空，非空时也只是副本，修改它不会写回。比较持久化数量要用快照上的 `getAmount()`，不要读副本的堆叠数量。

直接调用[槽位 API](server-api.md#槽位和按键)写入时只触发持久化事件。组件操作还覆盖玩家背包、装备及原版容器的映射槽。持久槽数量可能大于单个物品堆上限，取物时按可携带上限截取。

## 测试

在 Folia 和 Paper 分别检查以下操作。

1. 清空测试槽位；
2. 写入钻石并验证数量；
3. 修改数量并验证增量保存路径；
4. 停止并重新启动后端；
5. 让同一个常驻客户端重新连接，读取并断言槽位仍为原值；
6. 清理槽位并验证删除路径。

客户端只在客户端 Mod 变化时重启；后端重启只触发重连，不重复启动客户端。
