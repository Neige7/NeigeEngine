---
pagination_label: "Item matching and data components"
---

# Item matching and data components

Start with one matching stack and a control that differs in a single field. Check the client display with a [tooltip](tooltips.md), then test server acceptance with a [weapon](weapons.md) or [custom block](custom-blocks.md). Verify both even when they share a condition.

## Configuration

Put reusable conditions in YAML files or subdirectories under `plugins/NeigeEngine/item-conditions/`. Each top-level ID must be unique across the directory. IDs accept Chinese characters, periods and internal spaces. Use 1–128 characters with no surrounding whitespace, control characters or expression symbols `!&|()`. Top-level keys in `tooltips/`, `item-models/` and `weapons/` identify entries. Each automatic rule needs at least one of the following fields.

- `item-condition` alone takes a complete inline section and tests the current stack. Materials use uppercase Bukkit names such as `DIAMOND`. Omit the material to match names, lore, components or other fields independently.
- `rule` alone takes a named condition ID or expression. Operators in descending precedence are `!`, `&&`, `||`. Use parentheses to group terms.
- With both fields, `rule` decides. Refer to the inline condition as `this`. For example, `this || diamond` accepts either. An expression without `this` ignores the inline section.

This tooltip appears only for a stack of at least two diamonds or emeralds.

```yaml
# A single rule can match multiple materials.
stacked-gems:
  # Target GUI.
  gui: item-tooltip
  # Restrict the current stack size.
  item-condition:
    # At least two items.
    amount: ">=: 2"
  # The default diamond condition accepts both diamonds and emeralds.
  rule: "this && diamond"
```

An inline scalar like `item-condition: diamond`, missing conditions, unknown IDs, a bare `this` without an inline condition or invalid syntax abort the reload and preserve the previous definitions. Legacy tooltips under `mappings` and models with a top-level `material` allow string references, single `&` or `|` and a named condition called `this`. Rename that condition and update all references before switching to inline conditions.

### Validation and reuse

Loading validates all named conditions, including unused entries. Empty sections, `ignore-color` alone, unknown fields, invalid operators or regular expressions and duplicate lore indices reject the batch. Correct the logged entry and reload. Dynamic queries also check all references first. If `missing` is undefined, neither `!missing` nor `diamond || missing` matches, even with a diamond in hand.

All fields in a condition must pass. Text and numeric tests include `equals`, `contains`, `starts`, `ends`, `regex`, `length` and `>=`. Use raw operators such as `equals-raw` for literal `&`. Plain strings default to equality. Quote numbers and expressions containing colons. Nest `all`, `any`, `none`, `any-not` and `not` within fields. Lists can mix strings and sections. The server converts them to equivalent homogeneous lists for transmission.

The server validates fields when loading a named condition. Tooltips, models and weapons share the prepared condition. Rules short-circuit. Repeated IDs or `this` are evaluated at most once per expression evaluation. Results do not carry over to other stacks or evaluations. Expressions without repeated references allocate no result cache.

### Built-in examples

Use IDs from [item-conditions/example.yml](../../../../../server-plugin/src/main/resources/item-conditions/example.yml) directly in `rule`. Existing directories do not receive missing examples automatically.

| ID | Match |
| --- | --- |
| `diamond` | Diamond or emerald |
| `stone-custom` | Stone with Agent in its custom name and the specified text on any lore line |
| `rare-tag` | The custom data path ``neige`tier`` has length 4 and value `rare` |
| `trial-gear` | Single item, damage at most 20. Ignores formatting and combines name-or-lore, per-line, indexed and whole-lore checks |
| `morning-star` | Gold name “晨星” with the required rarity, custom model data and unbreakable state |

`name-or-lore` checks the custom name or any lore line. `lore` requires one matching line, `all-lore` every line. `index-lore` starts at 0 and accepts `-1` for the last line. Out-of-bounds indices fail. Indices must be integers. Only one of `1`, `01` and `+1` can occur in the same condition. `whole-lore` joins lines with newlines. All four lore-only tests fail on missing lore.

### Names, lore and vanilla components

Organize files in `item-conditions/` by purpose. Reference this condition from `tooltips/`, `item-models/` and `weapons/`.

```yaml
# Require the name, lore and all components.
colored-tool:
  # Formatting is preserved by default. For text only, set this to true and remove color codes below.
  ignore-color: false
  # Red name.
  name: "equals: &c工具"
  # Any line containing the given text.
  lore: "contains: 罕见"
  # Read 26.3 components by registry ID.
  components:
    # Persisted rarity value.
    'minecraft:rarity': "equals: rare"
    # Read the second float with a zero-based index.
    'minecraft:custom_model_data`floats`1': ">=: 7"
    # Check the first list element.
    'minecraft:custom_model_data`strings`0':
      # Require presence.
      exists: true
    # Unbreakable component.
    'minecraft:unbreakable':
      # Require absence.
      exists: false
