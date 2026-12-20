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
