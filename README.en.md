# NeigeEngine 1.12.0

[简体中文](README.md) · **English**

**NeigeEngine is a free, open source Minecraft engine for 26.3 and 1.20.1.** Define gameplay on the server with YAML, NeigeItems actions and conditions. A matching client mod renders menus, models, particles and routes, and handles player input.

[English manual](https://neige7.github.io/NeigeEngine/en/) · [Installation](docs/i18n/en/docusaurus-plugin-content-docs/current/getting-started.md) · [First menu](docs/i18n/en/docusaurus-plugin-content-docs/current/first-menu.md) · [Gallery](docs/i18n/en/docusaurus-plugin-content-docs/current/gallery.md) · [Codex skill](.agents/skills/neige-engine/SKILL.md#english) · [Sponsors](#sponsors) · [GPLv3](LICENSE)

[![Trying Moon tide in the Wing Atelier on NeoForge 26.3](docs/images/sunfall-atelier-en.png)](https://neige7.github.io/NeigeEngine/en/gallery/#wing-atelier)

**[Download the Wing Atelier](https://neige7.github.io/NeigeEngine/downloads/NeigeEngine-Sunfall-Atelier.zip)** · [Compare wing poses and shaders](https://neige7.github.io/NeigeEngine/en/gallery/#wing-skinning) · [See ground navigation on Forge](docs/images/forge-navigation.png)

Merge the sample files on a test server, reload, reconnect and run `/neigeengine open sun-atelier-en`. Pick a palette, remove the halo and switch to third person to see the wings move. Both versions use the same files. Shaders are optional.

Both clients load [Blockbench Generic Models](docs/i18n/en/docusaurus-plugin-content-docs/current/effects.md#blockbench) and Bedrock geometry. The bundled `prism.bbmodel` demonstrates mesh faces, rotated UVs, multiple textures and skeletal animation.

Try [aurora.bbmodel](docs/i18n/en/docusaurus-plugin-content-docs/current/effects.md#model-animation) for global and quaternion rotations, weighted skinning, animated textures and a separate emission pass. Both formats share [MoLang animation expressions](docs/i18n/en/docusaurus-plugin-content-docs/current/effects.md#model-molang). Generic Models support optional [LabPBR shaders with Iris and Oculus](docs/i18n/en/docusaurus-plugin-content-docs/current/effects.md#pbr-study).

1.12.0 adds [long-distance walking routes](docs/i18n/en/docusaurus-plugin-content-docs/current/navigation.md#long-distance-navigation) to both clients. For destinations more than 160 steps away, the client plans in segments and extends the route as chunks load. Update the mod for your game version and keep your existing commands and presets. [No manual migration is required](docs/i18n/en/migrations/1.12.0.md).

1.11.0 adds a [persistent local resource pack](docs/i18n/en/docusaurus-plugin-content-docs/current/resources.md), [tooltip nodes](docs/i18n/en/docusaurus-plugin-content-docs/current/tooltips.md), [item previews, text fitting and mouse actions](docs/i18n/en/docusaurus-plugin-content-docs/current/gui-schema.md), and [editor styles and conditional Enter submission](docs/i18n/en/docusaurus-plugin-content-docs/current/gui-inputs.md) for both game versions. [No manual migration is required](docs/i18n/en/migrations/1.11.0.md). Update both the client and backend before enabling the new options.

In 1.10.1 both client mods bundle Nashorn 15.11.10, matching NeigeItems 1.22.3. Update the mod for your game version and restart the client. [No manual migration is required](docs/i18n/en/migrations/1.10.1.md).

In 1.10.0 both clients support [layered player motion, controllers, dynamic bones, hand anchors and first-person arms](docs/i18n/en/docusaurus-plugin-content-docs/current/living-models.md) and [weapon strikes, charging, cancellation and release](docs/i18n/en/docusaurus-plugin-content-docs/current/weapon-animations.md). See [compatibility](docs/i18n/en/docusaurus-plugin-content-docs/current/compatibility-1201.md#player-motion) for the experimental plaintext YSM spec 2 subset.

As of 1.9.0 both Forge 1.20.1 and NeoForge 26.3 support [custom chat and player heads](docs/i18n/en/docusaurus-plugin-content-docs/current/extension-guide.md#client-surfaces), [vanilla pose holds and recovery](docs/i18n/en/docusaurus-plugin-content-docs/current/camera.md#camera-timing), [held item and entity glow](docs/i18n/en/docusaurus-plugin-content-docs/current/item-models.md) and [model bloom](docs/i18n/en/docusaurus-plugin-content-docs/current/effects.md#model-bloom). Use the existing emission layer or a separate mask for narrow and wide halos and control both with `entity-glow`.

## Installation

Download a matching `ServerPlugin` and `ClientMod` from [GitHub Releases](https://github.com/Neige7/NeigeEngine/releases). If you use Velocity, also download `Velocity-ProxyPlugin`. Both game versions use the same proxy plugin. Move older JARs out of the loader directories before upgrading.

| Minecraft | Backend | Client | Java for game and backend |
| --- | --- | --- | --- |
| 26.3 | Paper or Folia | NeoForge 26.3.0.117 | 25 |
| 1.20.1 | Paper build 117 | Forge 47.4.1 | 17 |

Download `MySQLSaferModified-1.2.7.jar` under **Assets** on the same release. It is identical to the [file in libs](libs/MySQLSaferModified-1.2.7.jar). Install one copy in each backend's `plugins/` directory alongside NeigeItems and the matching NeigeEngine plugin. Obtain NeigeItems separately. Configure the database and install the matching mod in each player's game instance. Install the optional proxy plugin on Velocity running Java 25. See the [version guide](docs/i18n/en/docusaurus-plugin-content-docs/current/compatibility-1201.md).

Backends report [basic usage statistics](docs/i18n/en/docusaurus-plugin-content-docs/current/server-configuration.md#bstats) via the bStats library in NeigeItems (project `36170`). To opt out, set `enabled: false` in `plugins/bStats/config.yml` and restart the backend. Other plugins share this setting.

## Ask your own agent

**Neige (QQ 2468629609) developed this project entirely with AI.** Join QQ group **1136761585** for community discussion. The author does not provide private support for usage or configuration questions.

1. Clone the full repository. Open its root in Codex or another agent that supports skills.
2. Ask the agent to load the bundled [neige-engine skill](.agents/skills/neige-engine/SKILL.md#english). Codex can discover project skills directly. If needed, ask it to read that file and the relevant references.
3. Specify your game version, use case and expected behavior. Ask the agent to check its answer against the current source and manual. Try this prompt.

> $neige-engine I use Paper 1.20.1 and Forge. Create a custom tooltip for one specific item. Give me the full configuration, file paths, reload command and a way to verify it.

The author recommends frontier models from OpenAI, Anthropic or Google for reading source and editing configuration, and advises against using DeepSeek (DS), Doubao or GLM for this project.

If the engine cannot support your use case, [open an issue](https://github.com/Neige7/NeigeEngine/issues) with the scenario, expected behavior and what you tried. For bugs, include versions, minimal reproduction steps and redacted errors.

## Sponsors

Thank you to our sponsors! Each donation helps us develop and maintain NeigeEngine, NeigeMobs, NeigeDungeon and [NeigeAttribute](https://github.com/Neige7/NeigeAttribute).

| Sponsor | Contribution |
| --- | ---: |
| ki | CNY 2200 |
| 11 | CNY 500 |
| fake | CNY 426 |
| 今夕 | CNY 100 |
| 扎啤奶蛙 | CNY 100 |
| 云 | CNY 100 |
| 午夜 | CNY 100 |
| 枕头 | CNY 100 |
| 绝世嘉豪 | CNY 100 |

If you find NeigeEngine, NeigeMobs, NeigeDungeon or NeigeAttribute useful, you can [support Neige on Afdian](https://ifdian.net/a/Neige).

## Development

- [Prepare the game libraries and install the Nashorn 15.11.10 fork with its POM](docs/i18n/en/docusaurus-plugin-content-docs/current/getting-started.md#5-build-from-source) in local Maven. Use JDK 25 to run `bash gradlew buildBoth` or `gradlew.bat buildBoth` on Windows. Each module writes JARs to `build/libs/`.
- Gradle resolves NeigeItems from Maven. This repository includes the full MySQLSaferModified plugin. Both dependencies are compile-only and must be installed separately at runtime.
- In `docs/`, run `npm ci`. Preview English with `npm start -- --locale en` or Chinese with `npm start`. Run `npm run build` for both. See [source navigation](docs/i18n/en/docusaurus-plugin-content-docs/current/source-guide.md) and the [server API](docs/i18n/en/docusaurus-plugin-content-docs/current/server-api.md).

## GitHub Actions

If a push to `main` only changes the root `README.md`, `README.en.md`, or files under `docs/` or `.agents/skills/`, Pages still updates the site and GitHub Actions skips the engine build and release.

If the push changes any other file, the [release workflow](.github/workflows/release.yml) prepares game libraries and runs `buildBoth` with the Wrapper. After tests pass, the release includes both plugin and mod pairs, the shared Velocity plugin and a separate MySQLSaferModified JAR.

Update `version` in `gradle.properties` before a release. The first build of a version uses the version as its tag, for example `1.0.0`. Later commits for that version get prerelease tags like `1.0.0-build.<commit>`. Rerunning an already published commit skips publication.

The [documentation workflow](.github/workflows/pages.yml) updates `gh-pages` separately. For initial setup, select the root of that branch in [Pages settings](docs/README.en.md#github-pages). Both workflows also support manual runs on `main` from Actions.

## License

NeigeEngine uses the [GNU General Public License version 3](LICENSE) (`GPL-3.0-only`). Third-party components retain their respective licenses and copyright notices.

[EntityStudio’s hierarchical pathfinding](https://github.com/Low-Drag-MC/EntityStudio/tree/028be6176d35d467569585c69fa7b7e1a6609662/src/main/java/com/lowdragmc/entitystudio/core/navigation) ([Copyright (c) 2026 KilaBash](https://github.com/Low-Drag-MC/EntityStudio/blob/028be6176d35d467569585c69fa7b7e1a6609662/NOTICE), [LGPL-3.0-only](https://github.com/Low-Drag-MC/EntityStudio/blob/028be6176d35d467569585c69fa7b7e1a6609662/LICENSE)) inspired the design of long-distance navigation. NeigeEngine implements it independently using its own walking pathfinder and does not link to or distribute EntityStudio code or assets.
