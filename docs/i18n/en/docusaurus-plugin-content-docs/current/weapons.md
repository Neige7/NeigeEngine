# Special weapons and combos

Start with a right click, left click or bound key and chain another input within a time window. The server selects actions by held item, player state and server time. Clients can play [weapon animations](weapon-animations.md). Hit and damage decisions stay on the server.

## Configuration

Set `enabled` to true in [weapons/example.yml](../../../../../server-plugin/src/main/resources/weapons/example.yml) to try a right click followed by a left click with a diamond or emerald in the main hand. Create YAML files under `weapons/` with one weapon per top-level ID. First match wins in file path and declaration order. Empty hands cannot trigger a weapon. Each input reads each hand at most once.

| Field | Behavior |
| --- | --- |
| `item-condition`, `rule` | Enabled weapons require at least one. Supply a complete section or reference named conditions. With both, use `this` for the inline condition in the expression. See [item rules](item-matching-audit.md#configuration) |
| `hand` | Defaults to `main-hand`. `off-hand` tests the off-hand stack. Both clicks consume only one main-hand event |
| `condition` | Optional. Recheck [player conditions](server-configuration.md#player-conditions) at the start and every step. A legacy `permission` must also pass |
| `start`, `steps` | Entry step list and all step definitions. Missing steps or duplicate inputs in one group reject reload |
| `input` | `left` accepts air, block or direct melee damage events. `right` accepts air or block. Use `key:<id>:press` or phases `release`, `short` and `long` for a key enabled in `keys/` |
| `cooldown-ticks` | Shared cooldown across weapons after the step, default 2, range 0–72000 |
| `window-ticks`, `next` | Window from the current step, default 15, range 1–72000. Must exceed cooldown for a follow-up. Omit `next` to end the combo |
| `actions` | Server NeigeItems Action with `weaponId`, `weaponStep`, `weaponHand`, `weaponInput` and `effects` |

After key authorization, weapons run before the key's own actions. The backend player scheduler detects holds. Windows and cooldowns use monotonic server time at 50 ms per tick. Follow-ups take priority during a combo, but other inputs can start a new one. Hand swaps, slot changes, death and world changes break the combo while preserving cooldown. Server switches, disconnects or sessions replaced on reload reset everything.

Each follow-up checks the previous item. Vanilla deducts durability after melee damage, so increased wear alone is allowed. Repairs and changes to material, name, enchantments or other components break the chain. Comparison excludes count. Conditions still check the current stack. Two otherwise identical swords with greater wear on the new sword cannot be distinguished this way. Add a unique identifier if necessary.

If another plugin denies item use, neither click triggers. Left-clicking a block also requires block interaction. Bukkit denies block interaction by default for air swings, so those check item use only. Cancelled melee attacks cannot trigger actions. Cancelled swaps or slot changes preserve the combo.

Weapon rules and actions stay on the server. Click listeners leave interactions and damage calculation intact. Use [animation layers](living-models.md#animation-layers) in the same action list to change models.

## Verify combos

Complete a combo with a matching weapon. Repeat with a different name on the same material, a late input, sneaking, a hand swap, cancelled interaction and slot change. Rejected input must not trigger follow-ups. Ordinary durability loss should allow them. Check key phases, permissions, reloads and vanilla clicks separately.
