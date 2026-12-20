# Evaluators, conditions and nodes

Choose syntax by field. `condition`, `text` and `actions` have different readers.

| Goal | Mechanism | Example |
| --- | --- | --- |
| Click behavior | [Action](action-reference.md) | `"client-set-variable: tab home"` |
| Current label, position or color | Evaluator | `text: "Page <page>"` |
| Embed a value | Node | `<gui::input_subject>` |
| Authorize a player | Server NeigeItems Condition | `condition: "perm('town.enter')"` |
| Match an object | [Item](item-matching-audit.md) or [entity condition](entity-rules.md) | `rule: "this && diamond"` with inline `item-condition` for items |

## A dynamic label

In [your first menu](first-menu.md) keep `message.text` and the button actions. Replace `message.color` with this map. A boolean script in `condition` selects `then` (light green after click) or `else` (initial white). This decision is local.

```yaml
# Label color.
color:
  # Conditional evaluator.
  type: condition
  # Read hint.
  condition: "variables.hint == '已在本地点击'"
  # After click.
  then: -7405729
  # Initial white.
  else: -1
```

Test each branch with a constant first. If only text changes, check refresh policy, execution side and integer conversion for `color`. Authorize gameplay separately on the server.

## Value resolution

- Static numbers, booleans and convertible constants compile once. Strings with nodes expand at evaluation. `raw: <page>` preserves literal brackets.
- `js: expression` runs restricted Nashorn. Return the requested type. Omit `js: ` in condition fields. See [script bindings](actions-and-scripting.md).
- A list supplied to a scalar field returns the first non-null result, including 0, false or an empty string. List fields like `frames` evaluate every entry.
- Server template `<prop::caption>` must occupy the whole field. Use runtime `<caption>` to concatenate text.

### Structured evaluators

| `type` | Input and output |
| --- | --- |
| `condition` | Select `then` or `else` with boolean `condition` |
| `key` | Exact string `key` in `evaluators`, else `default-evaluator` |
| `contains` | Test `key` in `elements` for `contains-evaluator` or `default-evaluator` |
| `int-tree`, `double-tree` | Numeric `value` selects a threshold in `evaluators` by `action-type`, else `default-evaluator` |
| `weight` | Choose one positive-weight entry from `evaluators` with `weight` and `evaluator` |
| `condition-weight` | Also require the entry's `condition` at evaluation time |

`LOWER` (default) chooses the greatest key strictly below the input. `FLOOR` allows equality. `HIGHER` chooses the smallest strictly above. `CEILING` allows equality. For keys 0, 10, 20 and input 10 expect 0, 10, 20, 10 respectively. For a single random draw store the result at open rather than rerolling each frame.

```yaml
# Label with fallback below zero.
text:
  # Integer points.
  type: int-tree
  # Trees use value here and key in actions.
  value: "<points>"
  # Inclusive lower bound.
  action-type: FLOOR
  # Minimum points.
  evaluators:
    # Zero to nine.
    "0": 旅人
    # Ten to nineteen.
    "10": 向导
    # Twenty or more.
    "20": 领队
  # Unrated.
  default-evaluator: 未评级
```

Use this on another label at X=175, Y=26. Add `points: "10"` to `variables`. Click Confirm to turn the left text green and see the points tier on the right.

![Green feedback and points tier after confirmation](../../../../images/forge-int-tree.png)

**Forge 1.20.1** Values 9, 10/19, 20 and −1 show 旅人 (traveler), 向导 (guide), 领队 (leader) and 未评级 (unrated). The green chat response comes from the server.

## Node scope

`<key>` resolves private nodes or variables. `<var::key>` requests a variable explicitly. In `<node::arg_arg>` escape literal underscores as `\_`. Single-quote YAML to preserve backslashes. Nested nodes resolve inside out. `${key}` stays literal.

| Source | Use |
| --- | --- |
| `gui`, `component`, `original-screen` | Read [components](gui-schema.md), [inputs](gui-inputs.md) and [vanilla screens](native-gui.md). Aliases include `screen`, `gui-info`, `original`, `vanilla-screen` and `gui-component` |
| `player` | Read-only local player. Aliases `player-info` and `client-player`. May be absent during transfers or before joining |
| `amount`, `damage`, `item_id`, `type`, `lore_size`, `whole_lore` | Properties supplied by the current component, absent if unavailable |
| `input`, `output` | Current [post](gui-inputs.md#submit-selected-fields) input and response |
| `number`, `calculation`, `calc`, `fastcalc`, `chance`, `gaussian`, `weight` | Numbers, arithmetic, probability and weighted selection |
| `string`, `strings`, `string-list`, `repeat`, `join`, `regex`, `gradient`, `format` | Text, composition, formatting and color |
| `default`, `when`, `inherit`, `js`, `var` | Fallbacks, conditions, inheritance, restricted JS and variables. Define private nodes under `sections` as in the [bundled GUI](../../../../../server-plugin/src/main/resources/gui/agent-test.yml) |

Client names `check`, `data`, `lore`, `name`, `nbt` and `papi` report `client-node-unsupported`. Evaluate server values there and send authorized results through [variable updates](gui-sync.md) or post. Never execute arbitrary player-supplied PAPI expressions.

## Where to calculate

Enable `necalc` independently in [server-nodes](variables.md), [client-nodes](client-nodes.md) or [papi](../../../../../server-plugin/src/main/resources/papi/example.yml). Expect 6 from `<necalc::double_3>` and `%necalc_d_3%`. Check an out-of-range case on each side separately.

Authorize on the server. `condition` requires a nonempty script string returning a boolean. Keep frequent key, region, timer and block checks free of database queries and side effects. See [player conditions](server-configuration.md#player-conditions), [dynamic access](dynamic-access.md) and [timers](regions.md).
