# Spatial audio and world sprites

Place a brief luminous marker ahead and play a chime. First installation includes [`chime`](../../../../../server-plugin/src/main/resources/sounds/example.yml) and [`marker`](../../../../../server-plugin/src/main/resources/sprites/example.yml). They share IDs with models and cameras. For ordinary GUI images see [texture components](gui-schema.md). For animated files and fixed planes see [world GIFs](trails.md).

## Bind both presets to one key

Create `keys/mark.yml` and check for conflicts. Reload in game, close menus, hold V to view the sprite and release to stop early. Local actions suffice for personal feedback. For server-selected listeners, run server actions for the relevant viewers.

```yaml
# Independent sample key.
preview-beacon:
  # Enable this binding.
  enabled: true
  # Main key V.
  key: key.keyboard.v
  # Start both presets locally.
  actions:
    # Affect this viewer only.
    client:
      # Display the sprite and play an amethyst chime on press.
      press: ["play-effect: marker", "play-effect: chime"]
      # Clean up only these two IDs on release.
      release: ["stop-effect: marker", "stop-effect: chime"]
```

![Crystal and world quad in a 26.3 scene](../../../../images/scene.png)

The screenshot includes an additional model. The binding above triggers only the sprite and sound. To follow a weapon, connect the marker to [model locators and animation timestamps](effects.md).

## Sound

Define sounds in `sounds/`. Set `sound` to a registered **sound event ID** such as `minecraft:block.amethyst_block.chime`. The game uses the player audio category. Custom audio requires a resolvable event in the active pack in addition to the audio file.

| Parameter | Default | Usage |
| --- | --- | --- |
| `volume` | 1 | Range 0–4. Check placement and mixer category at 1 or below first |
| `pitch` | 1 | Range 0.5–2 |
| `loop` | false | Play once or loop until stop or expiry |
| `duration-ticks` | 60 | Instance lifetime of 1–72000 ticks. Expiry interrupts longer sounds. Shorter one-shots end naturally |

Audio follows the anchor and requires an existing target at startup. `chime` uses volume 0.6 for at most 36 ticks. For multiple sounds on a model, schedule `sound_effects` in seconds with a preset ID in `effect` and a bone locator in `locator`. Device authorization for [live voice](voice.md) is separate.

## World sprites

In `sprites/` choose `texture` for a single image or `frames` for a sequence. Check namespace, path, case and extension for every frame. The built-in `marker` alternates two textures at 5 ticks each, roughly half a second per loop at 20 ticks per second.

| Parameter | Default | Usage |
| --- | --- | --- |
| `frames` | None | Ordered list of 1–256 texture IDs. When present, the list supplies the images |
| `frame-ticks` | 2 | Hold each frame for 1–72000 ticks |
| `loop` | true | Disable to hold the last frame until expiry |
| `width`, `height` | 1 | Size in world blocks, clamped to 0.001–64 per axis |
| `roll` | 0 | Rotation in degrees around the center, still facing the camera |
| `distance`, `offset-x/y/z` | 3, 0 | Initial forward distance and world-axis offsets. The sample raises the marker with `offset-y: 0.95` |

## Missing visuals or audio

Play one preset at a time. Check reload and delivery, then verify the sound event and **every** texture. Replaying an ID resets time. World changes and stopping should remove old instances. Null audio output can confirm playback and stop behavior only.
