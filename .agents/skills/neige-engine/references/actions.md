# 动作、求值、节点和输入

## 先判断执行端

- 服务端使用 NeigeItems 提供的 Nashorn。两个 Mod 共用根任务 `relocateNashorn`，按[构建说明](../../../../docs/getting-started.md#5-从源码构建)安装改版 15.11.10 和 POM。核对成品的 `neigeengine-runtime/relocated-nashorn.jar`、脚本工厂和 Dynalink 服务声明，运行 `ClientScriptPolicyTest` 检查绑定和 Java 访问限制。

- [动作和脚本](../../../../docs/actions-and-scripting.md)、[处理器参数](../../../../docs/action-reference.md)。从 `server-plugin:data.GuiDefinition#loadServerActions` 与 `server-plugin:data.GuiDefinition#loadClientActions` 确认分层。按键和事件也使用动作，但上下文未必有打开的 GUI。后端逻辑查 `server-plugin:manager.GuiActionManager`、`server-plugin:effect.EffectManager`、`server-plugin:effect.IntegrationManager`，未注册在引擎里的动作回到当前 NeigeItems 版本的 BaseActionManager。
- 客户端入口 `client-mod:client.action.ActionManager#compile`、`client-mod:client.action.ActionManager#registerHandlers`、`client-mod:client.effect.ClientEffects#register`。按类型读 `client-mod:client.action.impl`。字符串以第一个冒号加空格分隔，动作列表有停止结果和顺序。查 `client-mod:client.action.ActionResult#from`、`client-mod:client.action.ActionManager#evalAsyncSafe`、`client-mod:client.action.ActionScope`。延迟和异步完成时检查作用域仍有效。
- 两版的 `client-sound` 和脚本 `client.playSound` 共享 `client-mod:client.gui.sound.ClientUiSound#playFromArgs`、`client-mod:client.action.ActionApi#playSound` 和 `client-mod:client.gui.sound.ClientUiSound#play`。检查资源事件 ID、客户端线程、冷却去重、断线清理及不存在的音效。仅验证播放提交时不要宣称验证听感。
- Nashorn 绑定从 `client-mod:client.action.ClientScriptContext#bindings`、`client-mod:client.action.ActionApi`、`client-mod:client.action.NashornRuntime` 查。客户端只做本地展示、输入和明确的请求。后端从原玩家及会话重验业务条件。配置脚本用 ES5 表达式，声明局部量只用 const 或 let，含声明时用立即调用的函数隔离。禁止把玩家输入拼进脚本。
- 查询 [Condition、Evaluator、Node 的区别](../../../../docs/expressions.md)。资格条件看 `server-plugin:manager.GuiActionManager#compileGuard` 和 `server-plugin:effect.PlayerAccess`。用户要多项判断时，先区分玩家资格、物品规则、实体规则与客户端显示条件。求值看 `client-mod:client.evaluator.EvaluatorFactory#create`、`client-mod:client.evaluator.EvaluatorFactory#list` 和 `client-mod:client.evaluator.impl`。数值树动作与求值器的输入字段不同。用阈值相等和无值样本确认回退。

## 变量和参数

- [服务端节点和 PAPI](../../../../docs/variables.md)分别放 `server-nodes/` 和 `papi/`。查 `common:common.variable.VariableTree`、`server-plugin:manager.ServerVariables#evaluate`、`server-plugin:manager.ServerVariables#installNode` 与 `server-plugin:manager.PapiVariable`。核对标识、参数类型、分隔转义、别名、失败分支和重载注销。未装 PAPI 仍要验证 NeigeItems 节点。
- [客户端节点](../../../../docs/client-nodes.md)用 `client-nodes/`、`server-plugin:effect.catalog.ClientNodeCatalog`、`common:common.variable.ClientNodeSpec`、`client-mod:client.node.ConfiguredNode#parse`。解析顺序、私有 sections 和缓存查 `client-mod:client.node.NodeResolver#parseNode`、`client-mod:client.node.NodeResolver#parsePrivate` 与具体 `client-mod:client.node.impl`。先确认解析器是否继承 UnsupportedParser。后端专属值通过变量或 post 提供。
- 读写当前表单的返回数据时查 `server-plugin:manager.PostMapParser`、`client-mod:client.action.impl.PostAction`、`client-mod:client.action.PostPromise`。不要把全局值当作跨服持久存储。

## 按键、事件和订阅

- [按键和改键](../../../../docs/key-sequences.md)。查 `keys/`、`server-plugin:effect.input.KeyBindings#compile`、`server-plugin:effect.input.KeyState`、`server-plugin:effect.EffectManager#input` 和 `server-plugin:event.ClientKeyEvent`。客户端从 `client-mod:client.effect.input.KeyGestures#press`、`client-mod:client.effect.input.KeyGestures#release`、`client-mod:client.effect.input.KeyProfile`、`client-mod:client.effect.input.KeyBindingScreen` 追到 `client-mod:client.effect.ClientEffects#releaseAll`。检验键鼠、修饰、序列顺序、短长按、点号 ID、失焦和转服。26.3 和 1.20.1 的原生键码不同。
- [客户端事件](../../../../docs/events.md)。`events/` 和 `server-plugin:effect.catalog.EventCatalog` 定义公开监听器。查 `common:common.network.ClientEventCommand`、`client-mod:client.effect.input.ClientEvents#fire`、`client-mod:client.effect.input.ClientEvents#control` 和 `client-mod:client.effect.input.ClientEvents#clear`。区分退订、取消在途动作、节流、防抖和卸载动作。附属入口 `server-plugin:api.EnginePlayer#emit`、`server-plugin:api.EnginePlayer#subscribe`、`server-plugin:api.EnginePlayer#cancelEvent`。
