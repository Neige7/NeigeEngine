# Source code and Codex

Start from a checkout of NeigeEngine. For server configuration see [quick start](getting-started.md). Add-on authors should begin with the [player API](server-api.md) and [extension guide](extension-guide.md). Protocol, testing interfaces and caches can change across releases.

## Find code by symptom

Packages below are relative to `pers.neige.engine`. For example, `server-plugin · manager.GuiManager` means `pers/neige/engine/manager/GuiManager.java` under that module's source root. Search for class and member names so the references survive line changes.

| Symptom | Start with | Then check |
| --- | --- | --- |
| Directory missing or reload rolled back | `server-plugin · config.ConfigFolder`, `NeigeEnginePlugin` | `manager.GuiManager`, `effect.EffectManager#prepareReload`, `migration.UpgradeCheck` |
| Screen opens but controls or slots fail | `server-plugin · manager.GuiSlots`, `manager.PostManager` | `client-mod · client.gui.GuiScreen`, `client.gui.component.impl` and `client.action.ActionManager` |
| Different condition or node results | `server-plugin · manager.GuiActionManager`, `manager.ServerVariables` | `client-mod · client.evaluator.EvaluatorFactory`, `client.node.NodeResolver` |
| Name and formatting mismatch | `minecraft-shared · item.ComponentText` or `legacy-shared · item.JsonItemText` | Each side’s `item.ItemComponentView`, `common · utils.condition.string` |
| Health bars or mob appearances | `server-plugin · manager.EntityConditionCatalog`, `effect.catalog.EntityModelCatalog` | `client-mod · client.gui.overlay.HealthBarSelector`, `client.effect.world.EntityModelSelector` |
| Models, particles and attachments | `server-plugin · effect.EffectManager` | `client-mod · client.effect.world.WorldEffects`, `client.effect.particle.ParticleEmitter` |
| Missing navigation line | `server-plugin · effect.navigation.NavigationPackets` | `client-mod · client.effect.navigation.NavigationRoute` and `NavigationLine` |
| Transfers, handshake or resource drift | `common · common.network.GuiPacket`, `server-plugin · effect.ClientLink` | `client-mod · client.resource.ClientResourceManager`, each platform’s `client.ClientBootstrap` and `proxy-plugin · proxy.NeigeEngineProxyPlugin` |

## Shared and version-specific sources

- `common` contains runtime-independent messages, conditions and data models. Each distribution bundles what it needs. Keep shared code compatible with the older Java target.
- Both servers use `server-plugin/src/main` logic and resources. 26.3 platform code lives in `server-plugin/src/modern` and component conversion in `minecraft-shared`. `server-1201` and `legacy-shared` provide 1.20.1 adapters, raw tags and fragmentation.
- `client-mod` contains mainline logic. `client-1201/shared-client.gradle` synchronizes shared code into the build directory, adjusts names for Forge and gives matching files in `client-1201` priority. Networking and Mixins are loader-specific. Edit original sources and use generated directories only to inspect results.
- Before extending Forge rendering or input check `client.platform`, `client.mixin` and remapped signatures in `client-1201`. Types such as 26.3 `Identifier` and 1.20.1 `ResourceLocation` cannot be compiled interchangeably.

## Prepare the build

At the repository root compare `gradle.properties` with the [dependency property table](getting-started.md#5-build-from-source). Supply lawfully obtained game and dependency JARs for the target versions. Override paths with local Gradle properties. Keep personal paths, runtimes and client instances out of commits.

`platform_root` defaults to `platforms/` in the repository. Put 1.20.1 files in its `1.20.1/` subdirectory.

```text
paper/versions/1.20.1/paper-1.20.1.jar
paper/libraries/
client/libraries/
compile/forge-mapped.jar
compile/srg_to_official.tsrg
compile/renamer.jar
```

Build a development environment once using ForgeGradle from the Forge 1.20.1-47.4.1 MDK, `official` mappings and game `1.20.1`. Copy the following from `caches/forge_gradle/` in your local Gradle user home to `1.20.1/compile/` using the indicated filenames. Keep these artifacts local.

| Cache path | Filename |
| --- | --- |
| `minecraft_user_repo/net/minecraftforge/forge/1.20.1-47.4.1_mapped_official_1.20.1/forge-1.20.1-47.4.1_mapped_official_1.20.1.jar` | `forge-mapped.jar` |
| `minecraft_user_repo/de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412/srg_to_official_1.20.1.tsrg` | `srg_to_official.tsrg` |
| `maven_downloader/net/minecraftforge/ForgeAutoRenamingTool/1.0.6/ForgeAutoRenamingTool-1.0.6-all.jar` | `renamer.jar` |

Run the project Wrapper on JDK 25. Test affected modules first, then build both distributions. On Windows substitute `gradlew.bat` for `./gradlew`.

```bash
./gradlew :common:test :server-plugin:test :server-1201:test :client-mod:test
./gradlew buildBoth
```

`legacy-shared/java17.gradle` sets the Java 17 target. `reobfJar` in `legacy-shared/forge.gradle` applies release mappings. Install only artifacts from each module's `build/libs/`. Inspect metadata, scripts, example resources and Mixins in the release JAR. Keep `build/dev/` artifacts for development.

## Use the repository skill in Codex

The skill ships in `.agents/skills/neige-engine/`. Open the repository root as the working directory and invoke `$neige-engine` in a session supporting project skills, or ask your agent to read `SKILL.md` and its linked references. Try these prompts.

> $neige-engine Configure an item tooltip from this checkout. Reuse an existing condition, check lore inline and give positive and negative name-format examples on both versions.
> $neige-engine Trace a navigation arrow from YAML to rendering on both clients. Identify sources to edit, triggers and existing tests.

The skill treats source as authoritative and loads references by task. It supplies neither game dependencies nor a running test server. For a distribution-only installation, see deployment and troubleshooting first.

## Verify changes

Check configuration, valid input, rejection and cleanup. For networking compare the [protocol](client-protocol.md) with negotiation. For storage and asynchronous callbacks test stale sessions, reconnect and reopening. For rendering verify visible behavior, reload and release on the real loader. Follow [testing and troubleshooting](testing-and-troubleshooting.md).

Update source resources and related tutorials together. The site lives in `docs/`. Chinese is the default. English pages use matching IDs under `i18n/en/docusaurus-plugin-content-docs/current/`. After `npm ci`, preview Chinese with `npm start` or English with `npm start -- --locale en`. `npm run build` builds both, with English under `/en/`. Restart after changing source resources to regenerate the examples.
