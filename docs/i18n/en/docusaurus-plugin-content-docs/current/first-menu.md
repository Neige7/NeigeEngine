# Your first menu

Use a label, a button and one variable to check both sides of a click. The client changes the label and the server sends a chat message. Watch each separately to isolate problems.

## Create a screen

Create `plugins/NeigeEngine/gui/welcome-demo.yml` on the backend. Use a unique screen ID. This example requires no templates, resource packs or stored items. Its Chinese display strings match the screenshots.

```yaml
# Screen ID used by the open command.
id: welcome-demo
# Window title.
title: "旅行手册"
# Width in GUI pixels.
width: 220
# Height.
height: 108
# Dark background.
background-color: -15392729
# Initial values for each new session.
variables:
  # Prompt.
  hint: "请点击下方按钮"
# Unique component IDs within this screen.
components:
  # Display status.
  message:
    # Text label.
    type: label
    # Left offset.
    x: 16
    # Top offset.
    y: 26
    # Read the screen variable.
    text: "<hint>"
    # White text.
    color: -1
  # Click target.
  confirm:
    # Standard button.
    type: button
    # Left edge.
    x: 16
    # Top edge.
    y: 56
    # Button width.
    width: 188
    # Button height.
    height: 24
    # Dark teal for contrast.
    color: -16748954
    # Brighten on hover.
    hover-color: -16743304
    # Button caption.
    text: "确认"
    # Separate client feedback and server actions.
    actions:
      # Change only the local display.
      client:
        # The first space separates name and value.
        click: "client-set-variable: hint 已在本地点击"
      # Process the interaction on the server.
      server:
        # Send a NeigeItems message.
        click: "tell: &a服务器收到了确认"
```

## Check both sides

1. Run `neigeengine reload` in the backend console. If the old configuration was retained, fix the file reported in the log.
2. Join with the matching mod. Enter `/neigeengine open welcome-demo`. The prompt at the top asks you to click the button below.
3. Left-click **确认** (Confirm). The label changes to **已在本地点击** (Clicked locally). Look for a green acknowledgment in the lower left. Close the menu if it hides chat.
4. Reopen the menu. The prompt resets because local variables belong to the session. Use [named slots](storage.md) to persist items and keep authoritative data on the server.

Both images show this configuration on **Forge 1.20.1 at GUI scale 2**.

![Travel guide with the initial prompt](../../../../images/first-menu.png)

The client changes the white label. The server sends the green text.

![After clicking, the acknowledgment appears in the lower left](../../../../images/first-menu-clicked.png)

| Symptom | Check first |
| --- | --- |
| Unknown screen | File directly under `gui/`, matching ID and last reload result |
| Button appears but label stays the same | Nesting of `actions.client.click`, spelling of `hint` and overlapping components |
| Local change without chat | Reopen the latest session and check `actions.server.click`, NeigeItems and server action logs |
| Stops working on a backend switch | Destination plugin and configuration, Velocity channel registration |

**Client feedback cannot confirm a transaction.** Recheck player, inventory and conditions on the server. Use [post](gui-inputs.md#submit-selected-fields) or [session-specific updates](gui-sync.md) for server responses.

## Extend the menu

- Open `/neigeengine open input-form` for a [message preview](../../../../../server-plugin/src/main/resources/gui/input-form.yml) with multiple fields collected by component ID. See [forms](gui-inputs.md).
- For rows of options combine the [shared button](../../../../../server-plugin/src/main/resources/component-templates/example.yml) and [scrolling grid](../../../../../server-plugin/src/main/resources/gui/layout-test.yml). `<prop::caption>` expands at load time. `<hint>` resolves in the player's session.
- Reuse the component tree in a [HUD or world panel](overlays.md) for a persistent display. Use [tooltip rules](tooltips.md) for hovered items.
