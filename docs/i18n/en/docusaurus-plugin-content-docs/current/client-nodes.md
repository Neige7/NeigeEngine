# Custom client nodes

Put public calculations in `client-nodes/` for menus and local actions. Keep private logic in [server nodes](variables.md). See [expressions](expressions.md) for node and evaluator syntax.

## Try it

Create `.yml` or `.yaml` files in `plugins/NeigeEngine/client-nodes/` or its subdirectories. Each can have several IDs. A missing directory receives a [disabled example](../../../../../server-plugin/src/main/resources/client-nodes/example.yml). Set `enabled: true` and run `/neigeengine reload`. Expect 6 from `<necalc::double_3>`, a validation message from `<necalc::d_100>` and root `default-value` from `<necalc::unknown>`.

Save this as `client-nodes/town/title.yml`.

```yaml
# Town rank text.
town-rank:
  # Call with <town-rank::15>.
  argument:
    # Store points for this invocation.
    key: score
    # Integers only.
    type: integer
    # Minimum.
    min: 0
    # Validation failure.
    fail-value: "未知积分"
    # Use the argument as <score>.
    value: "主城积分 <score>"
```

Use in an existing component. Nested nodes resolve inside out.

```yaml
# Double points with necalc enabled.
text: "<town-rank::<necalc::d_15>>"
# Use the same expression in an action.
actions:
  # Client only.
  client:
    # Update rank on click.
    click: "client-set-variable: rank <town-rank::15>"
```

## Parameters and evaluation

- IDs start with a lowercase English letter. Allow lowercase letters, digits, underscores and hyphens, up to 64 characters. Built-ins and aliases are reserved. Default enabled, maximum 128 active nodes. Use `<id::>` without arguments. `<id>` still resolves a private node or variable.
- Separate parameters with `_` and escape with `\_`. Choose one `argument` or several `literals` with `key` and optional `names` at each level. Maximum depth 16. Parameter names must be unique along a path.
- `argument.type` supports `string`, `boolean`, `integer`, `long`, `float`, `double`. Strings take `min-length`, `max-length`, `read-all`. Numbers take `min`, `max`. `default` handles omission, `fail-value` invalid arguments and root `default-value` unmatched input.
- EvaluatorFactory precompiles `value`, `default-value` and `fail-value` with templates, `raw: `, `js: ` or structured evaluators. `key: score` exposes `<score>`, `global.score` and `score_success`. Use `identifier`, `params` and `nextParam` for the ID, original input and next argument. Screen variables remain readable. Each call isolates `global` and private node cache. Parameters win name conflicts.
- Cycles or over 16 chained calls retain the unexpanded node and record `client-node-cycle`. Reload invalidates open screens and HUD caches even under manual refresh. Withdrawal, disconnect and transfer clear definitions.

## Distribution

Everything delivered is public. Keep authorization and gameplay on the backend. Invalid names, fields or argument trees preserve previous server definitions. The client compiles scripts. A direct JS evaluator compilation failure drops that custom batch while retaining built-ins.

Clients must advertise `CLIENT_NODES` (1048576). Without `client-nodes` unknown inline calls remain literal. Offer compatible screens to older clients. Check the count in `neige-effects.client-nodes`.
