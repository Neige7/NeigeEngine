# Verify entity and item rendering

Test restoration during equipment changes, spectating, multiple passengers and concurrent entity rendering. Verify permission and rendering isolation for two viewers watching the same entities.

![Equipment on multiple entities in 26.3](../../../../images/render-outfit.png)

## Scope and evidence

- Use temporary, nonpersistent entities on a test server. Record model vertices, frame intervals, entity counts and client screenshots.

## Acceptance criteria

1. A matching item in a frame uses the fixed view. After switching items, vanilla frame submissions continue while the custom view count stops. Override a skull and chestplate separately, change equipment underneath and ensure removing the costume reveals the latest equipment.
2. Draw two passengers at separate seats. Hiding the second seat's bone should restore only that passenger's original position. After the first dismounts the second uses the first locator. Removing the model restores vanilla positioning.
3. Switch to third person and replace the local player's model. Spectator mode should submit no replacement geometry. Normal mode should resume drawing and removal should leave vanilla only. Restore game mode and camera afterwards.
4. Render the same 24 temporary mobs at one position in vanilla, replacement and restored states. Compare consecutive frame intervals, actual rendered entity counts, vertices, resource metrics and device VRAM readings when available. Document resource estimates separately from measured VRAM.

## Two-viewer load

Prepare 24 nonpersistent armor stands and two viewers at the same position.

1. Observe the same entities simultaneously. Test vanilla, first viewer only, both replacements, second viewer only and vanilla after unregistering the provider. Compare every denial against server permissions and both actual views.
2. Capture 48 consecutive frame intervals on each client per phase. Use local wall time to confirm at least half of the shorter window overlaps the other. Measure individual intervals with a nanosecond clock. Retain raw intervals, P50, P95, draw counts and resource readings. Check identical sets of 24 IDs when both viewers have replacements.
3. Revoking one viewer must preserve continuous drawing for the other. Unregistering restores both. After cleanup neither client should submit temporary entities or retain models. Stop probes and restore views. Retain existing block mesh, voice channel and pointer isolation checks.

Save synchronized screenshots from both clients at each phase to verify appearance and permissions.

### Compare frame intervals

Fix scene, camera, resolution, frame cap and render distance. Warm up, then alternate vanilla, replacement and restoration. Preserve raw intervals per window. Report median and slow-frame percentiles alongside hardware, loader and actual draw count. Measurements on one machine cannot predict performance everywhere.
