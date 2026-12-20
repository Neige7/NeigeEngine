# Entity conditions and rules

[Health bars](health-bars.md) and [mob appearances](living-models.md) can reuse named conditions to select a GUI and a model respectively. These filters control presentation. Use server entity data for decisions such as awarding loot.

## Fields and combinations

Put reusable conditions in `entity-conditions/` and bar-specific ones in `entity-condition`. Both accept the same fields. Supply at least one test. **All fields must match.**

| Field | Test |
| --- | --- |
| `name` | Name text and color with the same string tests as item names. `"equals: &c试炼首领"` matches a red name only |
| `ignore-color` | Requires `name`. Defaults to `false`. Set `true` for plain text and remove formatting from the pattern |
| `entity-type` | Full registry ID. Both `"minecraft:husk"` and `"equals: minecraft:husk"` match husks exactly |
| `category` | Minecraft category such as `monster`, `creature`, `ambient` or `water_creature` |
| `health`, `max-health` | Current or maximum health, with numeric comparisons or inclusive ranges |
| `names` | Any complete unformatted name in the list. Mutually exclusive with `name` |
| `entity-types` | Any full ID in the list. `hostile` stands for the monster category. Mutually exclusive with `entity-type` |

**String tests** apply to `name`, `entity-type` and `category`. Give the full text or use `equals`, `contains`, `starts` and `ends`. All four translate `&` to a color marker. Append `-raw` for literal text, as in `"contains-raw: A&B"`. Use `"regex: ^巡逻"` for a pattern or `"length<=: 12"` to limit length, including formatting codes. Write `equals` explicitly for names with colons.

**Numeric tests** compare health using `>`, `>=`, `<`, `<=` or `equals`, as in `health: ">=: 12.5"`. Thresholds must be finite and nonnegative. Alternatively use `min`, `max` or both, inclusive, with minimum no greater than maximum. Use one syntax per field.

**Combinations** go under a field, as in `health: {all: [">=: 100", "<: 200"]}`. Both string and numeric fields support nesting. A bare list means `all`. The dedicated `names` and `entity-types` lists match any entry.

| Operator | Passes when |
| --- | --- |
| `all` | Every test passes |
| `any` | At least one passes |
| `not` | The entire child condition fails |
| `none` | Every test fails |
| `any-not` | At least one fails |

At 181 health, `any-not: ["<: 181", "<: 200"]` passes while `none` fails. Empty lists, invalid regexes and unknown operations reject the reload even on negated or short-circuited branches.

Try `rule: trial-captain` from the [full example](../../../../../server-plugin/src/main/resources/entity-conditions/example.yml) on a bar. The red name must begin with “试炼”, end with “首领” and exclude “幻影”. A husk named “试炼首领” in red with maximum health 200 matches at 100, fails at 99.5 or full health, and fails with a gold name. `patrol` demonstrates color stripping and literal matches. `injured-guard` uses lists and inclusive ranges. The three default bars do not reference these extra examples.

Name and type lists take 1–128 nonempty strings of up to 128 characters each. Condition IDs are at most 128 characters and exclude leading or trailing whitespace, control characters and `!&|()`. `this` is reserved for the inline condition.

## Combine named and local conditions

To show the hundred-layer bar only on injured high-health targets, create `entity-conditions/raid.yml`.

```yaml
# Injured target with high maximum health.
raid.hurt:
  # Current health.
  health:
    # At most 50 remaining.
    max: 50
  # Maximum health.
  max-health:
    # At least 200 at full health.
    min: 200
```

Replace the matching section of the default `layered` bar. Keep `gui` and the other fields.

```yaml
# Name filter specific to this bar.
entity-condition:
  # Match either name.
  names: ["百管首领", "测试僵尸"]
# Require both the name and the named condition above.
rule: "this && raid.hurt"
```

Alone, `entity-condition` tests the inline section directly and `rule` can reference a named condition. Together, the expression decides and `this` refers to the local condition. Precedence is `!`, `&&`, then `||`. Use parentheses for grouping. The default `boss` uses `"this || boss-types"` so either the name or a boss type can match.

Run `/neigeengine reload`. Validation covers every named condition. Unknown references, empty conditions, invalid fields or ranges keep the last working rules active. Defaults never overwrite existing files or directories.

If you created `entity-conditions/` yourself, first-time bar generation checks `hostile-mob` and `boss-types`. If either is missing, the plugin creates an empty `health-bars/` and logs a notice. Add your own bars or supply both conditions and copy the [default bars](../../../../../server-plugin/src/main/resources/health-bars/example.yml) manually.

## Diagnose with one mob

Use `trial-captain` in both the bar's `rule` and an enabled model rule. Give copied entries new IDs. Keep the observer nearby and remove higher-priority matches.

| Change one variable | Expected result |
| --- | --- |
| Red “试炼首领”, husk, 100/200 | Both match |
| Health 99.5 or 200 | Both fail at these values. The lower bound is inclusive and the upper bound exclusive |
| Gold name at 100/200 | Fails. For plain matching change both `ignore-color` and the name prefix |
| Villager with the same name | Type and category fail |
| Red “试炼幻影首领” | Prefix and suffix match, but the exclusion wins |

Wait for the next entity scan. If the model appears alone, check bar distance, occlusion, display count and boss priority. Do not treat an entity number as a persistent ID after renaming or changing worlds.
