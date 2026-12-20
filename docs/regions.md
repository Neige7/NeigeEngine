# 区域事件

在 `plugins/NeigeEngine/regions/` 中按世界或用途拆分 `.yml` 和 `.yaml` 文件。目录和子目录中的顶层 ID 必须唯一。首次创建目录时会生成[五个默认关闭的示例](../server-plugin/src/main/resources/regions/example.yml)。已有目录不会被覆盖。按需修改世界与坐标，将对应的 `enabled` 改为 `true`，再运行 `/neigeengine reload`。区域定义和动作仅保留在服务端。

## 设置重叠区域

将下方配置保存到 `regions/town/gates.yml`。走进城镇会显示欢迎提示，走到门口会先离开城镇，再进入城门。退回城镇时会先离开城门，再次收到城镇欢迎提示。

```yaml
# 外层区域。
town:
  # Bukkit 世界名称，区分大小写。
  world: world
  # 以两个角确定长方体。
  type: aabb
  # 第一个角，使用整数方块坐标。
  point-a:
    # 西侧边界。
    x: -32
    # 最低方块。
    y: 60
    # 北侧边界。
    z: -32
  # 另一个角，两个角和边界都包含在内。
  point-b:
    # 东侧边界。
    x: 32
    # 最高方块。
    y: 80
    # 南侧边界。
    z: 32
  # 区域重叠时数值较大的优先。
  priority: 1
  # 进入时欢迎玩家。
  enter-actions: "tell: §a欢迎来到城镇"
  # 离开时提示。
  leave-actions: "tell: §7已离开城镇"
# 城门区域，使用两个对角点定义长方体。
gate:
  # 世界名。
  world: world
  # 可按任意顺序填写两个角。
  from: [2, 75, 32]
  # 城门的另一个角。
  to: [-2, 60, 30]
  # 优先于城镇生效。
  priority: 10
  # 进入与离开动作。
  actions:
    # 服务端 Nashorn 可读取当前区域 ID。
    enter: "js: player.sendMessage('到达 ' + regionId)"
    # 离开城门。
    leave: "tell: §7已离开城门"
```

省略 `enabled` 表示启用，省略 `priority` 使用 0。每名玩家同时只有一个生效区域。同优先级按相对路径排序后的文件顺序，再按文件内声明顺序取第一个。X 和 Z 在 ±30000000 以内。

## 选择形状

| 示例 ID | `type` | 需要填写的坐标 | 范围 |
| --- | --- | --- | --- |
| `spawn` | `aabb`（默认） | `point-a` 和 `point-b` 各填 `x`、`y`、`z` | 长方体，包含两个端点所在的方块 |
| `arena` | `xz-rect` | `point-a` 和 `point-b` 各填 `x`、`z` | 全高度的矩形 |
| `spring` | `sphere` | `center` 填 `x`、`y`、`z`，另填 `radius` | 包含球面的球体 |
| `tower` | `cylinder` | `center` 填 `x`、`z`，另填 `radius`、`min-y` 和 `max-y` | 包含最低和最高方块的圆柱 |
| `training` | `infinite-cylinder` | `center` 填 `x`、`z`，另填 `radius` | 全高度的圆柱 |

旧长方体可以继续使用 `from` 和 `to` 两个三整数数组。同一区域使用一套角点写法即可，混写会拒绝重载。矩形和长方体按方块取整，负坐标向下取整。圆心和半径允许小数，半径必须大于 0。球面和圆周用玩家脚底的精确坐标判断，跨过同一方块内的边界也会触发变化。

## 触发与重载

- 区域可以只定义范围，供附属查询或监听。`actions.enter` 和 `actions.leave` 也可写作 `enter-actions` 和 `leave-actions`。同一动作只能选一种写法。`enter-condition` 和 `leave-condition` 仅控制对应动作，条件不成立时仍会更新区域归属并发送进出事件。
- 动作使用本插件的 NeigeItems 动作管理器预编译。服务端 JS 可用 `player`、`regionId`、`regionWorld`、`regionAction`（`enter`、`leave` 或 `task`）、`guiManager`、`effects` 和 `schedulers`。每次触发创建独立上下文。
- 登录、移动、传送、换世界和重生都按服务端实际落点判断。每个玩家刻采样一次，同一刻经过多个位置只比较最终落点。直接传送越过城镇不会触发城镇动作。转头和同区内移动不会重放动作。
- 切换区域时先启动旧区离开动作，再启动新区进入动作。离开动作若立即改变落点、连接或配置，会重新判定。每个动作内部的延迟和线程切换仍按 NeigeItems 规则处理，两组动作不会互相等待异步结果。区域判定独立于客户端协商，登录时依赖客户端已就绪的效果可能尚不可用。
- 重载成功后，仍在同一世界且命中同一 ID 的玩家会使用新动作，不重复进入。删除、禁用或重新划界导致生效区域变化时，先用旧配置离开，再按新配置进入。遇到重复 ID 或坐标格式错误，保留上次成功加载的定义。
- 退出或切服会清理原连接，并对当前生效区域执行一次离开动作。插件停用时直接清空状态。离线玩家无法继续接收客户端表现。

未启用任何区域时不保留玩家检测任务。启用后只在玩家所属的实体调度线程访问位置。仅配置长方体和矩形的世界在同一方块内跳过查询，存在球形或圆柱的世界在实际坐标不变时跳过查询。索引按世界和区域跨度划分，最小网格为一个区块，每个区域最多写入四个单元。大范围配置不会触发区块加载。

## 区域任务

