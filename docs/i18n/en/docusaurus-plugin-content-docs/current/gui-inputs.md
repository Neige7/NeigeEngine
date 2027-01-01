# Forms and multiline editing

Creating `plugins/NeigeEngine/gui/` for the first time installs the [message preview](../../../../../server-plugin/src/main/resources/gui/input-form.yml). Existing directories, even empty ones, are left alone. Extract `gui/input-form.yml` from the server JAR if needed. Check filename and ID conflicts, rename the example and its `id` to preserve existing files, then run `/neigeengine reload`.

Use `/neigeengine open input-form` with the actual ID. Enter a subject and body and click **提交预览** (Submit preview). The server validates both and replies only to the sender with the text and result. It neither saves nor broadcasts messages.

## Editing

| Component | Editor | Default limit |
| --- | --- | --- |
| `input`, `textbox`, `7` | Native single-line EditBox | 32 |
| `textarea` | Wrapped text, Enter for newlines, wheel scrolling | 1024 |

- `max-length` accepts integers 1–4096 in UTF-16 code units. A supplementary character takes two units. Wrapping costs nothing. A newline costs one.
- Click to focus, drag or Shift+arrow to select. Tab and Shift+Tab follow declaration order. Number keys type while focused.
- `interact: false` makes a field read-only. Focus traversal skips read-only, hidden, zero-size or fully clipped fields. Nested visibility intersects window and ancestor viewports. Partly visible fields accept Tab and clicks on visible areas. Scrolling entirely away drops focus but keeps drafts. Hit tests use unanimated layout rectangles.
- `text` initializes from literals or nodes. Server synchronization refills only when evaluated text changes. Focus, resize and ordinary refresh preserve drafts. Reopening creates a new session.
- Only normal screens accept keyboard input. HUDs, world panels and vanilla decorations do not. Multiple fields, `textarea` or a custom `max-length` require `GUI_INPUTS`. An older client can use a basic single field. Unsupported forms keep the old screen and prompt for an update.

## Read and write by ID

| Expression or action | Behavior |
| --- | --- |
| `<gui::input_subject>` | Current subject |
| `<component::body_value>`, `<component::body_text>` | Current body |
| `<gui::input_panel$body>` | Nested field by full ID |
| `<gui::focused-input>` | Focused ID or empty string |
| `<gui::input>` | Single field, or focused field when several exist. Empty without focus in a multi-field form |
| `client-set-input: subject 新标题` | Write one field. Omit the value to clear it |
| `client.getInput("body")`, `client.setInput("body", "第一行\n第二行")` | Read and write the body in client JS |

Player edits fire `change` with the full new text in `value`. Programmatic writes and server refills do not fire it again. Configure `actions.server.change` for per-edit uploads. New forms normally upload on explicit submission.

## Single-line Enter and editor styles

Test `title-preview` separately from the bundled `input-form.yml`. It sends only a subject. The server returns a status without storing the text.

1. Follow [setup](getting-started.md) in an isolated environment with a matching server plugin and client mod. Install the full NeigeItems 1.22.3 plugin and connect MySQLSaferModified 1.2.7 to a database on the backend. The NeigeItems build dependency cannot replace the full plugin. Both client mods include Nashorn 15.11.10.
2. Save the complete example below as `plugins/NeigeEngine/gui/title-preview.yml` on the server. If the filename or top-level `id` is taken, choose a free filename and ID for the example and use the new ID in the open command. Back up any existing form outside `gui/` before editing it.
3. As an administrator, run `/neigeengine reload`. After a successful reload, have the player close the old window and run `/neigeengine open title-preview`. Repeat the reload and reopen steps after every edit. If the reload fails, check the file, ID and field types. The previous GUI definitions may still be active.

The explicit `max-length` requires `GUI_INPUTS`. Older clients with that capability may still ignore the additional version 1 component values. Keep the submit button when adapting an existing form.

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

- Native borders and text colors remain the defaults. Both color fields accept integers, `#RRGGBB` or `#AARRGGBB`. The empty-field hint resolves nodes once. Its offset from the text origin uses GUI pixels, either `[x, y]` or `{x: 2, y: 0}`. Forge 1.20.1 keeps the native multiline background and text color.
- Read-only `length` and `remaining` follow the live draft in UTF-16 units. A newline costs one and `𠮷` costs two.

### Enter conditions and focus

`submit-on-enter` accepts a single client action or a list of actions. To add a condition or allow submission without focus, put **`condition`, `unfocused` and `actions` at the same level** under `components.draft.submit-on-enter`, as shown above. Omit `type` at that level. A `type: post` action ignores both `condition` and `unfocused` inside it. Even `condition: 'false'` there will let the request through. The server checks the top-level `post.preview.condition` separately.

