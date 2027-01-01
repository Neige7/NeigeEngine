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

## 单行回车与输入样式

与随包的 `input-form.yml` 分开测试。下面的 `title-preview` 只发送标题，服务端只返回状态，不保存输入。

1. 按[安装说明](getting-started.md)在隔离环境中使用对应版本的服务端插件和客户端 Mod。后端需要 NeigeItems 1.22.3 完整插件和已接入数据库的 MySQLSaferModified 1.2.7。编译用的 NeigeItems 依赖包不能代替完整插件。两版客户端均内置 Nashorn 15.11.10。
2. 将下面的完整配置另存为服务端的 `plugins/NeigeEngine/gui/title-preview.yml`。文件名或顶层 `id` 已占用时，给示例另取未使用的文件名和 ID，后面的打开命令也用新 ID。修改已有表单前，把原文件备份到 `gui/` 目录外。
3. 管理员执行 `/neigeengine reload`。确认重载成功后，玩家关闭旧窗口并执行 `/neigeengine open title-preview`。每次修改示例后都要重载、关闭并重开。若重载报错，请先检查文件、ID 和字段类型，旧界面定义可能仍在使用。

示例指定了 `max-length`，要求客户端支持 `GUI_INPUTS`。支持该能力的旧客户端仍可能忽略版本 1 组件值中的新增字段。移植到已有表单时请保留原提交按钮。

```yaml
# 打开命令使用的唯一 ID / Unique ID for the open command
id: title-preview
# 窗口标题 / Window title
title: Preview
# 窗口宽度（GUI 像素） / Window width in GUI pixels
width: 220
# 窗口高度（GUI 像素） / Window height in GUI pixels
height: 96
# 本窗口的组件 / Components in this window
components:
  # 输入框 ID，供节点引用 / Editor ID used by nodes
  draft:
    # 单行原生输入框 / Native single-line editor
    type: input
    # 框左边距 / Editor left offset
    x: 12
    # 框上边距 / Editor top offset
    y: 28
    # 输入框宽度 / Editor width
    width: 196
    # 输入框高度 / Editor height
    height: 16
    # 最多 40 个 UTF-16 单元 / Limit in UTF-16 units
    max-length: 40
    # 隐藏原生边框 / Hide the native border
    bordered: false
    # 输入文字颜色 / Typed text color
    text-color: '#FFFFFF'
    # 空框提示 / Hint for an empty field
    placeholder: '输入标题 / Title'
    # 提示文字颜色 / Hint color
    placeholder-color: '#AAAAAA'
    # 相对文字起点的横纵偏移 / Hint offset from the text origin
    placeholder-offset: [2, 0]
    # 去掉首尾空白，空值不提交 / Trim and reject blanks
    trim-nonblank: true
    # 发起动作后清空 / Clear on dispatch
    clear-on-submit: true
    # 单行回车设置 / Single-line Enter settings
    submit-on-enter:
      # 只接受有焦点的输入 / Require focus
      unfocused: false
      # 忙碌时保留草稿 / Keep the draft while busy
      condition: 'client.getVariable("busy") != "true"'
      # 条件满足时执行的客户端动作 / Client actions when allowed
      actions:
        # 向当前界面发送请求 / Send a request for this GUI
        - type: post
          # 对应下方的 post.preview / Match post.preview below
          channel: preview
          # 只发送列出的字段 / Send only these fields
          input:
            # 按输入框 ID 读取标题 / Read the subject by editor ID
            subject: '<gui::input_draft>'
          # 收到回执后执行 / Run on reply
          handler:
            # 把状态写入界面变量 / Store the status in a GUI variable
            - 'client-set-variable: status <output::status>'
  # 计数组件 ID / Counter ID
  count:
    # 用标签显示字数 / Display counts in a label
    type: label
    # 计数左边距 / Counter left offset
    x: 12
    # 计数上边距 / Counter top offset
    y: 48
    # 已用和剩余单元数 / Used and remaining units
    text: '<component::draft_length> (+<component::draft_remaining>)'
  # 回执组件 ID / Reply label ID
  result:
    # 用标签显示结果 / Display the result in a label
    type: label
    # 结果左边距 / Result left offset
    x: 12
    # 结果上边距 / Result top offset
    y: 64
    # 读取回调写入的状态 / Read the status set by the callback
    text: '<gui::variable_status>'
# 本界面的服务端处理器 / Server handlers for this GUI
post:
  # 与请求通道同名 / Match the request channel
  preview:
    # 检查类型、非空、长度和换行 / Check type, content, length and line breaks
    condition: 'typeof input.subject == "string" && input.subject.trim().length > 0 && input.subject.length <= 40 && !/[\r\n]/.test(input.subject)'
    # 校验通过时执行 / Run on success
    actions:
      # 返回成功状态 / Return success
      - 'set-output: status OK'
    # 校验失败时执行 / Run on denial
    deny:
      # 返回拒绝状态 / Return rejection
      - 'set-output: status Invalid'
```

