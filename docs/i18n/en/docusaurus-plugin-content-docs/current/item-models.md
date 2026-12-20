# Items, equipment and block models

Enable the rules you need in `item-models/`. The [sample](../../../../../server-plugin/src/main/resources/item-models/example.yml) is disabled by default. Use a matching client and wait for resource negotiation. Put only public appearance data and conditions in these files. The server manages attributes, use permissions, drops and equipment effects.

## Select an appearance

- Top-level keys are custom rule IDs. Avoid spaces, slashes and the reserved word `restore`. Omitting `enabled` enables a rule. Each view takes the first matching rule with usable assets, ordered by file path and then declaration. Names, counts or components can distinguish stacks of one material. A rule can cover multiple materials.
- Automatic selection requires `item-condition` or `rule`. The former is a complete inline section and works alone. The latter references IDs in `item-conditions/` with `&&`, `||`, `!` and parentheses. With both fields, `rule` decides and only `this` tests the inline section. Missing or unknown conditions and malformed expressions reject the reload and preserve previous settings. Disabled entries skip validation and transmission.
- Under `views`, use `gui` for inventory and hotbar, `first-person` and `third-person` for held items, `ground` for drops and `fixed` for item frames. Give each a `preset` referencing a [model](../../../../../server-plugin/src/main/resources/models/example.yml) or [quad](../../../../../server-plugin/src/main/resources/sprites/example.yml). Unavailable assets or clips skip that view. Vanilla remains if no other rule matches.
- `clip` defaults to the preset. Views share the client clock. Each view has its own `scale`, `roll`, `yaw`, `pitch`, `x`, `y` and `z`. Scale first, then rotate in degrees and translate. An icon is one unit wide. World distance and anchor offsets do not affect item transforms.

The default `rule: diamond` refers to a [named condition](../../../../../server-plugin/src/main/resources/item-conditions/example.yml) accepting diamonds and emeralds. To restrict it to diamonds, keep `views` and use this section.

```yaml
  # Restrict material with an inline condition.
  item-condition:
    # Diamonds only.
    material: "equals: DIAMOND"
  # Also require the original named condition.
  rule: "this && diamond"
```

Put material restrictions inside `item-condition`. Top-level `material` selects legacy syntax where the material, condition and expression must all match and `this` is an ordinary named condition.

The server filters by negotiated capabilities. Material-only clients receive representable rules and manual costumes. Material checks are limited to uppercase equality and `all` or `any` groups. Clients without component support skip component or color-ignoring rules and associated costume commands.

![Held item and head appearance on Forge 1.20.1](../../../../images/forge-appearance.png)

## Equipment and costumes

Configure vanilla humanoid slots `head`, `chest`, `legs` and `feet` under `views`. If every view is equipment, omit conditions for manual costumes. `part` accepts `head`, `body`, `left-arm`, `right-arm`, `left-leg`, `right-leg`, `both-arms` and `both-legs`. By default helmets follow the head, chestplates the body, and leggings and boots draw once per leg. Full-body mob replacements take precedence.

After enabling the example, use `costume: head crystal-gear` on either side to equip yourself. `costume: head restore` resumes selection from actual equipment. Add-ons can call `effects.costume(viewer, target.getUniqueId(), "head crystal-gear")` for a specific viewer. The target must be loaded. Costumes override equipment rules and clear on unload, death or session exit. A client tracks costumes for up to 128 targets.

Head overrides hide the vanilla helmet, ordinary item and skull layers. Equipment can change underneath. Restoring selects the current equipment. Entities considered invisible by vanilla and spectators keep vanilla handling. See [render verification](render-load.md) for item frames and costume changes.

![Appearance on NeoForge 26.3](../../../../images/appearance.png)

## Block coordinates

