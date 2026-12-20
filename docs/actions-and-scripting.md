# 动作与 Nashorn 脚本

GUI 动作分为服务端层和客户端层。服务端层由 NeigeItems `BaseActionManager` 编译，通过 `Action.eval(...)` 执行；客户端层由客户端 Mod 内置的客户端动作管理器编译，按处理器的线程要求执行。两层使用相同的字符串动作外形和 `js:` 结果语义，但执行环境和权限边界完全不同。

按名称和参数查[动作速查](action-reference.md)，按字段查[求值器与节点](expressions.md)。

## 1. 动作写法

界面根节点和组件都支持区分两端的动作。界面打开和关闭时触发下列配置，同一实例调整窗口大小不会再次触发打开动作。

```yaml
# 界面生命周期。
actions:
  # 由服务端执行。
  server:
    # 打开时记录业务事件。
    open: "gui-record: server-open"
  # 由客户端执行。
  client:
    # 本地初始化界面状态。
    open: "client-set-variable: tab first"
    # 关闭时记录本地事件。
    close: "client-record: screen-close"
```

原有 `actions.open` 和 `actions.close` 仍可使用。两种写法同时存在时，服务端优先读取对应的 `actions.server` 项。组件触发器也可以直接填写一个 Map 动作。只有客户端动作会随界面下发，服务端事件和 post 处理器留在服务端。需要提交字段、检查条件再给出回执时，参照[表单的请求与响应](gui-inputs.md#提交所选字段)。

最常见的字符串动作格式是：

```yaml
actions:
  click:
    - "tell: &a按钮被点击"
    - "sound: block.note_block.pling 1 1"
```

这种简写表示服务端动作。要让两端分别执行动作，请显式填写 `server` 和 `client`。

```yaml
actions:
  server:
    click:
      - "gui-record: server-click"
  client:
    click:
      - "client-set-variable: local-status clicked"
      - "js: neigeClientRecord(client, 'client-click'); true"
```

一般形式为：

```text
动作 ID: 内容
```

NeigeItems 会根据动作 ID 查找已注册处理器，并对内容执行它自己的节点解析规则。动作列表按顺序串行执行，遇到 `StopResult` 时停止后续动作。

## 2. JavaScript 动作

使用 `js:` 前缀。顶层 GUI 生命周期动作使用嵌套 `actions.open`/`actions.close`：

```yaml
actions:
  open:
    - "js: neigeGuiRecord(guiManager, player, 'open-js')"
  close:
    - "gui-record: closed"

components:
  action-button:
    type: button
    actions:
      click:
        - "js: guiManager.record(player, 'button-js'); guiManager.setVariable(player, 'status', 'clicked'); true"
```

NeigeItems 会把 JS 返回值转换成动作结果：

| JS 返回值 | 动作结果 |
| --- | --- |
| `null` | 成功，继续后续动作 |
| `true` | `SUCCESS` |
| `false` | `STOP` |
| `ActionResult` | 直接使用该结果 |
| `CompletableFuture` | 等待该 Future |
| 其他值 | 成功 |

## 3. 服务端 GUI 动作上下文

引擎为 GUI 动作创建 `ActionContext`，并额外提供以下参数：

| 名称 | 含义 |
| --- | --- |
| `player` | 当前玩家；由 NeigeItems 根据 caster 注入 |
| `target` | 当前动作 caster |
| `gui` | 当前 GUI ID |
| `action` | 当前动作名，例如 `click`、`change`、`open` |
| `value` | 客户端提交的值；按钮通常为空，文本框是输入文本 |
| `guiManager` | 引擎的 `GuiActionManager`，提供引擎的 GUI 方法 |

当前可直接从 JS 调用的 GUI 方法：

```javascript
guiManager.record(player, "marker");
guiManager.setVariable(player, "key", "value");
```

`record` 只写入内存事件队列；`setVariable` 更新当前玩家会话并发送客户端 `update` 消息。

## 4. 客户端 GUI 动作

客户端收到 GUI、按键或事件定义后编译动作。界面动作作用于当前实例，按键和事件动作使用各自会话的本地状态。客户端脚本可用的绑定如下。

| 名称 | 含义 |
| --- | --- |
| `client` | 客户端安全 API |
| `gui` | GUI ID |
| `component` | 触发组件 ID |
| `action` | 触发动作名，例如 `click`、`change` |
| `value` | 文本框提交的值；按钮通常为空 |
| `variables` | 执行脚本时的客户端变量快照 |
| `vars` | `variables` 的别名 |
| `global`、`glo` | 同一界面或按键会话的共享值 |
| `input`、`output` | 客户端动作中的请求与回调数据 |
| `player`、`target` | 同一位本地玩家的只读信息，尚未入服时为空 |
| `context` | 当前脚本的 gui、componentId、actionId、value、variables、global 和 client |

客户端 `ActionApi` 可以读写变量，切换可见性和勾选状态，按 ID 读写输入框，设置平移、缩放、旋转与透明度。还提供 `post`、`record` 和 `close`。以下调用来自客户端脚本。

```javascript
client.setVariable("local-status", "clicked");
client.setVisible("local-panel", false);
client.record("local-click");
client.getVariable("local-status");
```

客户端内置动作使用明确的 `client-` 前缀：

| 动作 | 示例 | 说明 |
| --- | --- | --- |
| `client-set-variable` | `"client-set-variable: key value"` | 写入客户端本地变量 |
| `client-show` | `"client-show: component-id"` | 显示组件 |
| `client-hide` | `"client-hide: component-id"` | 隐藏组件 |
| `client-toggle` | `"client-toggle: component-id"` | 切换组件可见性 |
| `client-record` | `"client-record: marker"` | 写入客户端测试事件 |
| `client-close` | `"client-close: "` | 只关闭本地 Screen |

客户端不能调用 Bukkit、Player、服务端 `GuiActionManager` 或服务端命令。客户端动作执行后，原有服务端层仍可独立收到同一个组件事件；因此本地变量和显隐变化不需要等待服务端往返，但业务权限和持久化仍必须放在服务端层。

### 客户端 JS 兼容性

客户端的 Action、Evaluator 和 Node 共用受限的 Nashorn。保留 ES5、`const`、`let`、客户端内置脚本库、动作中的 `client` 和 `post(...).then(...)` 回调。服务端 NeigeItems JS 不受此限制。

| 原用法 | 客户端调整方式 |
| --- | --- |
| `Java.type`、`Packages`、`JavaImporter` 和 Java 包全局对象 | 使用标准 JS 的字符串、数组、对象和 Math，或调用已注册的引擎动作 |
| `load`、`loadWithNewGlobal`、宿主输入、退出或 Nashorn 专用语法扩展 | 将逻辑写进公开的配置动作或可信 Mod 内置库。客户端脚本不能自行载入外部脚本 |
| 直接使用 Minecraft 玩家、界面、脚本引擎或动作作用域对象 | 对本地玩家使用只读信息，对界面使用 `client` 方法。读取动作参数可用 `context.componentId`、`context.actionId`、`context.value` 等 |

玩家信息接受与 [player 节点](gui-schema.md) 相同的键。例如 `player.get("main-hand")` 和 `target.get("food-level")` 返回字符串，未知键返回 null。常用的 `player.health`、`player.getHealth()`、`player.getMaxHealth()`、`player.getX()`、`player.isAlive()`、`player.getName().getString()` 和 `player.getStringUUID()` 也可继续读取。脚本无法通过引擎提供的 `getScreen()` 或 `getScope()` 访问内部对象。

仅连接可信服务器并安装可信 Mod。引擎使用 Nashorn 的 [ClassFilter](https://docs.oracle.com/en/java/javase/11/nashorn/nashorn-java-api.html) 和 `--no-java` 限制类型访问，并关闭外部加载入口。这些限制不构成完整沙箱，不能限制脚本占用的 CPU、内存，也无法约束其他 Mod 主动暴露的对象。新增脚本接口时仅提供必要的数据与操作。

## 5. 引擎注册的服务端动作

`GuiActionManager` 额外注册下列动作。

| 动作 | 示例 | 说明 |
| --- | --- | --- |
| `gui-record` | `"gui-record: button-click"` | 记录一个事件标记 |
| `close` | `"close: "` | 关闭当前玩家 GUI |
| `set-output` | `"set-output: result ok"` | 设置 post 字符串返回值 |
| `set-output-int`、`set-output-long`、`set-output-double` | `"set-output-int: count 2"` | 写入指定数值类型，转换失败保留字符串 |

`server-plugin/src/main/resources/JavaScriptLib/lib.js` 还提供：

```javascript
neigeGuiRecord(guiManager, player, "marker");
```

它只是 `guiManager.record(...)` 的小型脚本封装，返回 `true`。

NeigeItems 的内置动作也可以直接使用，例如 `tell`、`actionbar`、`sound`、`command`、`console`、`condition` 和 `repeat`。具体动作是否可异步运行，以当前 NeigeItems 版本的动作注册信息为准。

## 6. JS 语法约定

Nashorn 脚本在共享 ScriptEngine 中执行。遵守以下规则：

- 基础语法按 ES5 编写。
- 只允许使用 `const` 和 `let` 这两个 ES6 声明形式。
- 禁止 `var`、箭头函数、模板字符串、解构、展开运算符和 `for...of`。
- 只要声明了局部变量，就使用 IIFE 隔离全局 ScriptEngine 作用域。

推荐写法：

```yaml
actions:
  click:
    - >-
      js: (function() {
        const next = "clicked";
        guiManager.setVariable(player, "status", next);
        return true;
      })()
```

纯表达式不需要 IIFE：

```yaml
- "js: player.health > 10"
```

## 7. 线程语义

服务端动作线程由 NeigeItems 的 `Action` 和处理器标记决定。引擎只负责把 GUI 事件送入动作系统，不在每个动作内部强制切换线程。客户端默认按上下文顺序执行。`async` 上下文中的异步安全动作可以交给执行器，依赖游戏线程的动作仍回到客户端线程。延迟与 post 分别等待定时结果和回包，不应阻塞游戏线程。

当前自定义动作的注册标记是：

- `gui-record`：异步安全，可以由动作系统在合适的异步上下文执行。
- `close`：标记为非异步安全；由 NeigeItems 动作系统安排到它要求的线程。

扩展动作时，不要在动作内部无条件调用 Bukkit 主线程调度器，也不要为了“兼容 Folia”把整个动作链粗暴切到一个线程。应先标明动作是否能在其他线程执行，让 NeigeItems 根据动作链和 `ActionContext` 处理调度。

## 8. 动作编译和 reload

GUI 文件加载时，以下内容会提前编译：

- `actions.server.open` / `actions.server.close`，也支持 `actions.open` / `actions.close` 和扁平的 `open-actions` / `close-actions`
- 本界面 `post` 处理器的条件、允许动作和拒绝动作
- 每个组件的服务端 `actions`
- 每个组件的客户端 `actions.client` 数据由服务端准备，真正的本地动作由客户端收到后编译

因此，服务端运行时不会反复解析同一个 YAML 动作。服务端 reload 会重建服务端动作；客户端在收到新的 GUI 描述时编译客户端动作。客户端 Mod 将用户指定的 `relocated-nashorn-15.4.jar` 原 JAR 内嵌到自身包中，并在独立的非命名类加载器中使用它。语法错误会记录客户端事件并停止当前客户端动作链，不会授予客户端服务端权限。

## 9. 安全边界

客户端提交的 `component`、`action` 和 `value` 都是不可信输入。服务端当前只会在以下条件同时满足时执行组件动作：

1. 玩家有当前 GUI 会话；
2. 客户端提交的 GUI 或投影 ID 与非空的 `session` 同时对应这个玩家的活动实例；
3. 组件 ID 存在于当前 GUI；
4. 动作名存在于该组件的已编译动作 Map。

业务插件仍应在动作中检查权限、状态、物品和金额，不能把客户端传来的文本或组件 ID 当作业务授权。
