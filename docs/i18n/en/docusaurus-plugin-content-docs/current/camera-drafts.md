# Save and reload camera drafts

[Record a shot](camera.md) in the current world. After checking playback, export it locally for later edits. Changing worlds, disconnecting or reloading configuration clears memory but leaves exports on disk.

1. Record at least two frames in the original world, run `camera: finish` and stop playback.
2. Enter `/neigeengine camera export intro_1` in game. Verify the name and confirm to create `neige-engine/resources/camera-drafts/intro_1.json` in the game directory. Choose a new name such as `intro_2` if it exists.
3. Enter `/neigeengine camera load intro_1` to edit again. Confirmation triggers full validation before replacing the draft. Check the current world first because coordinates are absolute. Loading leaves playback idle. Preview with `camera: play`.

## Limits

- Both commands are client-only and require local confirmation before file access. Neither side accepts file operations via `camera:`. Drafts stay local. Names take 1–48 ASCII letters, digits, underscores or hyphens without an extension. Device names, paths and link redirection are rejected.
- Export creates new files only. With hard links, a completed temporary file is published atomically. Other filesystems use exclusive creation, where interrupted writes can leave an incomplete new file. Recording, draft playback and another file operation block new operations. Changing worlds, disconnecting, reloading or editing during a load invalidates the old result and preserves newer state. Disk work runs in the background.
- JSON follows camera presets with `space` set to `world`, `smooth` to `false` and `duration-ticks` to the last tick plus one. `path` needs 2–512 strictly increasing points, each with `tick`, `x`, `y`, `z`, `yaw`, `pitch`, `roll` and `fov-scale`. See [keyframe ranges](camera.md). Use UTF-8 and at most 256 KiB. Duplicate or missing fields, out-of-range values, wrong types and invalid time order fail validation.

## Verify

Use `CameraDraftFilesTest` to compare every original and reloaded keyframe, interpolation and duration. Cover malformed files, duplicate names, directory redirection and invalid ranges. In game, export a recording, check that bad files preserve the current draft and duplicate exports preserve the original file. Clear, reload and inspect the actual camera. Use unique temporary filenames.
