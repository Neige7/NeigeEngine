# NPC 外观和技能接入

服务端 Action 可以按观察者替换 NPC 外观，或者让技能插件以当前玩家为施放者执行一次技能。两项均为可选功能。引擎不打包 Citizens 或 MythicMobs，未安装时其他功能照常工作。

| 服务端 Action | 所需权限 | 生效条件 |
| --- | --- | --- |
| `npc-model: citizens 42 set guardian` | `neigeengine.npc.citizens.42` | 默认注册表中 ID 为 42 的 NPC 已生成，玩家能看见该生物且已在追踪它。guardian 是有效的模型预设 |
| `npc-model: citizens 42 restore` | `neigeengine.npc.citizens.42` | 还原当前提供者为该观察者设置的外观 |
| `npc-model: mythicmobs <UUID> set guardian` | `neigeengine.npc.mythicmobs.<uuid>` | 以原插件已注册生物的完整 UUID 标识目标，不接受普通实体。用 `npc-model: mythicmobs <UUID> restore` 还原 |
| `cast-skill: mythicmobs FlameStrike` | `neigeengine.skill.mythicmobs.flamestrike` | 技能插件已启用且施放方法返回 true。示例技能名需换为本服的实际技能 |

将上述动作写在服务端的按键或界面动作列表中。技能名保留原大小写，权限节点按小写检查。提供者 ID 使用小写英文字母、数字、下划线和连字符，长度 1 到 48。NPC 与技能 ID 允许大小写英文字母、数字、下划线和连字符，长度 1 到 64。不要将客户端提交的文本拼成技能名、目标或预设。需要额外冷却、任务条件或消耗时，由服务端配置和技能提供者裁定。

调用只接受当前已就绪会话的在线玩家，执行线程必须拥有玩家所在区域。NPC 必须是同世界、同区域线程可安全访问的存活生物。模型只改变该玩家的显示，服务端碰撞保持原样。技能返回值表示提供者接受执行，不能证明造成了伤害或已经命中目标。权限不足、名称非法、目标无效、缺少提供者、返回 false 或回调异常都会停止当前动作列表，因此成功反馈可以紧接在调用后面。

## 自定义接入

在依赖 NeigeEngine 的插件启用阶段，通过 `NeigeEnginePlugin#getIntegrations()` 取得接入管理器。下面的 `resolveNpc` 由附属根据观察者与 NPC ID 返回 Bukkit LivingEntity 或 null，`cast` 根据施放玩家与技能名同步返回 boolean。

```java
var integrations = engine.getIntegrations();
if (integrations == null) return;
Runnable removeNpc = integrations.registerNpc(this, "quest", this::resolveNpc);
Runnable removeSkill = integrations.registerSkill(this, "quest", this::cast);
```

插件在玩家所属线程可以直接调用 `integrations.npcModel(player, "quest guide set guardian")` 和 `integrations.castSkill(player, "quest Echo")`。两者使用与 Action 相同的权限和检查。重复注册同类同名提供者会报错。citizens 和 mythicmobs 保留给对应插件。

返回的两个 Runnable 用于注销。提前停用功能时分别调用 `removeNpc.run()`、`removeSkill.run()`，重复调用安全。插件停用时引擎自动注销该插件的提供者。模型归属按会话、观察者、目标及单次注册记录，卸载时只还原仍由该次注册控制的模型。停止追踪实体时释放对应记录，切服后旧请求不能修改新会话。

## 检查接入

先确认第三方插件支持当前游戏版本和后端。使用 Folia 时，还要确认它支持区域调度。只安装匹配目标环境的版本，重启后再检查接入状态。

- 对 NPC 先验证目标存在、对当前玩家可见，再替换外观。撤销后应恢复原版绘制。
- 对技能分别检查权限不足、技能不存在和正常施放。调用方须处理提供者缺失、拒绝和异常。
- 插件停用时调用注销句柄。再次请求时确认不会继续使用已撤销的提供者。