- The client `condition` uses the existing action condition syntax. It can read GUI variables and `value`, which is trimmed when `trim-nonblank` is enabled. A failed check keeps the original draft. The example leaves `busy` unset, so the check passes by default. When adapting a form, manage this variable in the form and set it to the string `true` to block submission.
- By default only the focused single-line editor submits. Set `unfocused: true` to also allow a sole editor when nothing has focus. Hidden, fully clipped, read-only and composing editors cannot submit. Multiline Enter still inserts newlines. Release both Enter keys before submitting again.
- `trim-nonblank` and `clear-on-submit` default to false. The first strips surrounding whitespace and rejects blank drafts. Actions see the trimmed value after the guard passes. `clear-on-submit` clears at dispatch, before any server reply. Read input before delays. To keep rejected drafts, leave automatic clearing off and handle successful replies explicitly.
- Treat text as data in `post.input`. Never interpolate it into code or commands. Validate permissions, content, revision and duplicate requests on the server. Avoid password entry.

### Verification and rollback

1. Open `title-preview` and check the empty-field hint. Click the editor and enter `甲𠮷`. The counter should read `3 (+37)`. Press Enter. The field should clear, the counter should return to `0 (+40)` and the reply should show `OK`.
2. Enter only spaces and press Enter. The draft should stay and no request should go out. Enter a subject, click a blank area and press Enter. Again, nothing should be sent. Change only `unfocused` to `true`, reload and reopen. Repeat the focus-loss test. It should now submit. Adding a second editor should disable submission without focus again.
3. Restore the example and change only `submit-on-enter.condition` to the quoted string `'false'`. Reload and reopen. Enter a valid subject and press Enter. The draft should stay and no request should go out. Restore the client condition, change only `post.preview.condition` to `'false'`, reload, reopen and retry. The editor should clear before the reply shows `Invalid`. Restore the example after the test.
4. To roll back, close the preview and move only the new `title-preview.yml` out of `plugins/NeigeEngine/gui/`. If you edited an existing form, restore its backup. Run `/neigeengine reload` and confirm success. Verify that the removed preview ID no longer opens, or reopen the restored form and test its original submit button.

## Submit selected fields

Use `post` in the submit button's `actions.client.click`. Clicking removes focus, so specify component IDs.

```yaml
# Client request.
- type: post
  # Server handler on this screen.
  channel: preview
  # Only approved fields.
  input:
    # Request names can differ from IDs.
    subject: "<gui::input_subject>"
    # Keep actual newlines.
    body: "<component::body_value>"
  # Write the server response into a screen variable.
  handler:
    # Display via <gui::variable_status>.
    - "client-set-variable: status <output::status>"
```

The current session's `post.preview` reads `input.subject` and `input.body`. Validate permission, type, length and business rules independently on the server. Treat player text as data. Never interpolate it into executable scripts, commands or nodes that expand again.

Put the [example handler](../../../../../server-plugin/src/main/resources/gui/input-form.yml) alongside `variables` and `components`. A true `condition` runs `actions`, otherwise `deny`. Both set `status` for one callback.

```yaml
# Only accept requests from this session.
post:
  # Match the submit channel.
  preview:
    # Check types, content and length again.
    condition: 'typeof input.subject == "string" && typeof input.body == "string" && input.subject.trim().length > 0 && input.subject.length <= 40 && !/[\r\n]/.test(input.subject) && input.body.trim().length > 0 && input.body.length <= 1024'
    # Echo the original text without executing it.
    actions:
      # Read and write strings directly.
      - "js: output.put('subject', input.subject); output.put('body', input.body); true"
      # Return status to the sender.
      - "set-output: status 已收到标题与正文"
    # Keep drafts on validation failure.
    deny:
      # Share the status field.
      - "set-output: status 请检查标题与正文"
```

A blank body should keep the draft and request corrections. Two lines should produce an acknowledgment. Success includes `output.subject` and `output.body`. Denial omits both.

Variable writes synchronize before acknowledgment. Closing, replacing or reopening cancels the old callback. Handle cleanup and payment deduplication independently on the server. See [session timing](gui-sync.md).

## Verification

Run `./gradlew :common:test :client-mod:test :server-plugin:test` for constructors, wire compatibility, guards, clearing and key handling. In `title-preview`, hold Enter and press keypad Enter to check for a single request. Check focus loss, IME composition and switching screens with a held key.

Use the bundled `input-form` for the two-field checks below.

Check committed Chinese input, selection, newlines, focus, updates, ID-based callbacks, reopening and single fields. Test nested scrolling, read-only fields and focus loss at scales 1 and 2. Try subject lengths 40/41 and body lengths 1024/1025. Verify no per-character upload and an intact response. Committed text tests exclude OS input-method candidate selection.