Manual displays affect only the selected viewer. To attach models automatically to real stone placed by players, reference a model preset in [custom blocks](custom-blocks.md#automatic-models). Manual displays win. Removing one makes the client check the registered instance and select the latest automatic model.

Use `block-model: crystal 10 65 20` to display a model at the bottom center of a loaded block and `block-model: restore 10 65 20` to remove it. Add-ons can call `effects.block(viewer, "crystal 10 65 20")`. Coordinates must be integers. One display occupies each location. World offsets such as `offset-y` apply. A dimension change, chunk unload or change of block type clears it. It shares the world instance cap and preserves the chunk mesh, collision and interaction.

### Replace the vanilla mesh for one viewer

Append `replace`, as in `block-model: crystal 10 65 20 replace`. On the viewer's owning thread call `effects.block(viewer, "crystal 10 65 20 replace")`. Sending the four-part form again switches back to overlay. `block-model: restore 10 65 20` removes the model and restores the mesh. Clients without `BLOCK_REPLACEMENT` can still use the original commands. The server rejects `replace` for them.

Replacement requires a loaded static block mesh. Air, fluids, waterlogged blocks and blocks with block entities are excluded. Missing geometry, texture or clip on a new request restores vanilla at that position. Resource refresh removes only invalid models. State changes, chunk unload, world or server switches and stopping all effects also remove replacements. Hidden blocks keep drawing their models beyond the normal 128-block overlay cutoff to avoid holes.

Terrain compilation uses the client's rendering copy of a chunk. Replacement leaves actual data, saves, light, collisions and ray selection intact. Neighboring faces regenerate. Model and chunk pipelines differ, so allow affected sections to compile and upload. Both vanilla rendering paths were tested on NeoForge 26.3 and Forge 1.20.1. Verify third-party chunk renderers separately.

Resource refresh recompiles views and removes invalid costumes. Reloads and server changes resend rules. Add-ons must reapply temporary appearances for the new session. A successful send only confirms server acceptance. The target might be outside the viewer's field of view.

### Change an existing block model's animation

Use `block-animation: play <x> <y> <z> <clip>` from either side or `block-animation: reset <x> <y> <z>` to restore the preset's `clip`. Use integer block coordinates in the current world. Clip names from the model's `animations` file are case-sensitive, 1–128 characters, with no whitespace or control characters. Replaying restarts a clip. Resetting a model without a default clip returns it to its static pose.

Try these four independent operations with the built-in `crystal`. Substitute a loaded block near the viewer and trigger one line at a time.

```yaml
# Place a spinning crystal and keep the block mesh and interaction.
- 'block-model: crystal 10 65 20'
# Switch to pulse for periodic scaling.
- 'block-animation: play 10 65 20 pulse'
# Restart the preset spin without removing the crystal.
- 'block-animation: reset 10 65 20'
# Remove the entire model.
- 'block-model: restore 10 65 20'
```

On the viewer's thread call `EffectManager.blockAnimation(Player viewer, int x, int y, int z, String clip)`. For instance `effects.blockAnimation(viewer, 10, 65, 20, "orbit")` restarts a clip with locator events and `effects.blockAnimation(viewer, 10, 65, 20, null)` restores the preset. Empty strings fail. The player must be online with a ready connection supporting `ITEM_MODELS` and `BLOCK_ANIMATION` (2 in `capabilities-extra`). Older clients retain ordinary block displays. A `true` result acknowledges dispatch. The client checks target and resources.

Switches affect only that viewer's existing model at those coordinates in the current world, in either mode. Missing models, unloaded chunks, invalid blocks or dimension mismatches are ignored. Switching never loads chunks, changes collisions or opens containers. Unknown clips, invalid locators or failed attachments at time zero preserve the clip, attachments and mesh mask. Success releases old attachments and uses `blend-ticks`. Later resource errors or a refresh that removes the active clip follow block removal rules and restore the vanilla mesh.

Inspect `block:x, y, z` in `neige-effects.world` on the test client. After a switch, `age` keeps increasing, `clip-start` captures the starting `age` and `frames` counts from the new clip. `events` counts all attached events for the instance, while `attached` lists live attachments. Check `clip`, `sample-time`, `vertices` and mesh indices together.

## Verify block mesh replacement

Only the client terrain builder skips the vanilla model at the target. World blocks, collision and hit detection must remain unchanged.

Show two adjacent isolated stone blocks only to the observer in a local replica. Inspect actual compiled chunk index counts alongside the added models. Compare vanilla, overlay, replacement, restore, unloaded coordinates and missing assets. Check hit detection and collision and ensure changing the block or session clears the old mask. Invalidate development geometry and restore it through the server manifest. Withdraw the geometry again while keeping the cache. Only the first block with loadable geometry should stay hidden. Clean up temporary blocks and presets on exit.
