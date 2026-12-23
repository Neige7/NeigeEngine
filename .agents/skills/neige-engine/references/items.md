# 物品、实体、武器与方块

## 规则的共同结构

- [物品条件](../../../../docs/item-matching-audit.md)从 `item-conditions/`、`server-plugin:manager.ItemConditionManager#prepareReload`、`server-plugin:data.ItemMatcher`、`common:common.item.ItemRule#compile` 与 `common:common.item.ItemRule#test` 入手。服务端索引在 `server-plugin:utils.condition.item` 和 `server-plugin:utils.index.item.legacy.LegacyItemIndex`，客户端对照 `client-mod:client.gui.tooltip.ClientItemCondition`。检查字段与运算符时回到 `common:utils.condition.string.StringCondition`。
- [实体条件](../../../../docs/entity-rules.md)从 `entity-conditions/`、`server-plugin:manager.EntityConditionCatalog`、`common:common.entity.EntityRule#compile`、`common:common.entity.EntityCondition#matches`、`common:common.entity.HealthPredicate` 到 `client-mod:client.entity.ClientEntityView`。用同名异种、格式差、生命阈值前后、距离和遮挡验证动态变化。
- 内联 `item-condition` 或 `entity-condition` 填完整映射。`rule` 可引用命名条件，使用 `this` 才会把同条内联筛选放进表达式。新规则至少给一项。检查不存在的引用、取反、括号和短路，勿把业务 ID 当材质索引。玩家 Condition 单独鉴权。

## 名称、描述、标签和组件

- 26.3 的 `minecraft-shared:item.ComponentText#render` 遍历组件。1.20.1 从 `legacy-shared:item.LegacyItemView#name` 和 `legacy-shared:item.LegacyItemView#lore` 读取原始 JSON，经 `legacy-shared:item.JsonItemText#render` 流式提取。共用 `common:common.item.LegacyText#append`。避免为了匹配去序列化整个物品或用原版解析器构造聊天对象。
- 验证 RGB、颜色继承和格式关闭、兄弟节点恢复、加粗、斜体、下划线、删除线、混淆、翻译参数和坏输入。`ignore-color` 跳过样式字段，不能粗暴删除用户正文中的字面符号。
- 路径分隔查 `common:common.nbt.ItemNbtPath#keys`。对比 `minecraft-shared:item.ItemComponentView` 与 `legacy-shared:item.LegacyItemView#componentKeys`、`legacy-shared:item.LegacyItemView#exists`、`server-1201:item.ItemComponentView` 和 `client-1201:item.ItemComponentView`。未映射组件不能因要求不存在而命中。先查[旧标签对照](../../../../docs/compatibility-1201.md)，不要把 26.3 独有数据结构当作 1.20.1 原生值。

## 外观、装备和战斗

