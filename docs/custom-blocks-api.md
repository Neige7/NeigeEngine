# 自定义方块身份 API

本实验接口管理玩家按[自定义方块规则](custom-blocks.md)放置的真实石头。单独给坐标设置展示模型不会改变方块身份。附属插件在 `plugin.yml` 声明依赖 NeigeEngine，编译时引用对应版本的服务端插件。通过 `NeigeEnginePlugin.getCustomBlocks()` 获取管理器，服务未启用或已停用时返回 `null`。

| 方法 | 结果 |
| --- | --- |
| `definitionId(block)` | 放置时的配置 ID。定义停用或删除后仍保留。普通方块返回 `null` |
| `instanceId(block)` | 本次放置的 UUID。同一坐标再次放置同一配置也会生成新值。普通方块返回 `null` |
| `unregister(block, expectedInstanceId)` | 仅当当前 UUID 与预期相同才移除标记并返回 `true`。方块保留在世界中，之后按原版石头处理。无标记、已移除或实例已替换均返回 `false` |

三个方法都要求区块已加载，并在该区块的所属线程调用。错误线程、未加载的区块、损坏的标记或已停用的管理器会抛出 `IllegalStateException`。接口不强载区块。移除身份不会触发方块破坏事件，也不会检查业务权限、生成掉落或扣除工具耐久。附属插件应先完成自己的授权和保护检查。

注销返回 `true` 表示服务端标记已移除。已有观察者的自动模型在下一次区块同步中撤回，返回值不能用来判断客户端是否已刷新。手工坐标展示仍由设置它的调用方管理。

## 在一次授权操作中保留石头并移除标记

下面两个方法都在目标区块的所属线程执行。发起操作时先保存世界标识、坐标和 `capture` 返回的 UUID。若 UUID 为空，跳过操作。延迟任务完成后，用原世界和坐标重新取得已加载的方块，将先前保存的 UUID 交给 `remove`，防止误删后来放置的实例。

```java
import java.util.UUID;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;
import pers.neige.engine.NeigeEnginePlugin;

final class BlockIdentityExample {
    static UUID capture(Block block) {
        var blocks = JavaPlugin.getPlugin(NeigeEnginePlugin.class).getCustomBlocks();
        return blocks == null ? null : blocks.instanceId(block);
    }

    static boolean remove(Block block, UUID expected) {
        var blocks = JavaPlugin.getPlugin(NeigeEnginePlugin.class).getCustomBlocks();
        return blocks != null && expected != null && blocks.unregister(block, expected);
    }
}
```

Folia 的延迟任务应交给目标坐标的 `RegionScheduler`。进入回调后先用 `world.isChunkLoaded(x >> 4, z >> 4)` 核对区块。外部插件若直接把石头静默替换为另一块石头，引擎无法识别两次放置的分界。应在确认获准替换之后、修改世界之前显式注销原实例。不要在尚可能被取消的放置事件中自行注销。

## 放置与采集边界

- 放置使用事件提供的实际手持物品。匹配定义后，若玩家条件拒绝则取消放置。引擎遵守 `canBuild()` 和保护插件的取消结果。后续监听器取消时，按本次 UUID 撤销临时登记。其他插件应遵守 Bukkit 约定，在 `MONITOR` 仅观察事件。
- 生存模式起手和结算各检查一次当前规则。两次检查之间的切槽、换手、中断、死亡、切换游戏模式、换世界或退出会清除挖掘记录。完成时还会比对原世界、坐标、实例、所选槽位与物品快照。成功重载后需要重新起手，重载失败沿用原批次。丢失定义时保留标记并拒绝采集，可以恢复原定义或由获授权的附属插件移除标记。
- 创造模式跳过原版采掘起手事件。引擎只接受距离、世界边界和交互保护均允许的主手左键，且该记录仅供同一玩家在当刻破坏同一坐标的原实例一次。生存模式的旧采掘无法借切换创造模式完成破坏。两种模式均在最终破坏事件核对工具和玩家条件。直接调用 `Player.breakBlock` 缺少对应起手记录时，无法破坏有标记的方块。正常破坏的速度、掉落、经验和耐久均由原版结算。
- 原版采掘机制允许过早停止的采掘延后结算。旧进度尚未结算时，同一玩家再次挖掘自定义石头会被暂时拒绝，防止旧进度破坏新放置的实例。服务端只读取公开的 `hasDelayedDestroy` 状态，因此换到另一块自定义石头也可能需要等原结算结束后重新起手。
- 当前没有逐刻运行条件脚本。起手后短暂失去权限又在结算前恢复，或静默换掉工具又恢复原样，可能无法察觉。自定义倍率和进度中断见[采集速度](custom-blocks.md#采集速度)。