- 单行和多行均默认保留原生边框及字色。`text-color`、`placeholder-color` 接受整数、`#RRGGBB` 或 `#AARRGGBB`。空框才显示占位文本，偏移为相对文字起点的 GUI 像素，可写 `[x, y]` 或 `{x: 2, y: 0}`。占位文本只展开一次节点。Forge 1.20.1 多行框沿用原生底色和字色。
- `length`、`remaining` 为只读组件节点，按 UTF-16 单元显示当前长度和剩余容量。真实换行占一个单元，`𠮷` 占两个。编辑、重填或程序清空后重新求值。

### 回车条件和焦点

`submit-on-enter` 可以直接写一个客户端动作或动作列表。需要条件或失焦提交时，按示例在 `components.draft.submit-on-enter` 下将 **`condition`、`unfocused` 和 `actions` 放在同一层**，这一层不写 `type`。写进 `type: post` 动作的 `condition` 和 `unfocused` 会被忽略，即使写了 `condition: 'false'` 也无法阻止提交。服务端单独检查顶层的 `post.preview.condition`。

- 客户端 `condition` 使用现有动作条件字符串，可读 `value` 和界面变量。开启 `trim-nonblank` 后，`value` 已去掉首尾空白。条件不通过时保留原稿。示例没有设置 `busy`，默认允许提交。接入已有表单时，由表单维护该变量，值为字符串 `true` 时阻止提交。
- 默认仅有焦点的单行框可以提交。`unfocused: true` 仅在全页只有一个输入框且没有其他焦点时额外生效。隐藏、完全裁掉、只读、输入法预编辑和多行换行均不触发提交。主回车和小键盘回车全部松开后才能再次提交。
- `trim-nonblank` 和 `clear-on-submit` 默认关闭。前者去除首尾空白并拒绝空结果。条件通过后，动作能读到去除空白后的内容。后者在启动动作后清空，不等待服务端确认。请先读取字段，再执行延时动作。需要拒绝时保留草稿的表单应关闭自动清空，由回调决定。
- 玩家文本仅作为数据传给 `post.input`，不要拼接到脚本或命令里。接入业务时，请在服务端按当前会话校验权限、内容和版本，并拒绝重复请求。不要用普通输入框收集口令。

### 验证与回退

1. 打开 `title-preview`，确认空框显示提示。点击输入框并输入 `甲𠮷`，计数应为 `3 (+37)`。按回车后输入框清空，计数变为 `0 (+40)`，收到回执后显示 `OK`。
2. 只输入空格再按回车，草稿应保留且不发请求。在单行框中输入标题后点击空白处，再按回车也不应提交。只将 `unfocused` 改为 `true` 并重载、重开，重复失焦测试，此时应能提交。增加第二个输入框后，失焦提交应再次失效。
3. 恢复原示例，单独将 `submit-on-enter.condition` 改为带引号的 `'false'`，重载、重开。输入有效标题并按回车，原稿应保留且不发请求。恢复客户端条件，再单独把 `post.preview.condition` 改为 `'false'`，重载、重开并重试。此时输入框先清空，随后显示 `Invalid`。测试后恢复示例。
4. 回退时关闭预览，只把新增的 `title-preview.yml` 移出 `plugins/NeigeEngine/gui/`。若修改了已有表单，则还原备份。执行 `/neigeengine reload` 并确认成功。确认移出的预览 ID 无法再打开，或重新打开还原的表单，验证原按钮仍能提交。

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

开发时运行 `./gradlew :common:test :client-mod:test :server-plugin:test`。核对旧构造、版本 1 往返、条件、清空时序和双键去重。在 `title-preview` 中长按主回车并交错按小键盘回车，确认只收到一次请求。失焦、输入法选词、切屏后保持按键时不应误投。

下面的双输入框检查使用随包的 `input-form`。

通过游戏内字符、按键和滚轮验证中文、选区、换行、切焦点、变量更新、按 ID 回执、重开和单个输入框。另以 1 倍、2 倍 GUI 比例检查嵌套滚动、只读和失焦行为。预览表单分别测试标题的 40/41 和正文的 1024/1025 个 UTF-16 单元，核对提交前无逐字同步、提交后原文完整返回。中文用例发送已提交的字符，未模拟系统输入法的候选词选择。
