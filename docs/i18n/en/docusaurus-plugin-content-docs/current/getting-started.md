# Getting started

Start by opening a menu. When you click a button you should see a local change and a reply from the server. This checks the entire connection, including the mod.

## 1. Requirements

| Minecraft | Backend | Client | Java | Connection |
| --- | --- | --- | --- | --- |
| 26.3 | Paper or Folia 26.3 | NeoForge 26.3.0.117 | 25 | Direct or Velocity |
| 1.20.1 | Paper build 117 | Forge 47.4.1 | 17 | Direct or Velocity |

Install **NeigeItems** and connect **MySQLSaferModified** to a database on every backend. Starting with NeigeEngine 1.0.8, download `MySQLSaferModified-1.2.7.jar` under **Assets** on the same release. Both game versions use that file. Download the full NeigeItems plugin for your game version separately. PlaceholderAPI, Citizens and MythicMobs are optional. For existing servers read [Upgrades](upgrades.md) first.

Both versions share configuration directories, actions, screens and effects. Check [version differences](compatibility-1201.md) for item data, resources, rendering and add-ons. The engine provides no protocol translation. Keep separate worlds and databases for different game versions.

## 2. Install the plugin and mod

Choose a pair marked `MC26.3` or `MC1.20.1` on [GitHub Releases](https://github.com/Neige7/NeigeEngine/releases). Match the engine version after the final `v` across all [packages](compatibility-1201.md).

1. Stop the server and game. Back up plugin settings, slot data and worlds. Remove old JARs from loader directories to avoid duplicates after a rename.
2. Put both dependencies and `ServerPlugin` in each backend's `plugins/` directory. Verify its database settings.
3. Put `ClientMod` in `mods/` in the **instance your launcher starts**. Choose NeoForge for 26.3 or Forge for 1.20.1. Skip development builds, test bridges, test mods and standalone `common` JARs.
4. For Velocity, install the shared `Velocity-ProxyPlugin` in the proxy's `plugins/` directory. Run the proxy with Java 25. Skip this step for direct connections.
5. Start the backend. Verify both dependencies are enabled and `plugins/NeigeEngine/` contains `config.yml` and `version.txt`. Start the proxy if applicable. Check the client's mod list and join the backend.

## 3. First run

- Copy the YAML from [Your first menu](first-menu.md) into a file directly under `plugins/NeigeEngine/gui/`. Run `neigeengine reload` on the console. After a successful reload, run `/neigeengine open welcome-demo` in game.
- On a fresh server, try `/neigeengine open layout-test`. Check `gui/layout-test.yml` and `component-templates/example.yml` if nothing opens. Pre-existing directories may lack examples.
- Reload and reopen the menu after configuration changes. For images and fonts alone use `/neigeengine resources reload`. See [resource synchronization](resources.md).

![Appearance settings with a clipped grid, checkboxes, animated colors and a text field](../../../../images/layout-1.png)

In this 26.3 `layout-test` screen, scroll to reveal the third row. Clicking a checkbox should change its fill. The test supplied the text in the input field.

## 4. Before opening to players

- Restrict reloads and arbitrary menu commands. Review [commands and permissions](server-configuration.md#3-bukkit-commands). Always authorize rewards, charges and item changes on the server, even for hidden buttons.
- Keep the local control API disabled outside isolated tests. Never expose it publicly. Only put redistributable files in the resource directory, since clients receive them.
- Review default [health bars](health-bars.md), [tooltips](tooltips.md) and screen overrides. Back up unused entries, move them out of the loader path and update rules that refer to them. Keep empty directories to prevent new-install defaults from reappearing.
- Try a [recipe](recipes.md). If a reload succeeds but nothing changes, [troubleshoot](testing-and-troubleshooting.md) rule selection, missing resources and client support separately.

## 5. Build from source

Skip this section if you already have the JARs. Use JDK 25 with the repository's Gradle Wrapper. The 1.20.1 builds target Java 17. Supply local game libraries separately.

Gradle resolves NeigeItems 1.22.3 from `https://r.irepo.space/maven/`, reads MySQLSaferModified 1.2.7 from `libs/` and fetches PlaceholderAPI 2.11.6 from Maven. PlaceholderAPI is optional at runtime. Install the full NeigeItems release on the server instead of its compile-time API.

Before the first build, use JDK 21, Git, Ant and Maven to run these commands from the repository root. Use the same [Nashorn fork](https://github.com/Neige7/nashorn/tree/f6ab51eee21cd3ebee41027669feb932d2749e3a) as NeigeItems 1.22.3. Install the POM with the JAR to resolve ASM 9.11.1. Skip this step if the same version is already installed.

```bash
git clone https://github.com/Neige7/nashorn.git build/nashorn-source
(
  cd build/nashorn-source
  git checkout --detach f6ab51eee21cd3ebee41027669feb932d2749e3a
  ant -f make/nashorn/build.xml artifacts
  artifact=build/nashorn/artifacts/nashorn-core-15.11.10
  mvn -B install:install-file -Dfile="$artifact.jar" -DpomFile="$artifact.pom"
)
```

Switch back to JDK 25 for Gradle. Both mods embed the same JAR from the `relocateNashorn` task. Shadow relocates Nashorn and ASM. The full NeigeItems plugin runs server scripts.

Put the required files in `platforms/` or point `-Pplatform_root=/path/to/libraries` at an equivalent tree. A single-version build only needs that game's libraries. The proxy module requires Velocity.

| Target | Paths relative to the library root |
| --- | --- |
| 26.3 backend | `26.3/paper-resource-server/libraries/` and `26.3/paper-resource-server/versions/26.3/paper-26.3.jar` |
| 26.3 client | `26.3/client/.minecraft/libraries/` including NeoForge 26.3.0.117 universal and matching minecraft-client-patched |
| 1.20.1 backend | `1.20.1/paper/libraries/` and `1.20.1/paper/versions/1.20.1/paper-1.20.1.jar` |
| 1.20.1 client | `1.20.1/client/libraries/` and `1.20.1/compile/` with [Forge mappings](source-guide.md#prepare-the-build) |
| Proxy | `26.3/velocity-proxy/velocity.jar`, the full Velocity distribution with API for either game version |

Use libraries from initialized Paper and mod loader installations. You need no player accounts, worlds or server settings. Run one command at the repository root. On Windows use `gradlew.bat`.

```bash
./gradlew buildAll
./gradlew build1201 :proxy-plugin:build
./gradlew buildBoth
```

The commands build 26.3, 1.20.1 with the shared proxy, or both respectively. Omit `:proxy-plugin:build` for direct 1.20.1 connections. Collect JARs in `build/libs/` under `server-plugin`, `proxy-plugin`, `client-mod`, `server-1201` and `client-1201` as applicable. See `version` in `gradle.properties` and the [source guide](source-guide.md).

GitHub Actions renames copies of the five local JARs at release time. Install only one copy per component.
