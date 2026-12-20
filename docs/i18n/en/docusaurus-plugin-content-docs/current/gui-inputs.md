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

Check committed Chinese input, selection, newlines, focus, updates, ID-based callbacks, reopening and single fields. Test nested scrolling, read-only fields and focus loss at scales 1 and 2. Try subject lengths 40/41 and body lengths 1024/1025. Verify no per-character upload and an intact response. Committed text tests exclude OS input-method candidate selection.
