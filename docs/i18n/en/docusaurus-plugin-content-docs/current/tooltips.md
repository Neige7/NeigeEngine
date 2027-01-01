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

## Items without lore

On 26.3 use a client that supports item nodes. Check that `field-map` and `map-tip` are unused. Save a copy of any existing configuration and keep its rules. An earlier matching rule can take the test item.

Add this top-level rule to `plugins/NeigeEngine/tooltips/map.yml` on the backend.

```yaml
# Unique rule ID in the tooltips directory tree.
field-map:
  # Use the screen defined below.
  gui: map-tip
  # Filter items in this rule.
  item-condition:
    # Match from the root of the item’s custom data.
    nbt:
      # Separate keys with backticks and require kind to equal map.
      'item`ui`kind': 'equals: map'
```

Create `plugins/NeigeEngine/gui/map-tip.yml` on the backend. If another screen uses that file, choose a free filename and keep the `id` below.

```yaml
# Match the gui field in the rule.
id: map-tip
# Panel width.
width: 170
# Reserve 28 for the title and padding, then add 10 per entry.
height: '<calc::28+10*<nbt::item.ui.lines|size>>'
# Read the title from the custom data component.
title: '<data::minecraft:custom_data.item.ui.title>'
# Use an opaque background.
background-color: -15392729
# Components to display in the tooltip.
components:
  # Display the whole list in one label.
  lines:
    # Render text.
    type: label
    # Inset 8 from the left edge.
    x: 8
    # Start below the title.
    y: 18
    # Leave 8 on each side.
    width: 154
    # Align left and enable multiline layout.
    align: left
    # Single quotes preserve \n so the node joins entries with line breaks.
    text: '<nbt:item.ui.lines|join=\n>'
```

### Reload and verify

Save both files, run `/neigeengine reload` and check for `NeigeEngine reloaded`. If the reload fails, check the backend log. The `/neigeengine resources reload` command only refreshes resources and skips these definitions.

Run the following command as a player with permission on a 26.3 test client.

```text
/give @s minecraft:paper[minecraft:custom_data={item:{ui:{kind:"map",title:"雪原",lines:["北门","North gate"],stats:[{label:"风速"}]}}}]
```

1. Hover over the paper in your inventory. Expect the title “雪原” (Snowfield) followed by “北门” and “North gate” on separate lines. Panel height is `28 + 10 × 2 = 48`.
2. Change `lines` to `[]` in the command and give yourself a second sheet. Hover over each in turn. The empty list leaves just the title at height `28`. The original sheet should still show both lines.
3. Hover over plain paper without custom data. It skips `field-map`. Other rules, an item ID mapping or a `*` mapping can still supply a tooltip.

### Node usage and compatibility

- `<nbt::item.ui.stats[0].label>` returns “风速” (Wind). `<nbt:item.ui.note|Unknown>` displays “Unknown” for a missing field. Empty strings and lists are present values. `|size` counts entries and `|join=, ` joins with a comma and a space.
- `<data:minecraft:custom_name>` reads the encoded component. Dots and slashes separate keys. A full component ID takes precedence. Use explicit separators as in `` <data::minecraft:custom_data`item`ui`title> `` to keep dots inside keys. A backslash quotes the next character, as in `<nbt::item.ui.a\.b>`.
- Prefer double colons. A private section or variable overrides the single-colon shorthand. Item text is terminal. Only the locally computed `|size` is intended for formulas. Outside tooltip rendering, or for invalid paths and unsynchronized fields, nodes return the default or an empty string.
- Update the client to enable these nodes. The wire format and matching syntax are unchanged. On 1.20.1 only raw tags and the [existing component mappings](compatibility-1201.md) are available. The command above targets 26.3.
- `<nbt::>` and `<data::>` return an empty string without a path. In a screen or tooltip, `<gui::width>` needs only the property name. A missing property in `<gui::>` or a missing variable name in `<gui::variable>` leaves the node text unresolved. Keyboard actions have no GUI, so avoid relying on these queries in a key session.

### Undo the example

Remove the added `field-map` entry from `plugins/NeigeEngine/tooltips/map.yml` and remove only the screen file you created (`plugins/NeigeEngine/gui/map-tip.yml` or the alternate path you chose). Remove an empty rule file only if you created it for this example. Restore existing content and preserve other rules. Run `/neigeengine reload` again, confirm success and check that both test sheets use their previous tooltip behavior.
