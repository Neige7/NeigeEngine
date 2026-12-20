# 多输入框与多行编辑

首次创建 `plugins/NeigeEngine/gui/` 时会自动生成 [留言预览](../server-plugin/src/main/resources/gui/input-form.yml)。已有目录即使为空也不会补发这个表单。已有目录时，可用压缩软件从服务端插件 JAR 中提取 `gui/input-form.yml`，确认文件名和界面 ID 均未占用后放入上述目录，再执行 `/neigeengine reload`。遇到重名时请修改示例的文件名和顶层 `id`，保留原文件。

用 `/neigeengine open input-form` 打开示例，修改过 `id` 时请使用新 ID。输入标题和正文，点击“提交预览”。服务端检查两项内容，回复原文和结果，只回给当前提交人。这个示例不存储或广播留言。

## 编辑行为

| 组件类型 | 编辑方式 | 默认上限 |
| --- | --- | --- |
| `input`、`textbox`、`7` | 单行，使用原生 EditBox | 32 |
| `textarea` | 自动折行，回车插入换行，滚轮查看正文 | 1024 |

- `max-length` 可填 1 到 4096 的整数。沿用原生控件的 UTF-16 计数，常用汉字占一个单元，部分扩展汉字占两个。自动折行只影响显示，实际换行占一个单元。
- 鼠标点击切换焦点，拖动或按住 Shift 配合方向键选择文本。Tab 和 Shift+Tab 按组件声明顺序前进或后退。焦点在输入框中时，数字键写入文本。
- 输入框设置 `interact: false` 后只读。切换焦点时跳过只读、隐藏、零尺寸和完全被裁掉的框。嵌套滚动时以窗口和各层滚动视口的共同可见区域为准。部分可见时仍可按 Tab 进入，鼠标只能点可见部分。完全滚出时失焦，滚回来后草稿仍在。判断使用原布局矩形，未按旋转或缩放动画变换命中范围。
- `text` 设置初值，可含 Node。收到服务端变量同步时，只有 `text` 求值发生变化的框才重填。切换焦点、调整界面大小和普通变量刷新均保留草稿。关闭后重开使用新会话。
- 输入组件用于正常打开的 GUI。HUD、世界 GUI 和原版界面装饰不接管键盘。只支持单个输入框的客户端可打开基础表单。多个输入框、`textarea` 或指定 `max-length` 需要客户端支持 `GUI_INPUTS`。能力不足时服务端保留已有窗口，并提示玩家更新客户端。

## 按组件 ID 读写

| 入口 | 行为 |
| --- | --- |
| `<gui::input_subject>` | 获取 `subject` 的当前内容 |
| `<component::body_value>`、`<component::body_text>` | 获取 `body` 的当前内容 |
| `<gui::input_panel$body>` | 通过完整 ID 获取嵌套组件 |
| `<gui::focused-input>` | 返回焦点所在输入框的 ID，没有焦点时为空串 |
| `<gui::input>` | 只有一个输入框时返回其内容，多个框时返回焦点框内容，失焦后为空串 |
| `client-set-input: subject 新标题` | 只写入指定框，省略新值可清空 |
| `client.getInput("body")`、`client.setInput("body", "第一行\n第二行")` | 在客户端 JS 动作中读写正文 |

真实编辑触发相应组件的 `change` 动作，`value` 为修改后的全文。程序写值和服务端重填不会再次触发 `change`。需要每次修改都同步时，在对应组件配置 `actions.server.change`。新表单默认只在明确提交时上传内容。

## 提交所选字段

在提交按钮的 `actions.client.click` 中使用 `post`。点击按钮会使编辑框失焦，所以应明确填写组件 ID。

```yaml
# 使用客户端请求动作。
- type: post
  # 在当前界面查找对应的服务端处理器。
  channel: preview
  # 只发送允许用户提交的字段。
  input:
    # 请求键名可以与组件 ID 不同。
    subject: "<gui::input_subject>"
    # 正文保留真实换行符。
    body: "<component::body_value>"
  # 回包到达后，将服务端决定的提示写进界面变量。
  handler:
    # 用 <gui::variable_status> 的标签显示结果。
    - "client-set-variable: status <output::status>"
```

服务端在当前会话的 `post.preview` 中通过 `input.subject` 与 `input.body` 读取原文。客户端长度限制只改善编辑体验，服务端应独立检查权限、字段类型、长度和业务规则。玩家输入应作为数据处理，避免拼进脚本、命令或需要再次展开的节点。

把对应处理器放在 GUI 顶层，与 `variables`、`components` 平级。下面取自[随包留言示例](../server-plugin/src/main/resources/gui/input-form.yml)。`condition` 为真执行 `actions`，否则执行 `deny`。两条路径都设置 `status`，按钮的 `handler` 只需处理一次。

```yaml
# 只接收当前表单会话的请求。
post:
  # 与提交按钮的通道名一致。
  preview:
    # 服务端再次检查字段类型、内容和长度。
    condition: 'typeof input.subject == "string" && typeof input.body == "string" && input.subject.trim().length > 0 && input.subject.length <= 40 && !/[\r\n]/.test(input.subject) && input.body.trim().length > 0 && input.body.length <= 1024'
    # 将原文返回给提交人，不执行玩家填写的内容。
    actions:
      # 直接读写请求和回复中的字符串。
      - "js: output.put('subject', input.subject); output.put('body', input.body); true"
      # 返回显示给提交人的结果。
      - "set-output: status 已收到标题与正文"
    # 留空时保留草稿，提示补全。
    deny:
      # 错误信息与成功信息共用状态字段。
      - "set-output: status 请检查标题与正文"
```

输入空白正文时，表单应保留草稿并显示“请检查标题与正文”。填入两行后重试，提示应变成“已收到标题与正文”。如要读取成功时附带的原文，在客户端回调的 JS 中直接访问 `output.subject` 和 `output.body`。`deny` 没有返回这两个字段。

处理动作中修改了当前实例变量时，变量先同步，回执随后到达。等待期间关闭、替换或重新打开同名界面时，旧回调被取消，不能依赖它执行服务器清理。业务扣款等动作仍须独立防止重复提交。详见[会话与回执时序](gui-sync.md)。

## 验收

通过游戏内字符、按键和滚轮验证中文、选区、换行、切焦点、变量更新、按 ID 回执、重开和单个输入框。另以 1 倍、2 倍 GUI 比例检查嵌套滚动、只读和失焦行为。预览表单分别测试标题的 40/41 和正文的 1024/1025 个 UTF-16 单元，核对提交前无逐字同步、提交后原文完整返回。中文用例发送已提交的字符，未模拟系统输入法的候选词选择。
