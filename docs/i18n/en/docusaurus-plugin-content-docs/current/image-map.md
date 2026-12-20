# Image maps and administrator alignment

Align a custom PNG to known landmarks. North is up and the top left corresponds to the X and Z offsets. Dragging and transparency affect the preview until you save. Missing images fall back to terrain.

![26.3 alignment window with terrain and image overlaid on the left](../../../../images/image-map-drag.png)

## Configure a town image

Place a north-up PNG you may distribute at `plugins/NeigeEngine/resources/assets/neigeengine/maps/town.png` or use an existing pack resource ID. Maximum dimensions are 2048 pixels per side and file size 4 MiB. Loading occurs only while visible. Offset edits reuse the uploaded texture. Collapsing, refreshing, switching maps or disconnecting releases it. Missing, damaged, oversized or unloaded images leave terrain visible. Surface sampling budgets, distant caches and markers still apply.

Add this map to YAML under `plugins/NeigeEngine/maps/` or a subdirectory, or merge `image` into an existing map. Adjust world name and coordinates. Multiple matches follow [normal map selection](map.md). Run `/neigeengine reload`.

```yaml
# Map ID for the admin command.
town:
  # Enable this map.
  enabled: true
  # Limit to this world.
  world: "world"
  # World position and scale of the artwork.
  image:
    # Namespace and relative PNG path.
    texture: "neigeengine:maps/town.png"
    # Blocks covered by one source pixel.
    blocks-per-pixel: 0.5
    # World X at the left edge.
    offset-x: -128
    # World Z at the top edge.
    offset-z: -128
```

Determine scale first. A 512-pixel image spanning 256 blocks west to east uses `256 ÷ 512 = 0.5`. Allowed scale is `1/64` to `256` on both axes. X increases east and Z south. The top left of column `u`, row `v` is `X = offset-x + u × blocks-per-pixel` and `Z = offset-z + v × blocks-per-pixel`. Decimal offsets are allowed up to an absolute 30 million blocks. Use plain YAML numbers. Transparent pixels reveal terrain. Players and markers draw above the image.

## Align in game

1. Grant `neigeengine.map.align` to the administrator (OP by default). Ensure the target wins by world, [player conditions](server-configuration.md#player-conditions) and configuration order. Stand near visible landmarks, expand the map, check that the image loaded and run `/neigeengine map align town`.
2. The left preview overlays terrain and artwork. Move the transparency slider fully right for terrain or fully left for the image. If the image is off-screen, click “图片居中” (center image) to place its center over the center of the block underfoot.
3. Left-drag to align roads or wall corners. Use the wheel or plus and minus buttons to zoom both layers together up to 8×. This only changes preview precision. If distant features still drift, check orientation and `blocks-per-pixel`.
4. “重置” (reset) restores opening coordinates. “取消” (cancel) or Esc discards edits. “保存” (save) writes changed offsets to the displayed three decimal places, preserving full precision for unchanged coordinates. Other viewers normally receive updates within 20 ticks without a reload. Transparency and zoom are temporary.

An alignment session lasts 5 minutes. The server accepts submissions only from the authorized player for the same map, world and connection. Reopen after reload, server change, permission loss or another editor saving first. For external edits, review and reload first. To preserve comments, line endings and unrelated maps, only the two directly declared UTF-8 YAML numbers are edited. Avoid shared anchors, merges and duplicate keys on these nodes. Saving requires a writable directory and same-directory atomic replacement.

## Upgrade and verify

Missing `image` or empty `texture` displays terrain. Images and alignment require `IMAGE_MAP` bit `131072` on both sides. Session-checked controls carry only the resource ID, scale and coordinates. Image transfer uses existing resource authorization. For PNG-only changes use `/neigeengine resources reload`.

Reopen after saving to check placement. Visit two distant landmarks and compare the player marker with actual positions. If error varies with distance, recheck scale and orientation.
