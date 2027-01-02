---
pagination_label: "Installation and feature matrix"
---

# Installation and feature matrix

Choose one backend plugin and one mod for the same Minecraft version from [GitHub Releases](https://github.com/Neige7/NeigeEngine/releases). Add the proxy plugin only if you use Velocity. Each backend also needs MySQLSaferModified from the same release and NeigeItems from a separate download. Back up configuration and data, then move old JARs out before installation.

| Platform | Release asset | Directory |
| --- | --- | --- |
| 26.3 · Paper or Folia | `NeigeEngine-MC26.3-ServerPlugin-Paper-Folia-v1.12.0.jar` | Backend `plugins/` |
| 26.3 · NeoForge 26.3.0.117 | `NeigeEngine-MC26.3-ClientMod-NeoForge-v1.12.0.jar` | Client `mods/` |
| 1.20.1 · Paper build 117 | `NeigeEngine-MC1.20.1-ServerPlugin-Paper-v1.12.0.jar` | Backend `plugins/` |
| 1.20.1 · Forge 47.4.1 | `NeigeEngine-MC1.20.1-ClientMod-Forge-v1.12.0.jar` | Client `mods/` |
| Both versions · Velocity | `NeigeEngine-Velocity-ProxyPlugin-v1.12.0.jar` | Proxy `plugins/` |
| Both versions · Backend dependency | `MySQLSaferModified-1.2.7.jar` | One copy in each backend's `plugins/` |

Use Java 25 for 26.3 and Velocity, Java 17 for 1.20.1. Engine settings and message definitions are shared. Each game uses its native network and storage formats. No protocol translation is provided. Keep databases and worlds separate. Never open a 26.3 world on 1.20.1. Check materials, component paths and client features when porting configurations.

## Long-distance navigation on both clients in 1.12.0 {#long-distance-navigation}

Forge 1.20.1 and NeoForge 26.3 share the same [segmented walking routes](navigation.md#long-distance-navigation). Use `navigate-style: guide ~1024 ~ ~ 1` to check that the trail extends as chunks load while the bar shows the distance to the destination. Older clients retain the 160-step limit after a server-only update.

## GUI and resources on both clients in 1.11.0 {#gui-previews}

Forge 1.20.1 and NeoForge 26.3 support [local asset reuse and server overrides](resources.md), [tooltip NBT, component and list queries](tooltips.md), [stack and inventory previews, backdrops, text fitting, middle clicks, Shift and close keys](gui-schema.md), and [editor styling, live counts and single-line Enter submission](gui-inputs.md). Enter inserts a line break in multiline editors.

Encode `item-stack` separately for each game version. On 1.20.1 only components with a known mapping to legacy tags are available. The 26.3 editor reports IME preedit events. The 1.20.1 input API exposes committed characters and key events only. Keep a submit button for players who use an IME.

## Player models on both clients in 1.10.0 {#player-motion}

Forge 1.20.1 and NeoForge 26.3 share [player motion, emotes, controllers, dynamic bones and hand anchors](living-models.md). Each client draws custom arms during its vanilla empty-hand and two-handed map passes. Plaintext YSM spec 2 projects support separate arms and bow adjustments for both hands. Both clients implement the documented subset only and cannot load encrypted packages or ZIPs. Distribute only files you can share publicly.

Both servers negotiate [weapon phases](weapon-animations.md), emotes and flight flags per viewer. Older clients keep the original weapon rules and receive no new commands. Update viewers' mods before using new models.

## Model bloom on both clients in 1.9.0 {#bloom-180}

Both clients support [separate masks and two halo widths](effects.md#model-bloom), starting with 1.8.0 on 26.3 and 1.9.0 on 1.20.1. They share quality levels, budgets and glow actions. Keep emissive textures for clients with post-processing disabled. A standalone `_bloom.png` does not generate a full-bright layer.

## Extensions in 1.7.0 {#extensions-170}

Both versions support [scene instances](effects.md#scene-placement), [variable animation speed](living-models.md#clip-library), [camera timing](camera.md#camera-timing), separate hand views and local GUI, HUD and container surfaces. Compile extensions against the client types of each platform.

From 1.9.0 Forge also supports [custom chat and floor-mounted player heads](extension-guide.md#client-surfaces), [vanilla pose holds and recovery](camera.md#camera-timing) and [entity and held item glow](item-models.md). Both clients report `entity-glow.supported` as `true`. Rendering depends on quality, active shader packs and the render target.

## Support on 1.20.1

Both 1.4.0 clients share [Bedrock keyframes](effects.md#bedrock-keyframes), visibility, particle events and [particle expressions](particles.md). Test attached and detached particles on the same locator. Check textures after a pack reload and confirm both kinds disappear when their parent stops. Update the clients to see these changes.

Both 1.3.0 clients share [animation and skinning](effects.md#model-animation), [MoLang expressions](effects.md#model-molang) and material conversion. Preserve `_e.png` and grouped textures when copying resources. Optional [LabPBR shaders](effects.md#pbr-study) use Iris or Oculus. Verify both clients because available actor data and rendering backends differ.

Forge 47.4.1 is the build baseline. If Forge 47.3.0 throws a `NoSuchMethodError` for `ResourceLocation.fromNamespaceAndPath` while initializing `WorldEffects`, update the client mod to 1.0.9 or later. No server configuration changes are needed. Both clients support local [Bedrock model limits](effects.md#bedrock-model-complexity-limits).

Since 1.6.0, Forge and NeoForge both support [named costume slots, layers, bone colors and RGB masks](item-models.md#costume-layers). Use the same mask and RGB values on both. Forge converts pixel formats internally. Keep the red and blue channels in their original order.

Since 1.5.0, 26.3 and 1.20.1 share [adaptive screens, clipping, motion and transparent slots](gui-schema.md#ui-stage), [HUD anchors and layer controls](overlays.md#ui-hud), [local sounds](action-reference.md#client-state) and [fractional font scales](resource-fonts.md#ui-text). Both clients read the same settings and use their respective rendering and font sampling APIs.

- Paper reuses server logic, configuration, NeigeItems actions and conditions with v1_20_R1 adapters for items, entities, chunks and mining. Resource and session delivery waits for channel registration.
- Paper's plugin message limit is 32,766 bytes. Larger outbound messages use 24 KiB fragments reassembled by connection, sequence and offset. A complete engine message is limited to 1 MiB. The resource protocol chunks files first, so files can be larger.
- Forge shares client logic and adapts events, rendering, input, cache mounting and networking. Both clients use YAML, Action, Nashorn, Evaluator and Node, and ship models, particles and example assets.

| Feature | Both versions | Check when moving |
| --- | --- | --- |
| [Menus](gui-schema.md) and [vanilla screens](native-gui.md) | Templates, clipping, scrolling, forms, images, animation, video, fonts, post, tooltips, named slots and containers | The game supplies menus and progress. Dimension loading on 1.20.1 only reports start and end. |
| [Controls](key-sequences.md) and [actions](actions-and-scripting.md) | Remapping, taps, holds, chords, sequences, events, client scripts and callbacks | Verify key names, modifiers and old binding profiles on the destination client. |
| [Items](item-models.md), [entities](living-models.md) and [blocks](custom-blocks.md) | Matching, equipment, cosmetics, combos, skeletal animation, locators, replacement and mining | Check vanilla IDs and legacy tags below. |
| [Cameras](camera.md) and [scenes](effects.md) | Models, animation, sound, particles, sprites, trails, shockwaves, environment, sky, overlays and post-processing | Compare behavior in game. Fog, lighting and fonts can differ. |
| [HUDs](overlays.md), [maps](map.md) and [navigation](navigation.md) | World panels, health bars, terrain, image alignment, arrows and lines | Check cache, location and dimension on the target server. Routes require received chunks. |
| [Regions](regions.md), [voice](voice.md) and [integrations](integrations.md) | Timers, conditions, channels, PAPI, nodes and extensions | Match dependency JARs, mod loader and mappings. Real audio requires player consent. |

Update the mod with the plugin. Review [resource settings](resources.md) and [upgrade notices](upgrades.md).

![Navigation arrow, ground route and distance on Forge](../../../../images/forge-navigation.png)

See the [in-game gallery](gallery.md).

## Matching names and lore

26.3 walks native chat components. On 1.20.1 a streaming JSON reader extracts text and styles from `display.Name` and each `display.Lore` NBT line without constructing vanilla chat components. Both feed the same legacy formatter.

| Input | Matching text |
| --- | --- |
| `{"text":"晨星","color":"gold","bold":true}` | `§6§l晨星` |
| `{"text":"甲","bold":true,"extra":[{"text":"乙","bold":false},"丙"]}` | `§l甲§r乙§l丙` |
| Second example with `ignore-color: true` | `甲乙丙` |

`color` supports 16 colors and RGB. Obfuscated, bold, strikethrough, underline and italic emit §k, §l, §m, §n and §o. Removing a style emits the current color or §r and reapplies remaining styles. A child's `false` affects its branch only. Siblings inherit the parent. Unchanged styles emit no duplicate codes.

1.20.1 accepts strings, arrays, `extra`, `translate` and `with`. It uses the available vanilla English table, then `fallback`, then the key. Extraction skips click and hover content and never runs selector, scoreboard or NBT queries. Plain text skips style fields but retains literal § in text. Malformed, excessively deep or oversized expansions produce no partial match.

```yaml
# Choose a condition ID.
morning-star:
  # Match color, bold and strikethrough.
  ignore-color: false
  # Require gold and bold.
  name: "equals: &6&l晨星"
  # Require red strikethrough.
  lore: "contains: &c&m已失效"
```

On 1.20.1 `nbt` starts at the item tag root. `components` maps the following values. `minecraft:` is optional. Unsupported components fail even with `exists: false`. Nested paths retain legacy tag structure. Index enchantment lists numerically rather than by registry name.

| Component | 1.20.1 source |
| --- | --- |
| `minecraft:custom_data` | Root tag with nested paths |
| `minecraft:custom_name`, `minecraft:lore` | `display.Name`, `display.Lore`  raw values. Match visible content with `name` and `lore` |
| `custom_model_data`, ``custom_model_data`floats`0`` | Both read `CustomModelData` as a single integer without synthesizing a list |
| `max_stack_size`, `max_damage`, `rarity` | Direct item properties, including untagged items |
| `dyed_color`, `map_color` | `display.color`, `display.MapColor` |
| `map_id`, `map_decorations` | `map`, `Decorations` |
| `enchantments`, `stored_enchantments`, `attribute_modifiers` | `Enchantments`, `StoredEnchantments`, `AttributeModifiers` |
| `block_entity_data`, `entity_data`, `block_state` | `BlockEntityTag`, `EntityTag`, `BlockStateTag` |
| `bundle_contents`, `charged_projectiles` | `Items`, `ChargedProjectiles` |
| ``potion_contents`potion``, ``potion_contents`custom_color``, ``potion_contents`custom_effects`` | Root fields `Potion`, `CustomPotionColor`, `CustomPotionEffects` |
| `minecraft:damage`, `minecraft:repair_cost`, `minecraft:unbreakable` | `Damage`, `RepairCost`, `Unbreakable` |

Formatting affects exact, prefix, length and regex matches. Check entity names on 26.3 as well. Use `ignore-color: true` for text alone. See [item matching](item-matching-audit.md).

## Build from source

Follow [build instructions](getting-started.md#5-build-from-source) with JDK 25 and the Wrapper. Shared and 1.20.1 modules target Java 17. `reobfJar` produces the Forge release. Install only from `build/libs/`.

## Item condition examples

Compare items with identical text, color, lore and custom data. Apply bold, strikethrough and inherited formatting only to the second.

| Test | Gold only | Styled |
| --- | --- | --- |
| `&6OneTwoThree` | Yes | No |
| `&6&lOne&6&mTwo&6&lThree` | No | Yes |
| `OneTwoThree` with `ignore-color: true` | Yes | Yes |
| Raw `custom_data` and `custom_model_data` | Yes | Yes |
| Unknown `food` with `exists: false` | No | No |

Verify server rules and client tooltips independently. See [testing](testing-and-troubleshooting.md).
