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

## Hand views and emissive layers

Since 1.7.0, `views` accepts `first-person-left`, `first-person-right`, `third-person-left` and `third-person-right`. Check the specific side first, then the general view. To hide a matched held item, use `hidden: true` in the hand view and omit `preset`. The first matching rule in each view wins, including hidden entries. Visible models accept `scale-x`, `scale-y`, `scale-z` and `mirror-x`. First-person views can also specify `motion-track`.

The `actor` view needs a `locator`. Use `mask-bone` to hide a bone. For two-hand placement set `palm`, `support` and a `reach` between 2 and 256 together. Set `emissive` for an explicit Bedrock emissive texture. On both clients use the actions `entity-glow: start` and `entity-glow: stop`. For a default profile, define an entry in `effect-extensions/` with both ID and `type` set to `entity-glow` and use `settings: 'set@enable=true@strength=1.2@radius=3'`.

## Equipment and costumes

Configure vanilla humanoid slots `head`, `chest`, `legs` and `feet` under `views`. If every view is equipment, omit conditions for manual costumes. `part` accepts `head`, `body`, `left-arm`, `right-arm`, `left-leg`, `right-leg`, `both-arms` and `both-legs`. By default helmets follow the head, chestplates the body, and leggings and boots draw once per leg. Full-body mob replacements take precedence.

After enabling the example, use `costume: head crystal-gear` on either side to equip yourself. `costume: head restore` resumes selection from actual equipment. Add-ons can call `effects.costume(viewer, target.getUniqueId(), "head crystal-gear")` for a specific viewer. The target must be loaded. Costumes override equipment rules and clear on unload, death or session exit. A client tracks costumes for up to 128 targets.

Head overrides hide the vanilla helmet, ordinary item and skull layers. Equipment can change underneath. Restoring selects the current equipment. Entities considered invisible by vanilla and spectators keep vanilla handling. See [render verification](render-load.md) for item frames and costume changes.

### Named costume layers and local colors {#costume-layers}

The [Wing Atelier](gallery.md#wing-atelier) includes the menu, models and mask for both versions. Try a color, choose **No halo** to remove one layer, then **Reset** to clear the other.

Starting with 1.6.0, both 1.20.1 and 26.3 clients support `COSTUME_LAYERS` (32). Define `views.head` for both `hair` and `hat` in the item model catalog. Use the exact bone names from your model.

```yaml
- "costume: head:hair@1 hair"
- "costume: head:hat@2 hat"
- "costume: head:hair@1 hair Left=FF8080 Right=80C0FF"
- "costume: head:hat@2 restore"
```

Use `view:name@layer model bone=RRGGBB ...`. Choose head, chest, legs or feet and set the attachment with the existing `part` option. Omitting @layer selects zero. Explicit layers range from 1 to 255. Slot and bone names accept 1–48 letters, digits, underscores, periods or hyphens. The full key includes view and layer. Reuse a key to replace its model or specify another layer to stack models. Restore each key separately.

Each target accepts 32 extra layers. They submit after standard equipment in ascending layer order, then by full key. Depth testing still applies. Offset overlapping surfaces in the view. Extra layers preserve armor. Original slots retain their masking behavior. Full entity replacements still take precedence.

Supply up to 16 distinct bone colors per command. Six hexadecimal RGB digits multiply the base texture and preserve alpha and separate emission. Children inherit their nearest ancestor’s color unless overridden. Reissue a model without colors to reset. Bedrock and free models use geometry groups for coloring, independent of skin weights. Missing bone names have no effect. Original slots also support colors. The server only sends plain original commands to older clients.

#### Per-pixel RGB masks

Use three colors for areas on the same bone. Supply a PNG through the resource pack or the server's `resources/assets/neigeengine/textures/` directory.

```yaml
hat:
  views:
    head:
      preset: my-hat
      dye-mask: neigeengine:textures/hat_mask.png
      dye-texture: 0
```

Send `costume: head:hat@2 hat @r=80FFFF @g=FF80FF @b=FFFF80`. Each mask channel weights a six-digit RGB multiplier. Omitted channels keep the original color. Reissue the model without channel colors to reset. Bone colors multiply the result across the entire group.

- Black or fully transparent pixels preserve the base texture. Weights exceeding 255 in total are normalized. Mask alpha scales coverage and base alpha stays intact. Use a light grayscale base for brighter dyes.
- Match the base PNG dimensions for Bedrock. For free models, select one zero-based texture index per view with `dye-texture` (default 0). Match the pixel dimensions of one source frame. The same mask repeats on each frame. Separate emission remains unchanged.
- Use a string for `dye-mask` and a nonnegative integer for `dye-texture`. The server rejects invalid types and negative indices on reload, keeping the previous configuration. A missing texture, mismatched mask size or exhausted budget leaves the base texture visible.
- The client creates up to one variant per tick. Layers with the same view and mask colors share one texture even if their bone colors differ. Limits are 64 variants and 8,388,608 pixels total, counting PBR three times. Removing the last reference releases the variant. A resource refresh rebuilds worn variants. Leaving the session clears them all.

#### In-game comparison

The armor stand keeps its helmet model. Two extra layers are offset to either side. On the left, a solid red mask selects `@r=00FF00`, turning the main shape green. On the right, `root=FF0000 ring=0000FF` colors the body and ring separately.

![Bedrock models on NeoForge 26.3 with a helmet and two tinted layers](../../../../images/costume-layers.png)

The free model on 1.20.1 uses the same colors. On the left, only the main texture at index 0 changes. The ring uses a different texture and keeps its gold color.

![Free models on Forge 1.20.1 with separate colors for the ring and body](../../../../images/forge-costume-layers.png)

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
