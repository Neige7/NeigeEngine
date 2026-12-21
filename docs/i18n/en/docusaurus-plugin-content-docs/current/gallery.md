# In-game gallery

These 854 × 480 captures come from clients connected to an isolated test server. Blocks, positions, keys and items were staged for the tests. You can replace the example assets.

For a one-file project, try the [before and after menu example](first-menu.md#check-both-sides).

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
