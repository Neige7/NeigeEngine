# Server nodes and placeholders

Expose an argument tree as a NeigeItems server node or a PlaceholderAPI expansion. Data stays on the server. Return results via [GUI variables](gui-sync.md) or define independent [client nodes](client-nodes.md) for public calculations.

## Enable

Enable examples in `plugins/NeigeEngine/server-nodes/example.yml` and `plugins/NeigeEngine/papi/example.yml` separately. Run `/neigeengine reload`. Both directories allow multiple nested `.yml` and `.yaml` files. Keep IDs unique per tree. Omitting `enabled` enables a definition.

| Caller or case | Expression | Result |
| --- | --- | --- |
| Server action | `<necalc::double_3>` | `6` |
| PlaceholderAPI consumer | `%necalc_d_3%` | `6` |
| Omitted number | `<necalc::d>` | `2` |
| No arguments | `<necalc::>` | 请输入操作 (enter operation) |
| Out of range | `%necalc_double_100%` | 数量无效 (invalid amount) |

Use lowercase ASCII letters, digits, hyphens or underscores for nodes. PAPI IDs exclude underscores and allow `author` and `version` metadata. The two registries may share names. Missing PlaceholderAPI produces one warning for enabled expansions. Nodes still work. Restart after installing a compatible plugin.

## Argument trees and evaluators

Separate arguments with underscores. `a\_b` represents one `a_b` argument. Each level uses one `argument` or a set of `literals`. Branch `key` names the result and is the default literal if `names` aliases are omitted. Avoid collisions with previous keys, generated success flags and built-ins.

| Field | Meaning |
| --- | --- |
| `type` | `string`, `integer`, `long`, `float`, `double` or `boolean` |
| `min`, `max` | Inclusive numeric bounds |
| `min-length`, `max-length`, `read-all` | Length bounds and a switch to keep all remaining input |
| `default` | Omitted argument value, still checked against type and range |
| `value` | NeigeItems string evaluator at this node |
| `fail-value` | Evaluator for a failed argument |
| `default-value` | Root fallback. Without one, an unmatched branch returns null to the caller |

Each load builds a Colonel tree and compiles results. Try `raw: text`, `<op>/<amount>` or `js: String(global.amount * 2)`. `identifier` is the ID, `params` the full input, `nextParam` the next unused argument and `key_success` the parsed flag. Use `global.key` in JS.

Calls shallow-copy global and parameter maps, keep the caster and bind arguments. Nested objects remain shared. Cycles or depth over 32 produce an empty string. Only trusted admins should configure scripts. Treat arguments as data. PAPI requests outside the player's owning thread omit the online player from script context. Schedule player-dependent requests on the owner.

## Reload and limits

Use unquoted booleans for `enabled`, finite numeric limits and ordered numeric and length bounds. Leaves require `value`. Only the root can use `default-value` alone. These rules also apply to [client nodes](client-nodes.md).

Reload swaps evaluators by ID. Removing a definition or setting `enabled: false` unregisters owned instances from both action managers or PAPI. Duplicates, invalid types or conflicts preserve the previous batch.

NeigeItems lacks paired instance registration and removal APIs. When nodes are enabled, both `BaseActionManager.nodeParsers` fields must be accessible concurrent maps. The plugin registers by instance without modifying global aliases. Incompatible access fails with a diagnostic. Disabled nodes avoid field access.

Verify backend compatibility. PlaceholderAPI 2.11.6 lacks a Folia declaration and expects a numeric third Paper version segment, which can fail on `26.3.build.277-stable`. Choose a compatible release.
