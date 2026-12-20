# 服务端变量与节点

同一套参数树可以分别暴露成服务端 NeigeItems 节点，或注册为 PlaceholderAPI 变量。数据只留在服务器。玩家本地显示相同结果时，可用[界面变量](gui-sync.md)回写，或为不涉及权限的计算配置独立的[客户端节点](client-nodes.md)。

## 启用方式

首次启动创建 `plugins/NeigeEngine/server-nodes/example.yml` 和 `plugins/NeigeEngine/papi/example.yml`。分别打开示例里的 `enabled`，执行 `/neigeengine reload`。两类定义都只留在服务端，可以在各自的子目录里放多个 `.yml` 或 `.yaml` 文件。顶层键是标识，同一目录树内不得重复。自建配置不写 `enabled` 时默认开启。

| 调用方 | 调用示例 | 返回值 |
| --- | --- | --- |
| NeigeItems 或 NeigeEngine 服务端动作 | `<necalc::double_3>` | `6` |
| 任意使用 PlaceholderAPI 的插件 | `%necalc_d_3%` | `6` |
| 省略数值 | `<necalc::d>` | `2` |
| 无参数 | `<necalc::>` | 请输入操作 |
| 数量超界 | `%necalc_double_100%` | 数量无效 |

节点标识使用小写英文、数字、短横线或下划线。PAPI 变量标识不允许下划线，另可填写 `author` 和 `version`。两类标识彼此独立，可以同名。服务器缺少 PlaceholderAPI 时，节点仍然生效，启用的 PAPI 定义会产生一次提示。安装兼容插件后重启服务端。

## 参数树与求值器

参数部分按下划线分隔，`a\_b` 表示一个参数 `a_b`。每一层可以有一个 `argument`，或用 `literals` 给出若干固定分支。每个分支的 `key` 是结果名，`names` 是字面量别名列表，省略时使用 `key`。同一路径中的键请避开已有名字、生成的成功标志和内置键。

| 配置项 | 作用 |
| --- | --- |
| `type` | `string`、`integer`、`long`、`float`、`double` 或 `boolean` |
| `min`、`max` | 数值上下界，包含边界 |
| `min-length`、`max-length`、`read-all` | 字符串长度限制，开启 `read-all` 时保留剩余原文 |
| `default` | 省略该参数时的值，仍须满足类型和范围 |
| `value` | 执行到该节点时使用的 NeigeItems 字符串 Evaluator |
| `fail-value` | 当前参数解析失败时使用的 Evaluator |
| `default-value` | 根配置的兜底 Evaluator，未配置且没有匹配分支时返回空引用，交给调用方处理 |

每次加载用 Colonel 建一次参数树，预先编译所有结果。用 `raw: 固定文本` 返回原文，用 `<op>/<amount>` 展开节点，用 `js: String(global.amount * 2)` 计算结果。内置 `identifier` 是标识，`params` 是整段参数原文，`nextParam` 是下一段未使用的参数。每个已解析的键另有 `键名_success`。JS 中统一用 `global.键名` 读取。

执行时复制调用方的 global 和参数表，保留执行者，填入本次参数。复制只隔离表本身，嵌套对象仍是共享引用。循环调用同一个定义或深度超过 32 时，当前分支返回空字符串。服务端脚本仅供可信管理员配置，调用者传入的参数不能直接拼成脚本。PAPI 在非玩家所属线程请求在线玩家变量时不会向脚本提供在线玩家，依赖玩家的求值应由调用端安排在玩家线程。

## 重载与限制

`enabled` 请使用不带引号的布尔值。数值上下界必须有限，数值和长度下限不得大于上限。参数树末级需要 `value`，仅根节点可单独使用 `default-value`。这些规则同样适用于[客户端节点](client-nodes.md)。

同一标识重载时直接切换求值定义。删掉配置或设置 `enabled: false` 后再重载，两个动作管理器或 PAPI 中对应注册都会移除。遇到重复定义、参数类型错误或注册冲突时保留上一批。注销只移除仍由引擎持有的对象，避免误删其他插件的注册。

当前 NeigeItems 公开接口没有成对的实例注册和注销方法。启用自定义节点时，插件检查两个动作管理器的 `BaseActionManager.nodeParsers` 均为并发映射后按实例注册，无需写入全局别名表。若 NeigeItems 更改该字段或不允许访问，启用会失败并提示原因。未启用时不会访问该字段。

使用前请确认 PlaceholderAPI 支持目标后端。2.11.6 的插件描述没有声明 Folia 支持，它还会按数字解析 Paper 版本的第三段，可能无法识别 `26.3.build.277-stable`。部署时请选择能直接识别服务器版本的构件。
