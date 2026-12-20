# Mob and boss health bars

A 200 HP boss with 100 bars starts at x100. After losing 19 HP the counter reads x91 with a half-full bar. These are actual 26.3 captures.

![Boss at full health](../../../../images/health-full.png)

![Boss at 181 HP](../../../../images/health-damaged.png)

## Use the defaults

Edit `gui.components` in `health-bars/example.yml` for text, position and color. Or reference a screen in `gui/` by setting `gui` to its ID. Bars are world panels or HUDs with no server inventory session. Offset the independent boss HUD via `hud-y` to avoid the vanilla BossBar.

| Rule | Default target | Display |
| --- | --- | --- |
| `mob` | Monster category within 18 blocks | Overhead panel follows position and occlusion |
| `boss` | Wither, dragon, warden or mob named “试炼首领” within 48 blocks | Centered single bar with name and health |
| `layered` | Mob named “百管首领” or “测试僵尸” within 48 blocks | Centered `x100` HUD cycling through six colors |

Both `health-bars/` and `entity-conditions/` support nested `.yml` and `.yaml` files. Keep top-level IDs unique per tree. Disable one with `enabled: false`. Each mob takes the highest `priority`, ties by rule ID. The single boss HUD prefers priority then nearest matching target. Managed mobs lose the map's simple health strip.

## Select mobs

![World GUI above a mob](../../../../images/health-mob.png)

Use a complete inline `entity-condition`, a `rule` referencing `entity-conditions/` or combine them with `this`. For example `this && raid.hurt` can require both name and health. An inline test alone needs no `rule`. See [entity fields and examples](entity-rules.md).

If you created `entity-conditions/` manually, supply `hostile-mob` and `boss-types` first. Otherwise the engine creates an empty `health-bars/` and warns. Once fixed, install the [default example](../../../../../server-plugin/src/main/resources/health-bars/example.yml) or write rules.

## Health and animation

Choose `bars` for equal divisions or `health-per-bar` for fixed HP per bar. They are mutually exclusive. Display is capped at 100. `animation-ticks: 0` changes immediately. Crossing multiple bars extends animation. Subsequent damage and healing start at the current visible progress. At 200 maximum with 100 bars, 181 gives half of x91 and 196 a full x98.

| Template variables | Meaning |
| --- | --- |
| `<target-name>`, `<health>`, `<max-health>` | Name and actual synchronized health and maximum |
| `<bars>`, `<max-bars>`, `<progress>` | Animated remaining bars, total bars and current fraction (0–1) |
| `<bar-width>`, `<fill-width>` | Total and filled width in GUI pixels |
| `<bar-color>`, `<next-color>` | Current and next colors. The last bar has a dark track underneath |

## Limits

Legacy `names` and `entity-types` match any and cannot mix with `entity-condition` or `rule`. Basic clients skip rules that cannot convert losslessly.

Templates require `HEALTH_GUI`. Allow 32 enabled rules, 64 components each and 128 KiB encoded for templates and referenced conditions together. Every four ticks the client scans visible loaded `Mob` entities within 64 blocks. Priority, distance and entity ID select at most 12 world panels and one boss HUD. Only synchronized properties are available. Invisibility, death, range, removal or world change release instances.

## Verify

`neige-effects.health-bars.targets` records binding, projection, widths, text and animation frames by entity ID. Observe intermediate bars during damage, healing, target changes and disappearance.

Give a husk and villager the same name, HP and maximum. Vary color and health under a higher priority rule. In isolation try an unknown reference, inverted range and 101 bars. Reconnect and expect the previous valid definitions. Restore and reload to recover x100. Change spawn order in crowds to check priority, replacement and removal.
