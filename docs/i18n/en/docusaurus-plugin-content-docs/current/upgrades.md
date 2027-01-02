# Upgrades and migration

**[1.12.0](../../../../../server-plugin/src/main/resources/migrations/1.12.0.md)** adds [long-distance walking routes](navigation.md#long-distance-navigation) on both clients. No manual migration is required. After updating the mod, `partial` indicates that only a segment has been verified.

**[1.11.0](../../../../../server-plugin/src/main/resources/migrations/1.11.0.md)** adds a local base pack, tooltip queries, item previews, text fitting, mouse actions and Enter submission on [both game versions](compatibility-1201.md#gui-previews). No manual migration is required. Keep a visible submit button for older clients and update clients before enabling new gestures.

**[1.10.1](../../../../../server-plugin/src/main/resources/migrations/1.10.1.md)** updates the [client script engine](actions-and-scripting.md) to Nashorn 15.11.10 on both game versions. No manual migration is required. Update the mod, restart the client and check button actions and post callbacks.

**[1.10.0](../../../../../server-plugin/src/main/resources/migrations/1.10.0.md)** adds player animation, plaintext YSM projects and weapon phases on [both versions](compatibility-1201.md#player-motion). No manual migration is required. Update viewers' mods before enabling new presets. Clients receive project files in plaintext.

**[1.9.0](../../../../../server-plugin/src/main/resources/migrations/1.9.0.md)** brings [custom chat, player head models, pose holds, entity and held item glow and model bloom](compatibility-1201.md#bloom-180) to Forge 1.20.1. No manual migration is required. Upgrading from 1.8.0 only prints a notice. Existing glow settings now take effect on updated Forge clients.

**[1.8.0](../../../../../server-plugin/src/main/resources/migrations/1.8.0.md)** adds [model bloom](effects.md#model-bloom) on 26.3. No manual migration is required. Upgrading from 1.7.0 prints a notice and keeps existing presets. Update the client mod before enabling bloom on individual models.

**[1.7.0](../../../../../server-plugin/src/main/resources/migrations/1.7.0.md)** adds [scene instances](effects.md#scene-placement), [camera timing](camera.md#camera-timing) and [client surfaces](extension-guide.md#client-surfaces). No manual migration is required. Upgrading from 1.6.0 prints a notice. Keep existing configuration and update the matching mod before using the new features. Check the [platform differences](compatibility-1201.md#extensions-170).

**[1.6.0](../../../../../server-plugin/src/main/resources/migrations/1.6.0.md)** adds [layered costumes, bone colors and RGB masks](item-models.md#costume-layers) to 26.3 and 1.20.1. No manual migration is required. Upgrading from 1.5.0 only prints a notice. Keep the original four-slot actions and update the client to use the new syntax.

To try step 3 of the upgrade guide on a test server, use the optional [Wing Atelier](gallery.md#wing-atelier). Check armor, both layers, colors and individual removal. The sample is a separate download.

**[1.5.0](../../../../../server-plugin/src/main/resources/migrations/1.5.0.md)** adds [adaptive screens](gui-schema.md#ui-stage), [HUD layer controls](overlays.md#ui-hud), [font scaling](resource-fonts.md#ui-text) and [local sounds](action-reference.md#client-state) on both platforms. No manual migration is required. Update the clients, opt in per screen and recheck existing entity previews and custom fonts.

**[1.4.1](../../../../../server-plugin/src/main/resources/migrations/1.4.1.md)** fixes missing [tooltip](tooltips.md) item data, stale content during continuous hover, inventory icons showing through tooltips on Forge and extra clicks when dragging across [mapped slots](storage.md). Update the client mod. No manual migration is required. Upgrading from 1.4.0 prints a notice without creating a directory.

**[1.4.0](../../../../../server-plugin/src/main/resources/migrations/1.4.0.md)** adds [split Bedrock keyframes](effects.md#bedrock-keyframes), bone visibility and [particle channels](particles.md). No manual migration is required. An upgrade from 1.3.0 prints a notice without creating a directory. At the exact timestamp a split key now uses `post`. Update clients and check clip transitions, locator motion and resource reloads. Locator offsets still default to model units.

**[1.3.0](../../../../../server-plugin/src/main/resources/migrations/1.3.0.md)** adds optional [shader materials](effects.md#pbr-study) and [model expressions](effects.md#model-molang). No manual migration is required. An upgrade from 1.2.0 prints a notice without creating a directory. After updating clients, check previously ignored animations, normal direction and resource reloads. Players install shader mods separately.

**[1.2.0](../../../../../server-plugin/src/main/resources/migrations/1.2.0.md)** adds [model animation and materials](effects.md#model-animation). No manual migration is required. Update the client mods and check existing vertical strips, `_e.png` siblings and model expressions. An upgrade from 1.1.0 prints a notice without creating a migration directory.

**[1.1.0](../../../../../server-plugin/src/main/resources/migrations/1.1.0.md)** adds [Blockbench Generic Models](effects.md#blockbench). Existing Bedrock assets need no manual migration. Update player clients before enabling the new format. On existing servers, add a separate preset using the example.

**[1.0.9](../../../../../server-plugin/src/main/resources/migrations/1.0.9.md)** lets both clients adjust [Bedrock model limits](effects.md#bedrock-model-complexity-limits) with unchanged defaults. It also fixes a startup failure caused by missing `ResourceLocation` methods on some Forge 47.x builds. Update the client mod and restart the game. No manual migration is required.

**[1.0.8](../../../../../server-plugin/src/main/resources/migrations/1.0.8.md)** adds `MySQLSaferModified-1.2.7.jar` to [GitHub Releases](https://github.com/Neige7/NeigeEngine/releases). Keep your existing copy if you already have this version. No manual migration is required.

**[1.0.7](../../../../../server-plugin/src/main/resources/migrations/1.0.7.md)** improves [walking navigation](navigation.md) on updated clients. Searches avoid duplicate work and may find an equally short route with fewer turns. No manual migration is required.

**[1.0.6](../../../../../server-plugin/src/main/resources/migrations/1.0.6.md)** adds the Sunfall sequence to the [in-game gallery](gallery.md) in both languages. Default resources are unchanged. No migration is required.

**[1.0.5](../../../../../server-plugin/src/main/resources/migrations/1.0.5.md)** adds a GitHub link to the navigation bar and homepage. No migration is required.

**[1.0.4](../../../../../server-plugin/src/main/resources/migrations/1.0.4.md)** adds an English manual and README. Simplified Chinese remains the default. Publish the root and `en/` together. No game configuration or data migration is required.

**[1.0.3](../../../../../server-plugin/src/main/resources/migrations/1.0.3.md)** adds [bStats](server-configuration.md#bstats) using the shared backend setting. No migration is required.

**[1.0.2](../../../../../server-plugin/src/main/resources/migrations/1.0.2.md)** renames GitHub Release files. Use the comparison table to replace JARs without duplicates. Adjust download scripts if needed. Configuration and data remain compatible.

**[1.0.1](../../../../../server-plugin/src/main/resources/migrations/1.0.1.md)** updates the site icon. No migration from 1.0.0 is required.

**[1.0.0](../../../../../server-plugin/src/main/resources/migrations/1.0.0.md)** is the first open source release. Follow [Getting started](getting-started.md) for a fresh installation.

## Before updating

1. Record game, engine and loader versions. Back up plugins, proxy, client mod, configuration, database and worlds.
2. Choose matching [artifacts](compatibility-1201.md). Stop the server, replace the complete set and retain data directories.
3. Check resources, keys, screens, item conditions, slot storage and backend switching in isolation. Use a world copy for persistent blocks.

## Startup messages

The plugin reads `plugins/NeigeEngine/version.txt` at startup and updates it once the server finishes starting. Restarting the same version suppresses duplicate notices. Existing files without a marker count as an unversioned installation. Downgrades and unparseable versions preserve the existing state.

| Severity | Meaning | Response |
| --- | --- | --- |
| Info | No migration, release notes only, or affected settings absent | Read the summary and check relevant features |
| Warning | Matching configuration or unreadable file | Check the paths and fields reported |
| Severe | Breaking change or failed version check | Address high-risk changes or file access, then verify before reopening |

## Ask an agent to migrate

When action is needed, the data folder gains `迁移指导YYYYMMDD_1/`. Existing files or directories increment the suffix. The console prints the full path of the new `README.md`, which lists summaries, findings and guides by version.

Give your agent that README. Have it identify and back up affected files, apply guides in order, then test reload, reconnect and in-game behavior. The marker records notification only. Never advance it by hand. Roll back binaries, settings and data from the same backup.