[区域示例](../server-plugin/src/main/resources/regions/example.yml)中，`spring` 进入 40 个玩家刻后首次治疗，随后每 20 刻治疗一次，单独开启即可。训练场 `training` 包含一次性提示和共享时钟治疗。先开启 [schedulers/example.yml](../server-plugin/src/main/resources/schedulers/example.yml) 的 `pulse`，再开启 `training`。区域与定时器统一通过 `/neigeengine reload` 重载，引用不存在或已停用的时钟会拒绝此次更新。

- 每个 `tasks.<任务ID>` 节点都要写 `actions`。`initial-delay` 是进入后等待的玩家刻数，`period` 是后续间隔，默认均为 0。`period: 0` 表示只触发一次。
- 可选的 `condition` 在每次到期时由玩家所属线程检查。条件失败会跳过本次，不暂停时钟，恢复后不补发。详见[玩家原地撤权与恢复](dynamic-access.md)。
- 若填写 `scheduler`，只在进入之后的时钟刷新时触发，不能再填玩家刻数。全局时钟不直接操作玩家。玩家所属线程每刻检查时钟序号，若连续错过多次刷新，只在当前刻执行一次。
- JS 可读 `regionTaskId`，时钟驱动的任务另有 `schedulerId`。离开、退出或替换区域后旧任务停止。重载同一区域会根据新规则重设任务计时，不重复播放进入动作。

## 全局定时器

`schedulers/` 按子目录加载 `.yml` 和 `.yaml`。ID 在目录中唯一。启用的时钟在服务器启动完成后运行，未配置 `actions` 也可以驱动区域任务或扩展代码。配置字段和执行规则如下。

| 类型 | 规则 |
| --- | --- |
| `timer` | `interval` 单位为毫秒，默认 1000，必须为正。`delay` 是首次延迟，默认等于间隔。成功重载后从头计时。`repeat` 为总次数，填正整数或默认值 -1（无限循环） |
| `timer` 加 `start-time` | 指定 Unix 毫秒时间戳作为锚点，不能再写 `delay`。按固定间隔计算下一次时间，重载不移动锚点，错过的次数计入总数且不会补发 |
| `cron` | `expression` 依次为秒、分、时、日、月、周，可追加年。示例 `0 0 5 * * ?` 指每天五点，`time-zone` 可用 `Asia/Shanghai` 或 `UTC`，默认用服务器时区。不能混用 `timer` 的参数 |

全局定时器按真实时钟判断是否到期，同一定时器每个服务器刻至多触发一次。运行时先发送 Bukkit `ScheduleRefreshEvent`，再启动 NeigeItems 动作并依次通知订阅者。动作可用 `schedulerId`、`schedulerEvent`、`schedulers` 和 `guiManager`，没有玩家上下文。操作玩家请通过区域任务或玩家调度器。

插件可以从 `NeigeEnginePlugin.getSchedulers()` 获取管理器。`getLastRefreshTime(id)` 返回本次加载后最近一次实际触发的毫秒时间戳，未触发时为 0。`getNextRefreshTime(id)` 返回下次计划时间，无后续触发时为 `Long.MAX_VALUE`。`subscribe(id, callback)` 返回一个 `Runnable`，调用其 `run()` 即可取消这一份订阅。订阅跟随相同 ID 跨重载保留，调用方停用时应主动取消。引擎停用会清理定时器和订阅。

## 附属查询与事件

通过[服务端 API](server-api.md)取得 `api.regions()`。用 `ids()` 枚举区域，`find(world, x, y, z)` 查最高优先级区域，`contains(id, world, x, y, z)` 单独判断指定范围。世界参数为世界名。玩家所属线程用 `current(player)` 查已提交的区域 ID，无区域时返回空引用。

事件统一从 `pers.neige.engine.event` 导入。`RegionEvent` 是进出事件的抽象基类，监听时分别注册下面的具体事件。跨世界时，`getWorld()` 标识这个区域所属的世界，离开事件中的值可能与玩家此刻的世界不同。

- `RegionLeaveEvent` 在清除原归属后发出，`RegionEnterEvent` 在提交新归属后发出。两者均先于对应动作，可读取玩家、世界名、区域 ID 以及 JOIN、MOVE、WORLD_CHANGE、RELOAD 或 QUIT 原因。两者仅通知，不能取消玩家的移动。监听器改变位置或重载后不会继续执行已经失效的进入动作。
- `RegionTaskEvent` 在任务条件通过后、动作执行前发出，含任务 ID 及可为空的时钟 ID。取消只跳过本次，单次任务不会补发。
- `ScheduleRefreshEvent` 在全局区域线程发出。用 `api.schedulers().ids()`、`getExecutionCount(id)` 读取时钟和计数。调用 `subscribe` 返回的句柄可以取消订阅。

## 验收目标

区域只由服务端判定，客户端不能提交坐标触发业务动作。对同一位置重复采样或重载相同区域，不重复执行进入动作。

使用五个内置示例，核对默认停用、生效范围、反向角点和重复字段。在重叠区域之间走动时，检查进入与离开顺序，尤其是退回外层、跨世界、重生及原地撤权。

全局时钟使用服务器已有的 Log4j `CronExpression` 计算下次执行时间。多区域重叠时，每名玩家只激活优先级最高的区域。

可设置半径 0.25 格的圆形区域，在同一方块内从圆心向东移动 0.375 格，检查离开时任务停止，再次进入后单次任务重启。配置无效间隔或不存在的时钟时，重载应失败，原有任务应继续执行。
