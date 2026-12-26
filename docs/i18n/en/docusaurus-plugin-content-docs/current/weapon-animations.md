# Weapon animations by held item

Add YAML files under `weapon-animations/` to select swing and use clips for players or mobs with [mob models](living-models.md). Each top-level ID is a rule. Rules affect the observer's view only. The server controls damage, combo windows and NeigeItems Action. See [special weapons and combos](weapons.md).

## Try it

Set `practice.enabled` in [example.yml](../../../../../server-plugin/src/main/resources/weapon-animations/example.yml) to `true`, reload and apply `entity-model: set guardian` to yourself. In third person, swing an axe named “练习斧” for `slash`. Raise a shield named “练习盾” for `pulse`. Lower it to resume automatic clips. Use `entity-model: restore` to restore your appearance.

## Rules

| Field | Meaning |
| --- | --- |
| `enabled` | Defaults to enabled. The example is disabled |
| `priority` | Integer, default 0. Higher values win, then file path and declaration order |
| `model` | Preset in `models/`, selected manually or automatically |
| `bone` | Applies only to `attack` and `use`. Omit for the main clip, which requires `state-clips`. A named bone must have [`animation-layers`](living-models.md#animation-layers) configured |
| `hand` | Default `any`. `main-hand` or `off-hand` checks the hand actually swinging or using an item. Aliases `main` and `off` |
| `item-condition`, `rule` | Supply at least one. Write a complete [item condition](item-matching-audit.md#configuration) or reference IDs in `item-conditions/`. With both, use `this` in the expression to reference the inline section |
| `attack`, `use` | Redirect existing clips. Swing uses `attack` first. Continuous use such as drawing a bow or raising a shield uses `use` |
| `strike`, `charge`, `release` | Independent phases. Omit `bone` when using any of these fields. Each rule must specify at least one of these three phases, `attack` or `use` |

Add an [automatic ring layer](living-models.md#animation-layers) to `guardian` and save the following in `weapon-animations/rare.yml`. Only off-hand swings with iron swords carrying the custom marker required by `rare-tag` switch the ring clip. Main clips keep their own selection.

```yaml
# Custom rule ID.
rare.sword:
  # Try before normal priority.
  priority: 20
  # Crystal guardian preset.
  model: guardian
  # Change only the ring with its automatic layer.
  bone: ring
  # Require an actual off-hand swing.
  hand: off-hand
  # Limit the inline condition to iron swords.
  item-condition:
    # Uppercase Bukkit material.
    material: IRON_SWORD
  # Require both the inline check and the example rare tag.
  rule: "this && rare-tag"
  # Redirect only swings. Other rules can still handle use.
  attack: spin
```

## Independent weapon phases

`strike`, `charge` and `release` select one-shot weapon actions independently of the main animation and bone layers. The local observer detects a sword swing. The server confirms drawing and releasing before sending those phases to the owner and tracking viewers.

Use non-looping clips between 0.05 and 3600 seconds. A charge holds its last frame until release, cancellation or a limit of 72,000 ticks. Even a release-only rule remembers the item match at the start of the charge so the action can play after the item leaves the hand. If the observer sees a different item in that hand, the client ignores the charge and can match the current item again at release.

```yaml
# Replace the model, clips and trail IDs with names from your pack.
ranger.sword:
  model: ranger
  hand: main-hand
  item-condition:
    material: DIAMOND_SWORD
  strike: ranger_strike
  strike-trail: ranger_blade_trail

ranger.bow:
  model: ranger
  hand: main-hand
  item-condition:
    material: BOW
  charge: ranger_charge
  release: ranger_release
  projectile-trail: ranger_arrow_trail
```

`strike` can use `strike-trail`, which must reference a trail preset with a `locator` and requires the locator trail capability. A release action can use `projectile-trail`, which follows the server-confirmed projectile UUID. The client must have access to the referenced trail preset. Particle and sound cues in a clip fire once at their authored clip time.

Changing the held item or hand, cancelling a shot, unloading the model or leaving the world clears charge state and child effects. The server synchronizes visual actions without replacing vanilla shots, projectiles or damage. Older clients ignore this optional capability and keep using `attack`, `use`, `weapon-clips` and `state-clips`.

## Overrides and fallback

Once per tick the client checks held items. Candidates and layers share component reads. The main animation and each branch take the first match with a usable clip independently. The viewer must receive custom data. Server-private values are unavailable.

- `animate` overrides the main clip. `layer` or `layer-set` overrides a bone until cleared or expired.
- Reevaluate when swinging or use ends, items change or the entity takes damage. While hurt, automatic model state bypasses weapon rules and legacy `weapon-clips`. A swing interrupting continuous use can return to `use` afterwards.
- Empty hands, failed checks and absent or missing clips advance to later rules. If none match, try the same layer's `weapon-clips`, then `state-clips`. Transitions and speed come from that layer.
- Unknown models, automatic layers or named conditions and invalid fields in enabled entries reject the whole reload and preserve previous settings. The client checks clips at selection time.

Clients need weapon animation, entity model, item rule and item component capabilities. Without layering, they receive main rules only. Older clients keep using `weapon-clips` and `state-clips`.

Compare `weapon-rule`, `weapon-layers`, `weapon-hand` and `weapon-action` against `clip` and `layers` on the entity in `neige-effects.world`. A bone-only match leaves `weapon-rule` empty but still reports hand and action.
