# Resource fonts for GUIs and HUDs

Set `font` on labels, buttons and checkboxes. Screens also support input `font` and top-level `title-font`. Minecraft resource-pack fonts require no system installation. Omit them for standard rendering.

## Add a font

Put the descriptor in `plugins/NeigeEngine/resources/assets/neigeengine/font/ui/score.json` and reference `neigeengine:ui/score` or `ui/score`. For bitmaps add a `bitmap` provider under `providers` with `file` set to `neigeengine:font/score.png`. Put the licensed image at `textures/font/score.png` in that namespace. Follow the game's glyph grid, height and baseline. TTF also needs a valid descriptor.

Reload the engine and enable server packs. Font names support client evaluators. Missing or `default` selects vanilla. Invalid IDs, unloaded fonts and missing glyphs fall back per character, then to the game's missing-glyph symbol.

### TrueType

Place a redistributable `score.ttf` under `resources/assets/neigeengine/font/ui/`. Write this adjacent `score.json`. File paths start at the namespace's `font/`. Reference the descriptor ID without extension in the GUI.

```json
{
  "providers": [
    { "type": "ttf", "file": "neigeengine:ui/score.ttf", "size": 12, "oversample": 1, "shift": [0, 0] }
  ]
}
```

This changes the title and editor only. EditBox retains click, selection and horizontal scrolling. Vanilla chat and other native fields stay unchanged.

```yaml
# Screen title.
title: "查询"
# Title font.
title-font: neigeengine:ui/score
# Components.
components:
  # Search field.
  query:
    # Editable line.
    type: input
    # Left offset.
    x: 8
    # Below title.
    y: 24
    # Width.
    width: 128
    # Height.
    height: 20
    # Reuse title font.
    font: neigeengine:ui/score
```

## Label example

Add under `components`.

```yaml
# Score.
score:
  # Label.
  type: label
  # Left offset.
  x: 16
  # Top offset.
  y: 18
  # Line width.
  width: 104
  # Room for two vanilla lines.
  height: 18
  # Font ID.
  font: neigeengine:ui/score
  # Align right.
  align: right
  # Wrap by glyph width.
  wrap: true
  # Clip overflow.
  clip: true
  # Dynamic label text.
  text: "今日积分 <score>"
```

- `align` supports `left`, `center`, `right`. Buttons center the block horizontally and vertically by default. Others align left. Checkboxes reserve the box and gap first.
- `wrap` and `clip` default off. Positive width wraps by measured glyphs. Explicit line breaks remain. Clipping needs positive width and height and respects ancestor viewports. Lines advance by logical game height.
- Each component caches its latest layout. Text, font, wrap width or glyph source changes recalculate it. Measurement and drawing share glyphs, even after refreshing an open HUD.
- Labels with `image-replacements` use the selected font for text runs and separate icon dimensions. Mixed labels, single-line inputs and titles retain their own layouts. Plain `align`, `wrap` and `clip` do not affect these paths.

## Fractional font sizes and styles {#ui-text}

On both 26.3 and 1.20.1, `label`, `button` and `checkbox` accept `font-scale` from `0.25` to `4`. Set defaults and exceptions under `sections.ui-text` for screens with multiple text components.

```yaml
# Screen extensions.
sections:
  # Label, button and checkbox text.
  ui-text:
    # Replace with an installed font ID if needed.
    default-font: "minecraft:default"
    # Default size multiplier.
    default-scale: 0.75
    # Disable shadows by default.
    default-shadow: false
    # Override the component named title-label.
    title-label:
      # Increase text size.
      font-scale: 1.1
      # Center vertically.
      valign: center
      # Move text down by half a design unit.
      dy: 0.5
```

Overrides by ID take priority over the component's own `font` and `font-scale`, followed by defaults. An explicit scale of `1` also overrides the default. Per-ID styles also accept `scale` (alias for `font-scale`), `shadow`, `valign` (`top`, `center`, `middle`, `bottom`), `dx` and `dy`. Wrapping accounts for the scale and clipping stays within the component bounds.

Unscaled text on regular screens retains its original sampling. For scaled custom fonts or adaptive screens, 26.3 uses a linear sampler for custom glyphs. Forge 1.20.1 temporarily enables linear filtering for the line's draw batch and restores it afterwards. Check the result with pixel fonts and mixed fallback glyphs.

## Tests and limits

### TrueType

Use a font containing only uppercase A. Change advance through reload and compare width and clicked caret position. Remove the file and check fallback. In `A中A` only the middle character should fall back. Check icon placement and pixels plus two clipped GIF frames in GUI and HUD. Restore resources, settings and player selection. Font collections, variable fonts and complex shaping remain untested.

### Bitmap

Deliver a single-glyph bitmap. Verify mixed glyphs, fallback, centering, right alignment, wrapping and clipping on both surfaces. Inspect `text-layout` under `neige-gui` and `neige-overlays`. `custom` and `fallback` count glyphs, `widths` and `origins` describe lines, `frames` and `layouts` count rendering and layout. Check visible magenta bounds separately.

Keep the HUD open. Change advance from 11 to 6. A width-24 label should shrink from two lines to one. Removing only the descriptor from the server manifest should give `custom` 0 and `fallback` 3. Restore all settings and pack preferences.
