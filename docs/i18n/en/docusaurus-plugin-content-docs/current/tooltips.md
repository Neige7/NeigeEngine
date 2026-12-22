# Custom item tooltips

A rule selects an item and a GUI draws the tooltip. Choose meaningful rule IDs. See the [bundled rules](../../../../../server-plugin/src/main/resources/tooltips/example.yml) and [screen](../../../../../server-plugin/src/main/resources/gui/item-tooltip.yml). On fresh installations `diamond` matches both diamonds and emeralds.

## Match a named item

Create `tooltips/quest.yml`. The rule spans materials. Try a renamed stick to avoid the default gem rule.

```yaml
# Unique rule ID.
quest-pass:
  # Screen below.
  gui: pass-tip
  # Inline filter.
  item-condition:
    # Ignore colors, bold and strikethrough.
    ignore-color: true
    # Match the pass text in the name.
    name: "contains: 通行证"
```

Create `gui/pass-tip.yml` with labels available on both versions.

```yaml
# Screen referenced by gui.
id: pass-tip
# Blank title to avoid overlap.
title: ""
# Width.
width: 160
# Height.
height: 46
# Opaque panel.
background-color: -15392729
# Display only.
components:
  # Actual name.
  name:
    # Label.
    type: label
    # Left margin.
    x: 8
    # Top margin.
    y: 9
    # Injected item name.
    text: "<tooltip-name>"
    # Yellow.
    color: -256
  # Stack quantity.
  amount:
    # Label.
    type: label
    # Align with first line.
    x: 8
    # Second line Y.
    y: 26
    # Injected count.
    text: "副本入口 · 持有 <tooltip-count> 张"
    # White.
    color: -1
```

The definition ID is `pass-tip`. The transmitted screen ID is `tooltip:quest-pass`, using the matched rule. Omitting `title` displays the definition ID. Use an empty string to reserve the first line for the name.

After reload hover over a stick named “通行证” and an ordinary stick. Only the first should show two lines. Check clipping near the bottom right.

## Conditions and conflicts

| Need | Configuration |
| --- | --- |
| One-off filter | Complete `item-condition` map |
| Shared filter | Define in `item-conditions/` and use `rule: diamond` |
| Combined | Add `rule: "this && rare-tag && !stone-custom"` alongside `item-condition`. `this` refers to that inline condition. |

Provide at least one. Reference the inline test explicitly when combining. **First match wins** by path then entry order. Test overlap with an item matching both. Start with arbitrary entry IDs, without `mappings` or material keys. See [item matching](item-matching-audit.md).

## Available values

- `<tooltip-item>`, `<tooltip-name>`, `<tooltip-count>` give registry ID, display name and count.
- Use `tooltip-x`, `tooltip-y`, `tooltip-width`, `tooltip-height`, `screen-width`, `screen-height` or aliases `tipX`, `tipY`, `tipW`, `tipH`. Components start at the adjusted top left. Tooltips can flip left or above near edges.
- Hover has no server click session. Use a [session screen](first-menu.md) or server gameplay for rewards and item changes. Name matching cannot authenticate an item.

## Show the hovered stack

Add this entry under the tooltip's `components`. Setting `item` directly to `"<tooltip-item>"` draws the hovered stack with its arrow color, custom model data and other item properties.

```yaml
# Show the hovered stack.
icon:
  # Item component.
  type: item
  # Leave room for text on the left.
  x: 136
  # Top offset in pixels.
  y: 8
  # Icon width.
  width: 16
  # Icon height.
  height: 16
  # Refer directly to the hovered stack.
  item: "<tooltip-item>"
  # Display the actual inventory count.
  count: "<tooltip-count>"
```

Setting `count: 2` changes only the displayed count. The inventory stack stays intact. A fixed `item: minecraft:tipped_arrow` draws an ordinary tipped arrow even when the hovered one is dyed. Other expressions returning a registry ID also draw an ordinary item.

Keep the pointer still and replace the stack in the same slot. A name or count change refreshes cached values before the next layout. Changing just the color also updates the icon. Update the client mod on both game versions.

On Forge 1.20.1, tooltips draw above inventory icons and stack counts. To check the drawing order, give the tooltip an opaque background and let it cover an occupied neighboring slot. The icon and count beneath it should disappear.
