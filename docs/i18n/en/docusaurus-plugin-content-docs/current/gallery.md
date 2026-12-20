# In-game gallery

These 854 × 480 captures come from clients connected to an isolated test server. Blocks, positions, keys and items were staged for the tests. You can replace the example assets.

For a one-file project, try the [before and after menu example](first-menu.md#check-both-sides).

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
