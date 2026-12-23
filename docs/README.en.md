# NeigeEngine English manual

[简体中文](README.md) · **English** · [Read online](https://neige7.github.io/NeigeEngine/en/) · [Sponsors](../README.en.md#sponsors)

NeigeEngine is free and open source for Minecraft 26.3 and 1.20.1. Join QQ group **1136761585** for community discussion. For usage questions, ask your agent to load the [project skill](../.agents/skills/neige-engine/SKILL.md#english) and consult the source. Open an issue for missing functionality.

## Run locally

This directory is the Docusaurus project. Use a full checkout so it can read `gradle.properties` and the adjacent modules' resources. No game, database or Java server is needed. Image dependencies require Node.js 22 or newer. Node.js 24 is the tested version. Run these commands here.

```bash
npm ci
npm start -- --locale en
```

Use `npm start` for the default Simplified Chinese preview. Run `npm run build` to generate both sites and their local search indexes. Run `npm run serve` to test the language menu, routes and search over HTTP. Chinese uses the site root and English uses `en/`.

For a subpath deployment set `DOCS_URL` to the origin and `DOCS_BASE_URL` to the path with leading and trailing slashes. For example, use this command in Git Bash.

```bash
MSYS2_ENV_CONV_EXCL=DOCS_BASE_URL DOCS_URL=https://neige7.github.io DOCS_BASE_URL=/NeigeEngine/ npm run build
```

Publish the contents of `build/` together. Allow revalidation of HTML and search indexes.

## GitHub Pages

Pushes to `main` that only update the READMEs, documentation site or skill still publish Pages. No engine version bump is needed. See [GitHub Actions](../README.en.md#github-actions) for the paths that skip the release workflow.

1. Push `main` and wait for [NeigeEngine Pages](../.github/workflows/pages.yml) to create or update the separate `gh-pages` branch. You can also push an existing local `gh-pages` branch.
2. In **Settings → Pages → Build and deployment** choose **Deploy from a branch**, select `gh-pages` and `/(root)`, then save. Use the address shown there.
3. Make later changes on `main`. The workflow uses Node.js 24 and derives URLs from the repository owner and name. It publishes static files and `.nojekyll` at the branch root and requests a Pages build. Leave generated files on `gh-pages` to the workflow.

Pages and releases use temporary GitHub credentials. Repository policy must allow Actions to write the relevant branch and tags. If Pages was disabled on the first push, rerun the workflow after selecting the branch.

## Maintain both languages

- Keep Chinese Markdown in this directory and same-name English pages in [the English content directory](i18n/en/docusaurus-plugin-content-docs/current/). Register each document once in [sidebars.js](sidebars.js). Use relative `.md` links and anchors matching local headings. Share [screenshots](images/) with localized descriptions, versions and reproduction steps.
- The [homepage](src/pages/index.js) uses Docusaurus `translate`. English text lives in [code.json](i18n/en/code.json), [navbar and footer files](i18n/en/docusaurus-theme-classic/) and [sidebar and sample labels](i18n/en/docusaurus-plugin-content-docs/current.json). Extract new strings with `npx docusaurus write-translations --locale en` and supply the translations. Both languages share [home](src/pages/index.module.css) and [site](src/css/custom.css) styles.
- The [catalog](scripts/catalog.js) links source resources to usage guides. The [generator](scripts/samples.js) creates both `samples/` directories at startup and build time and redirects source links to localized pages. YAML and JSON match the shipped assets. Add an [English migration guide](i18n/en/migrations/) with the same filename as each new bundled guide. Restart after source changes.
- Run `python -B .agents/skills/neige-engine/scripts/check_sources.py` at the repository root to check skill references and manual coverage. Run `npm run build` here to check links, anchors and images. Keep `node_modules/`, `.docusaurus/`, both generated `samples/` directories and `build/` out of commits.

## Browse by topic

- **Start here** · [Getting started](i18n/en/docusaurus-plugin-content-docs/current/getting-started.md) · [Installation and feature matrix](i18n/en/docusaurus-plugin-content-docs/current/compatibility-1201.md) · [Your first menu](i18n/en/docusaurus-plugin-content-docs/current/first-menu.md) · [Configuration recipes](i18n/en/docusaurus-plugin-content-docs/current/recipes.md) · [In-game gallery](i18n/en/docusaurus-plugin-content-docs/current/gallery.md) · [Upgrades and migration](i18n/en/docusaurus-plugin-content-docs/current/upgrades.md)
- **Installation and setup** · [Server configuration and control API](i18n/en/docusaurus-plugin-content-docs/current/server-configuration.md) · [Resource packs and local cache](i18n/en/docusaurus-plugin-content-docs/current/resources.md) · [Testing and troubleshooting](i18n/en/docusaurus-plugin-content-docs/current/testing-and-troubleshooting.md)
- **Interfaces and input** · [GUI configuration reference](i18n/en/docusaurus-plugin-content-docs/current/gui-schema.md) · [Forms and multiline editing](i18n/en/docusaurus-plugin-content-docs/current/gui-inputs.md) · [GUI variable synchronization](i18n/en/docusaurus-plugin-content-docs/current/gui-sync.md) · [Persistent slots](i18n/en/docusaurus-plugin-content-docs/current/storage.md) · [Custom item tooltips](i18n/en/docusaurus-plugin-content-docs/current/tooltips.md) · [HUDs and world panels](i18n/en/docusaurus-plugin-content-docs/current/overlays.md) · [Mob and boss health bars](i18n/en/docusaurus-plugin-content-docs/current/health-bars.md) · [Custom rendering for vanilla screens](i18n/en/docusaurus-plugin-content-docs/current/native-gui.md) · [Resource fonts for GUIs and HUDs](i18n/en/docusaurus-plugin-content-docs/current/resource-fonts.md)
- **Actions, variables and controls** · [Actions and Nashorn scripts](i18n/en/docusaurus-plugin-content-docs/current/actions-and-scripting.md) · [Action reference](i18n/en/docusaurus-plugin-content-docs/current/action-reference.md) · [Evaluators, conditions and nodes](i18n/en/docusaurus-plugin-content-docs/current/expressions.md) · [Server nodes and placeholders](i18n/en/docusaurus-plugin-content-docs/current/variables.md) · [Custom client nodes](i18n/en/docusaurus-plugin-content-docs/current/client-nodes.md) · [Mouse buttons, chords, sequences and remapping](i18n/en/docusaurus-plugin-content-docs/current/key-sequences.md) · [Client events](i18n/en/docusaurus-plugin-content-docs/current/events.md)
- **Items, entities and combat** · [Item matching and data components](i18n/en/docusaurus-plugin-content-docs/current/item-matching-audit.md) · [Entity conditions and rules](i18n/en/docusaurus-plugin-content-docs/current/entity-rules.md) · [Items, equipment and block models](i18n/en/docusaurus-plugin-content-docs/current/item-models.md) · [Mob models and animations](i18n/en/docusaurus-plugin-content-docs/current/living-models.md) · [Special weapons and combos](i18n/en/docusaurus-plugin-content-docs/current/weapons.md) · [Weapon animations by held item](i18n/en/docusaurus-plugin-content-docs/current/weapon-animations.md) · [Custom blocks](i18n/en/docusaurus-plugin-content-docs/current/custom-blocks.md)
- **Cameras and effects** · [Scene presets and playback](i18n/en/docusaurus-plugin-content-docs/current/effects.md) · [Camera focus and keyframes](i18n/en/docusaurus-plugin-content-docs/current/camera.md) · [Save and reload camera drafts](i18n/en/docusaurus-plugin-content-docs/current/camera-drafts.md) · [Bedrock particles](i18n/en/docusaurus-plugin-content-docs/current/particles.md) · [Spatial audio and world sprites](i18n/en/docusaurus-plugin-content-docs/current/world-media.md) · [Trails, block shockwaves and world GIFs](i18n/en/docusaurus-plugin-content-docs/current/trails.md) · [Per-player environment effects](i18n/en/docusaurus-plugin-content-docs/current/environment.md) · [Screen tint, vignette, blur and transitions](i18n/en/docusaurus-plugin-content-docs/current/screenfx.md) · [Six-sided skies and screen post-processing](i18n/en/docusaurus-plugin-content-docs/current/sky-render.md)
- **Maps and multiplayer** · [Maps, world markers and health bars](i18n/en/docusaurus-plugin-content-docs/current/map.md) · [Image maps and administrator alignment](i18n/en/docusaurus-plugin-content-docs/current/image-map.md) · [Walking navigation](i18n/en/docusaurus-plugin-content-docs/current/navigation.md) · [Region events](i18n/en/docusaurus-plugin-content-docs/current/regions.md) · [Proximity voice and optional channels](i18n/en/docusaurus-plugin-content-docs/current/voice.md) · [Revoke and restore access while stationary](i18n/en/docusaurus-plugin-content-docs/current/dynamic-access.md) · [NPC appearances and skill integrations](i18n/en/docusaurus-plugin-content-docs/current/integrations.md)
- **Development and extensions** · [Architecture and data flow](i18n/en/docusaurus-plugin-content-docs/current/architecture.md) · [NeigeEngine server API](i18n/en/docusaurus-plugin-content-docs/current/server-api.md) · [Connection state and listener cleanup](i18n/en/docusaurus-plugin-content-docs/current/lifecycle.md) · [Custom block identity API](i18n/en/docusaurus-plugin-content-docs/current/custom-blocks-api.md) · [Paper and Folia support](i18n/en/docusaurus-plugin-content-docs/current/paper-folia.md) · [Verify entity and item rendering](i18n/en/docusaurus-plugin-content-docs/current/render-load.md) · [Developing extensions](i18n/en/docusaurus-plugin-content-docs/current/extension-guide.md) · [Client protocol](i18n/en/docusaurus-plugin-content-docs/current/client-protocol.md) · [Source code and Codex](i18n/en/docusaurus-plugin-content-docs/current/source-guide.md)
