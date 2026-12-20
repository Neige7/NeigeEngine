# 客户端自定义节点

将可以公开的计算逻辑放进 `client-nodes/`，玩家的 Mod 可在界面和本地动作中调用。只允许服务器知道的逻辑应写在[服务端节点](variables.md)。节点和求值器的区别见[表达式](expressions.md)。

## 快速使用

在 `plugins/NeigeEngine/client-nodes/` 或任意子目录新建 `.yml` 或 `.yaml`。每个文件可以有多个顶层节点。启动时只在目录不存在时生成[关闭的示例](../server-plugin/src/main/resources/client-nodes/example.yml)。例如将示例的 `enabled` 改为 `true`，执行 `/neigeengine reload`，即可在客户端文本里使用 `<necalc::double_3>`，计算结果为 6。`<necalc::d_100>` 触发参数错误提示，`<necalc::unknown>` 使用根部的 `default-value`。

以下例子可以单独保存至 `client-nodes/town/title.yml`。

```yaml
# 计算主城积分对应的称号文本。
town-rank:
  # 取得玩家当前积分，调用方式为 <town-rank::15>。
  argument:
    # 本次调用中存储积分的名称。
    key: score
    # 只接受整数。
    type: integer
    # 允许的最低积分。
    min: 0
    # 未通过校验时给出的文本。
    fail-value: "未知积分"
    # 参数可以直接写成 <score>。
    value: "主城积分 <score>"
```

在现有 GUI 组件中使用这段配置。节点也可以嵌套，先解析里面的节点。

```yaml
# 显示两倍积分，需要同时启用 necalc 示例。
text: "<town-rank::<necalc::d_15>>"
# 以相同的表达式语法通过动作更新客户端变量。
actions:
  # 只在客户端解析。
  client:
    # 点击时写入变量 rank。
    click: "client-set-variable: rank <town-rank::15>"
```

## 参数与求值

- 顶层 ID 使用小写英文字母开头，后续可用小写字母、数字、下划线和短横线，最长 64 字符。不能覆盖内置节点或其别名。省略 `enabled` 则启用，最多 128 个启用节点。访问无参节点使用 `<id::>`，`<id>` 仍查界面私有节点或变量。
- 参数以 `_` 分隔。`\_` 表示普通下划线。每层可写一个 `argument` 读取一个参数，或者用 `literals` 列举多条固定词分支。固定词提供 `key`，可用 `names` 声明多个别名。可继续嵌套，最多 16 层。参数名在单条路径中必须唯一。
- `argument.type` 可选 `string`、`boolean`、`integer`、`long`、`float`、`double`。字符串可用 `min-length`、`max-length` 和 `read-all`。数值可用 `min`、`max`。`default` 设置缺省参数，`fail-value` 处理参数校验失败，根级 `default-value` 是未匹配时的兜底。
- `value`、`default-value` 和 `fail-value` 由客户端 EvaluatorFactory 预编译，支持文本模板、`raw: `、`js: ` 和已有客户端求值器。`key: score` 对应 `<score>` 和 `global.score`。`score_success` 记录参数是否匹配成功。`identifier`、`params` 和 `nextParam` 提供节点 ID、原始参数和下一段参数。调用方界面的变量仍可读取。本次节点使用独立的 `global` 和私有节点缓存，参数优先于同名界面私有值。
- 递归引用或超过 16 层连续调用时，保留本次未展开的节点并记录 `client-node-cycle`。刷新配置会更新已打开界面和 HUD 的求值缓存，包括手动刷新模式。断开、撤回和切服后清除旧定义。

## 发布和升级

这里是下发给玩家的公开数据。只填写可公开的界面逻辑，权限检查和实际业务处理保留在服务端。服务端预检名称、字段和参数树，错误时保留上一次整套配置。脚本在客户端编译。若一组定义中的直接 JS 求值器无法编译，客户端放弃本批自定义节点，内置节点保持可用。

客户端报告 `CLIENT_NODES` 能力位 `1048576` 时服务端才会附加启用的节点。没有 `client-nodes` 字段时，客户端保持内置节点行为，未识别的即时节点按原文本显示。混用版本时请为不支持的玩家准备不依赖这类节点的界面。

客户端状态 `neige-effects.client-nodes` 记录本批成功加载的个数。