```

`ignore-color` applies to `name`, `name-or-lore`, `lore`, `all-lore`, `index-lore` and `whole-lore` in the same condition. By default the engine reads the custom name and original lore, emitting changes in inherited color as `§0` through `§f`, RGB such as `§x§1§2§a§b§e§f` or `§r` for a reset. It preserves obfuscation `§k`, bold `§l`, strikethrough `§m`, underline `§n` and italics `§o`. Unchanged styles are emitted once. Changing color or clearing a style emits a color or reset followed by the remaining styles. Fonts, hover and click events are ignored.

26.3 walks components directly. 1.20.1 streams JSON from `display.Name` and `display.Lore` for text, translation arguments and formatting. Both share output logic. Plain mode concatenates text segments without styles, retaining literal characters. Formatting affects `equals`, `starts`, length and regex matches. Use `ignore-color: true` to compare text only.

Each side uses its vanilla default language table (usually en_us) and supports `%s`, `%1$s` and `%%`. Missing translations use `fallback`, then the key itself. Player language and resource packs do not select translations. Differences in language tables, server rewrites before sending and mod-specific content can produce different results. Unresolved selectors, key hints and other dynamic components contribute only their plain-text children.

On 26.3, `components` checks effective values including item-type defaults. Separate fields and indices with backticks. A backslash escapes the next character. Use `exists` alone with a boolean. Root presence checks read the component map directly. Other paths use the component's persistence Codec to generate NBT. Numbers use decimal text in their original type. The usual `all`, `any`, comparisons and regex operators apply. All paths must pass. Combine named conditions with `&&`, `||`, `!` and parentheses in `rule`. `nbt` reads `minecraft:custom_data` and shares the evaluation cache. Unknown component IDs fail. Components without a persistence Codec support root presence checks only. Avoid server-only components for client displays.

The batch index filters material, damage and count first, processes formatted and plain text separately, then reads paths for remaining candidates. Component caches last one evaluation and never span inventory updates. Tooltip material mappings travel separately from condition rules to avoid misinterpreting negation on older clients. Item models are filtered by [client capabilities](client-protocol.md#key-and-effect-negotiation). New rules require both component and expression support. Server checks still run.

## 1.20.1 equivalents

On 1.20.1 `nbt` reads raw tags and `components` uses [legacy tag mappings or intrinsic properties](compatibility-1201.md#matching-names-and-lore). Unsupported components always fail, including `exists: false`. The multi-value example above targets 26.3. 1.20.1 has one model number. Use the first entry on both versions as follows.

```yaml
# Both versions can read the first model number.
first-model:
  # Nested component path.
  components:
    # Separate levels with backticks and end with the index.
    'minecraft:custom_model_data`floats`0': ">=: 7"
```

## Troubleshooting

1. Remove broad tooltip or model rules that match first. Confirm plain names with `ignore-color: true`.
2. Add bold or strikethrough only to the second sample. Formatted matching should distinguish them. See the [cross-version examples](compatibility-1201.md#item-condition-examples).
3. Test present, missing and mistyped tags separately. Prefer stable leaf fields to relying on stringified object field order.
4. Compare `tooltip` and `model-rules` in automation and use `weapons` to check server decisions. Local previews cannot check values vanilla never synchronizes.