- [羽翼工坊](../../../../docs/gallery.md#wing-atelier)是独立的[演示包](../../../../docs/static/downloads/NeigeEngine-Sunfall-Atelier.zip)。使用同版 Mod，先检查合并的四个目录，重载重连后打开 `sun-atelier-zh` 或 `sun-atelier-en`。检查三处颜色来源。宝石图标读 `sections.ui-texture`，羽面、镶边和嵌饰读 `sun-wings` 的遮罩，日轮读 `sun-halo` 的 `rim` 和 `jewel` 分组。两个客户端动作只供本人预览。逐层撤回后复核原装备。蒙皮看 `pinion.bbmodel` 的 `vertex_weights` 和 `flight`，对照[场景绘制](scenes.md)检查光影开启与关闭。示例不随插件安装，勿把演示包当作迁移文件。

- [多层时装](../../../../docs/item-models.md#costume-layers)的动作和观察者 API 走 `common:common.item.CostumeCommand#parse`、`server-plugin:effect.EffectManager#costume` 和 `client-mod:client.effect.world.ItemModels#costume`。原装备槽会屏蔽原显示，命名槽只叠加。按完整键撤回，检查 32 层上限、同键替换与同层排序。发送前查 `server-plugin:effect.catalog.ItemModelCatalog#acceptsCostume`。旧端只能收原四槽无染色指令，扩展语法需要 `ITEM_MODELS` 与 `COSTUME_LAYERS`。
- 颜色分离查 `client-mod:client.effect.world.CostumeLayer#put`，父子骨骼查 `client-mod:client.effect.world.BedrockModel#drawBones`，遮罩权重查 `client-mod:client.effect.world.RgbDye#apply`。对照两版的 EquipmentFrame 和 ModelView，核对 `client-1201/shared-client.gradle` 的 ARGB 与 ABGR 转换。用相同遮罩配色、不同骨骼颜色验证 `client-mod:client.effect.world.CostumeTextures#tick` 共享贴图，核对 `costume-textures`、`costume-pixels` 在刷新、单层撤回和卸载时的变化。

- [物品外观](../../../../docs/item-models.md)。查 `item-models/`、`server-plugin:effect.catalog.ItemModelCatalog`、`client-mod:client.effect.world.ItemModels#lookup`、`client-mod:client.effect.world.ItemPlacement`。分别测背包、手持、掉落、展示框、穿戴和时装。手动撤销、缺资源和未命中的视角都要检查原版绘制。
- [生物外观](../../../../docs/living-models.md)。查 `entity-models/`、`server-plugin:effect.catalog.EntityModelCatalog`、`client-mod:client.effect.world.EntityModelSelector#refresh`、`client-mod:client.effect.world.WorldEffects#model`、`client-mod:client.effect.world.LivingModel`。检验按优先级选择、手动覆盖和还原。控制显示不应改变碰撞和伤害。
- [武器连招](../../../../docs/weapons.md)在 `weapons/`。查 `server-plugin:effect.weapon.WeaponListener`、`server-plugin:effect.weapon.WeaponRules#input`、`server-plugin:effect.weapon.WeaponRules#sameWeapon` 和 `server-plugin:effect.EffectManager#interruptWeapon`。对照冷却、输入时限、换手、换物、正常耐久损耗、取消和重复触发。另查[挥动动画](../../../../docs/weapon-animations.md)的 `weapon-animations/`、`server-plugin:effect.weapon.WeaponAnimationCatalog`、`client-mod:client.effect.world.WeaponAnimations` 和两端 SwingTracker。

## 区分展示与真实方块

- 观察者临时模型走 `server-plugin:api.EnginePlayer#setBlockModel`、`common:common.network.BlockModelCommand`、`common:common.network.BlockAnimationCommand`、`client-mod:client.effect.block.BlockMeshMask`。检查相邻面、网格复原、区块重编译和容器菜单。它不会自动创建方块身份。
- [自定义方块](../../../../docs/custom-blocks.md)在 `custom-blocks/`，当前实际载体为石头。查 `server-plugin:effect.block.CustomBlockRules`、`server-plugin:effect.block.CustomBlockManager#place`、`server-plugin:effect.block.CustomBlockStore`、`server-plugin:effect.block.CustomBlockSync`、`client-mod:client.effect.block.BlockModelIndex`。[方块 API](../../../../docs/custom-blocks-api.md)从 `server-plugin:api.NeigeEngineApi#blocks` 到 `server-plugin:effect.block.CustomBlockManager#unregister`。用实例 UUID 区分同坐标二次放置。
- 变速开采查 `server-plugin:effect.block.CustomBlockMining#tick`、`server-plugin:effect.block.BlockDigProgress`、`common:common.network.BlockDig` 和 `client-mod:client.effect.block.ClientBlockDig`。核对破坏速度、玩家条件、工具限制、松开中止、旧进度和最终掉落耐久，不能以客户端裂纹代替真实结算。
- 按住采集键转到下一格时，对照 `client-mod:client.effect.block.ClientBlockDig#click`、`client-mod:client.effect.block.BlockDigAttempt#accept` 和 `client-mod:client.effect.block.BlockDigAttempt#held` 的实际顺序。发出 `FINISH` 后可先撤旧裂纹，仍须接受原尝试的 `END`。新实例的进度不应被迟到回执清空。Forge 用 `block-play` 验证真实延迟回执，NeoForge 用 `--block-speed current` 验证中止、切换工具和双人争抢。
