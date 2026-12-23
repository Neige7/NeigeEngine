# In-game gallery

These 854 × 480 captures come from clients connected to an isolated test server. Blocks, positions, keys and items were staged for the tests. You can replace the example assets.

For a one-file project, try the [before and after menu example](first-menu.md#check-both-sides).

## Sunfall · Wing Atelier {#wing-atelier}

**<a href="pathname:///downloads/NeigeEngine-Sunfall-Atelier.zip" download>Download the Wing Atelier</a>** for NeigeEngine 1.6.0. The ZIP contains the English and Chinese menus, two Blockbench Generic Models, textures and an RGB mask. It leaves the hotbar alone. The castle, armor and third-party shaders in the screenshots are separate.

![Moon tide on NeoForge 26.3, with turquoise wings and a gold halo over the armor](../../../../images/sunfall-atelier-en.png)

1. Back up `plugins/NeigeEngine/` on a test server. Check names and IDs, then merge `gui/`, `models/`, `item-models/` and `resources/` from the ZIP. Keep your existing files. Use matching plugin and mod versions and [allow server resources](resources.md).
2. Run `/neigeengine reload` and reconnect. Once assets are ready, run `/neigeengine open sun-atelier-en` as a player with permission. For Chinese, open `sun-atelier-zh`.
3. Pick a row. The left pane shows your character. Close the screen and switch to third person to watch the wings move. Reopen the menu and choose **No halo** to remove one layer, or **Reset** to clear both. To uninstall, remove only the files you added, reload and reconnect.

Only the wearer sees this client-side preview. Armor stats stay the same and the wings grant no flight. To show the outfit to others, [set the target and layers for each viewer](item-models.md#costume-layers) on the server.

### From one gem to a pair of wings

![Night iris on the same character, with violet feathers, pink trim and cyan jewels](../../../../images/sunfall-violet-en.png)

All nine gems on the right share the grayscale image `cabochon.png`. Each component ID gets its own [`tint` in `sections.ui-texture`](gui-schema.md#ui-stage). From left to right, the gems preview the feathers, trim and inlays. To change a palette, edit both the swatches and their button in `gui/sun-atelier-en.yml`. These two Moon tide actions go under `components.tide.actions.client.click`.

```yaml
# Dye the red, green and blue regions of one mask.
- "costume: chest:wings@1 sun-wings @r=23E6E1 @g=DDF5FF @b=FFE059"
# Color the rim and gems by their model group names.
- "costume: head:halo@2 sun-halo rim=FFDF70 jewel=45FFEF"
```

![Sunfire on Forge 1.20.1 after removing just the halo, leaving the wings and armor visible](../../../../images/sunfall-unhalo-en.png)

**Forge 1.20.1.** The button ran `costume: head:halo@2 restore`. The `chest:wings@1` layer stayed in place. In `item-models/sun-atelier.yml`, the 64 × 64 `plume-mask.png` matches the size of a single frame of texture 0.

### Watch the tips bend {#wing-skinning}

![Sunfire spread wide on NeoForge 26.3 with shaders off](../../../../images/sunfall-flight.png)

![The tips lift while the roots stay close to the chestplate in the same camera view](../../../../images/sunfall-lift.png)

**NeoForge 26.3, shaders off.** These are two poses from one cycle of `flight`. Open `resources/assets/neigeengine/models/sunfall/pinion.bbmodel`. Each wing has twelve feathers, a root joint and a tip joint. Vertices between the two joints share weights. The joints use quaternion interpolation over a three-second loop. [Skinning](effects.md#model-animation) moves the vertices, while the mask controls their colors.

### Switch on shaders {#wing-shaders}

![Sunfire in daylight at the Amber Gate with Iris on NeoForge 26.3](../../../../images/sunfall-iris.png)

**NeoForge 26.3 · Iris 1.12.3 + Sodium 0.9.4.** Compare the feather highlights, gate and paving with the spread wings above. The camera and time of day are the same.

![Moon tide and glowing inlays at dusk with Oculus on Forge 1.20.1](../../../../images/sunfall-oculus.png)

**Forge 1.20.1 · Oculus 1.8.0 + Embeddium 0.3.31.** Here the player chose Moon tide at dusk. Both clients used Complementary Reimagined r5.10.1 with RP Support set to labPBR. The wings supply color, normal, MER and separate emissive textures. The outfit and animation still work with shaders off. Other packs can handle entity materials differently. See [LabPBR](effects.md#pbr-study).

## Sunfall · The Amber Gate

![A pixel knight and the Amber Gate on the NeigeEngine title screen](../../../../images/sunfall-banner-en.png)

We captured this sequence on **Paper 26.3 with NeoForge 26.3**. The banner is a crop of the title menu. The four scenes below are full client screenshots. We made the artwork and layouts for this demo. A fresh install uses the default examples.

![Four armor slots beside Kael's inventory and hotbar](../../../../images/sunfall-inventory-en.png)

**Pack for the journey.** The four slots on the left show the player's equipped armor. The first three rows on the right use `player_9` through `player_35`. The bottom row uses `player_0` through `player_8`. Items and stack counts come from [live inventory slots](gui-schema.md#slot-mapping-and-interaction). The currency, stats and capacity label use sample values.

![An illustrated island map with the Amber Gate selected and a Track route button](../../../../images/sunfall-atlas-en.png)

**Choose a destination.** The island and dotted trail are a [menu texture](gui-schema.md#layout-colors-textures-and-media). Clicking **Track route** runs `navigate-style: guide 0.5 164 -11.5 1`. Replace the first three numbers with a destination in your world.

![A cyan path, an orange arrow and a heading indicator 28 blocks from the gate](../../../../images/sunfall-route-en.png)

**Follow the road.** Close the map to see the cyan line trace walkable ground. The orange arrow points along the next segment. [Navigation](navigation.md) stops on arrival. The [restyled hotbar](native-gui.md) still shows the player's items and current selection.

![The Amber Warden with seven health bars left, the combat HUD and the hotbar](../../../../images/sunfall-warden-en.png)

**Face the warden.** The boss starts with 200 HP split across ten bars. At 133 HP, the counter reads `x7` and the current bar holds 13 HP. The skill keys illustrate a [HUD layout](overlays.md). The [boss bar](health-bars.md) tracks the entity's health.

## Two navigation cues

![Forge 1.20.1 route, direction arrow and remaining distance](../../../../images/forge-navigation.png)

**Forge 1.20.1** The cyan line follows walkable ground. The orange arrow points along the next segment. The distance above is straight-line distance, so detours can add steps.

![Third-person arrow on NeoForge 26.3](../../../../images/navigation-style-third.png)

**NeoForge 26.3** In third person the arrow moves above the character. [Navigation presets](navigation.md) can show either cue alone.

## Town maps

![NeoForge map with world markers](../../../../images/map.png)

**NeoForge 26.3** The [terrain map](map.md) shows sampled surfaces and fixed markers. Edge indicators can point to off-screen locations.

![Forge map alignment screen](../../../../images/forge-image-map.png)

**Forge 1.20.1** During [admin alignment](image-map.md) adjust opacity, compare the terrain and drag the image. Saving records a world offset specific to that world.

## Menus and health

![Furnace slots and progress on 26.3](../../../../images/native-furnace.png)

**NeoForge 26.3** The [vanilla furnace](native-gui.md) handles smelting and transfers. The engine draws slots and progress.

![Damaged boss with a half-full bar and x91 counter](../../../../images/health-damaged.png)

**NeoForge 26.3** The [100-bar boss](health-bars.md) has two HP per bar. At 181 HP the 91st bar is half full. Watch the color and count together. The same components draw overhead mob bars.

## Blocks, items and bones

![Custom ore and vanilla selection outline on 1.20.1](../../../../images/forge-ore.png)

**Forge 1.20.1** The cyan [custom block](custom-blocks.md) hides the stone mesh without changing the raycast volume. The server controls mining access and speed.

![Different head and hand models on 1.20.1](../../../../images/forge-appearance.png)

**Forge 1.20.1** Verify [inventory, held and equipped](item-models.md) appearances separately.

![Entity passenger locators on 26.3](../../../../images/render-seats.png)

**NeoForge 26.3** [Passenger locators](living-models.md) affect visible position. For a misaligned pose check the bone hierarchy, passenger index and scale.

## Particles and post-processing

![Particle ring on 1.20.1](../../../../images/forge-particles.png)

**Forge 1.20.1** A preset and Bedrock JSON define the [particles](particles.md). Check loops and fading in motion.

![Frost filter on 26.3](../../../../images/sky-frost.png)

**NeoForge 26.3** Frost affects the edges of the world view while the HUD stays sharp.

![Ripple on 1.20.1](../../../../images/forge-ripple.png)

**Forge 1.20.1** The red and white target gives a clear edge for checking displacement. See [sky and post-processing](sky-render.md) or return to [recipes](recipes.md).
