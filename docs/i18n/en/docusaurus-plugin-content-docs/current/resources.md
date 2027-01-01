# Resource packs and local cache

Put menu YAML in the backend's `gui/` and downloadable files in `plugins/NeigeEngine/resources/`. They use separate reload commands. Everything in the resource directory can reach players. Keep private scripts, plugin settings and databases elsewhere.

## Add an image

1. Put a 64 × 64 PNG at `plugins/NeigeEngine/resources/assets/neigeengine/textures/ui/badge.png`. Use lowercase names, digits and forward slashes.
2. Add this entry under `components` in [your first menu](first-menu.md). Omit `assets/neigeengine/` but keep `textures/` and the extension.
3. Reload the configuration and reopen the menu. Allow server resource packs for this server to activate the pack automatically.

```yaml
# Nest under components.
badge:
  # Load through the client resource manager.
  type: texture
  # Place on the right.
  x: 182
  # Align with prompt.
  y: 20
  # Display width.
  width: 20
  # Display height.
  height: 20
  # Asset reference.
  path: "neigeengine:textures/ui/badge.png"
```

Run `/neigeengine resources reload` for a replacement image at the same path. Use `/neigeengine reload` if YAML changed too. Model geometry, animation and particle JSON also use namespaces. Verify texture references and locators separately. See [fonts](resource-fonts.md).

## Persistent local base pack

Start in the active game directory. Put a PNG at the `badge.png` path below. The optional animation illustrates using multiple valid namespaces in one base pack.

```text
neige-engine/
  local-pack/
    pack.mcmeta
    assets/example/textures/ui/badge.png
    assets/neigeengine/animations/wave.json
```

Provide a `pack.mcmeta` for the current game version or omit it for in-memory defaults. To change directories, first place the same files under `packs/local-art/assets/`. Then save the following as UTF-8 in `neige-engine/local-pack.properties` under the game directory.

```properties
# Existing pack directory relative to the game directory, with forward slashes.
path=packs/local-art
```

Absolute paths, parent traversal, links and overlap with the download cache are rejected. An invalid override does not fall back to the default. The server cannot choose this path.

### Use and verification

In the backend file `plugins/NeigeEngine/gui/welcome-demo.yml`, add the following entry under `components` alongside `message`. If you used the download example above, replace the existing `badge` to avoid duplicate IDs.

```yaml
  # Component ID for the local badge.
  badge:
    # Draw an image by resource ID.
    type: texture
    # GUI pixels from the left edge of the panel.
    x: 182
    # GUI pixels from the top edge of the panel.
    y: 20
    # Display width in GUI pixels.
    width: 20
    # Display height in GUI pixels.
    height: 20
    # Namespace and path, omitting assets/ and the namespace directory.
    path: "example:textures/ui/badge.png"
```

1. Have an administrator run `/neigeengine reload` after editing menu YAML. For local directory, configuration or asset changes alone, press **F3+T** on the client. Open `/neigeengine open welcome-demo` and look for the badge at the top right.
2. Disable server packs and reconnect. The badge should still appear. Enable a user pack containing the same texture and reload to see the user version. Remove the test pack to restore the base version.
3. The read-only base loads on startup, stays hidden from the pack list and remains mounted across disconnects and server changes. The temporary session pack can override it. A visible base file replaces a download only when its size and SHA-256 match the server manifest. Stale downloads stay out of the temporary pack. Explicit development imports remain visible until a successful download for that path clears the import marker. Manual selections keep their priority.

Without a server manifest, use `isLocalPackLoaded()` and `has("assets/example/textures/ui/badge.png")` to check the base and its visible assets. The status field `local-pack-loaded` is separate from the session pack's `pack-loaded`. Reloads advance `getPackRevision()` for texture and animation caches. The server manifest and its fingerprint stay empty.

### Roll back the base pack

Restore the original `neige-engine/local-pack.properties`. If there was no file before, move it aside to return to the default directory. To disable the base entirely, move the override aside and temporarily rename the default `neige-engine/local-pack/` directory. Press **F3+T** and confirm that `local-pack-loaded` is `false`. Restore the previous `badge` or remove the new entry, then run `/neigeengine reload`. Keep the download cache and player pack settings intact.

## How downloads work

Startup and reload scan relative paths, byte counts and SHA-256 digests. Clients request only missing or changed entries. Put a package ID on line one of `.neigeengine-package` or `neigeengine.package` to group files under a package digest. The nearest marker wins in nested directories. Markers are never transferred as assets.

| Limit | Behavior |
| --- | --- |
| 64 MiB per file | Compress or split larger assets. Chunks are at most 256 KiB. The receiver checks total length and digest. |
| Default 8 MiB per player per 60 seconds | Each request counts the full file. Maximum 64 requests per window. For a file larger than the entire window, resize it or adjust `resources.auto-max-bytes`. |
| Automatic | `resources.auto-sync` controls delivery. `auto-window-ms` and `auto-max-bytes` have an effective minimum of 1. |
| Explicit | `ResourceCacheManager#push(player, path)` takes a manifest path and skips automatic throttling. Size, digest and client loading rules still apply. |
| 1.20.1 | Paper fragments resource chunks again. The client reassembles them before caching. See [version differences](compatibility-1201.md). |

## Load and remove

- Files persist in `neige-engine/resources/` under the active game directory. `assets/neigeengine/` maps to `neigeengine:`. Other files go under `files/`.
- With permission and a manifest, the client temporarily enables `neigeengine-local-resources`. It exposes only synchronized files in the current manifest and development imports from this run. Remove a server asset and reload to hide even a cached copy.
- Ask or Disabled preserves the player's choice. Manually unchecking the temporary pack prevents automatic reselection during that connection. Disconnect restores the original selection. Manually selected local packs read the whole directory. Check pack priority for collisions.
- Preview locally at `neige-engine/dev-resources/textures/ui/badge.png` with `/neigeengine resources refresh`. This imports the file and requests a fresh manifest. Move development files away and refresh again before testing player delivery.

Both loaders read texture `path`. Check vanilla paths, model formats and pack metadata separately for both releases. Prefer unique paths under `neigeengine:`.

## Downloaded but invisible

Verify path case and backend first. With a test mod check `neige-resources` for `pack-registered`, `applied` and `pack-loaded`. These indicate registration, synchronization and refresh, and actual resource manager loading. Check manifest and reported resource versions against [global settings](server-configuration.md). Retest on a client without development assets.
