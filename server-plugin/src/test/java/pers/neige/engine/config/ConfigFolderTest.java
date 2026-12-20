package pers.neige.engine.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.manager.GuiManager;
import pers.neige.engine.manager.ItemConditionManager;
import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.config.ConfigFolder.*;

class ConfigFolderTest {
    private final @NonNull Logger logger = Logger.getAnonymousLogger();

    @Test
    void defaultsLoadFromEachCategory(@TempDir @NonNull Path root) throws IOException {
        ConfigFolder.installAll(root, logger);
        assertEquals("button", TEMPLATES.load(root).getString("neige-choice.root.type"));
        assertEquals("camera", loadPresets(root).getConfigurationSection("focus").getString("type"));
        assertFalse(Files.exists(root.resolve("effects")));
        assertFalse(Files.exists(root.resolve("effect-extensions")));
        for (val folder : List.of(CAMERAS, MODELS, PARTICLES, SOUNDS, SPRITES, GIFS, TRAILS, SHOCKWAVES,
            ENVIRONMENTS, SCREEN_EFFECTS)) assertFalse(folder.load(root).getKeys(false).isEmpty(), folder.name());
        val model = ITEMS.load(root).getConfigurationSection("crystal-gear");
        assertFalse(model.contains("material"));
        assertEquals("diamond", model.getString("rule"));
        assertEquals("crystal", model.getConfigurationSection("views").getConfigurationSection("gui").getString("preset"));
        assertEquals("key.keyboard.k", KEYS.load(root).getConfigurationSection("crystal-preview").getString("key"));
        assertEquals("diamond", TOOLTIPS.load(root).getConfigurationSection("gems").getString("rule"));
        assertEquals("equals: STONE", CONDITIONS.load(root).getConfigurationSection("stone-custom").getString("material"));
        assertFalse(Files.exists(root.resolve("effects.yml")));
    }

    @Test
    void appearanceRulesPreserveIdsAndCheckConstraintsBeforeBukkitDropsNulls(@TempDir @NonNull Path root) throws IOException {
        val nested = Files.createDirectory(root.resolve("nested"));
        val file = nested.resolve("rules.yaml");
        for (val folder : List.of(ENTITY_MODELS, WEAPON_ANIMATIONS)) {
            val key = folder == ENTITY_MODELS ? "entity-condition" : "item-condition";
            Files.writeString(file, "model.first: {model: guardian, rule: known}");
            assertEquals(Set.of("model.first"), folder.loadDirectory(root).getKeys(false));
            val duplicate = Files.writeString(root.resolve("more.yml"), "model.first: {enabled: false}");
            assertThrows(IOException.class, () -> folder.loadDirectory(root));
            Files.writeString(duplicate, "");
            for (val invalid : List.of("null: {}", "'': {}", "entry: {enabled: null}", "entry: {rule: null}",
                "entry: {rule: known, " + key + ": null}", "entry: {" + key + ": {name: {any: [null]}}}")) {
                Files.writeString(file, invalid);
                assertThrows(IOException.class, () -> folder.loadDirectory(root), invalid);
            }
            Files.writeString(file, "entry: {enabled: false, rule: null}");
            assertFalse(folder.loadDirectory(root).getConfigurationSection("entry").getBoolean("enabled", true));
        }
        Files.writeString(file, "entry: {item-condition: {components: {'sample.ns:tool`test.key': value}}}");
        val condition = WEAPON_ANIMATIONS.loadDirectory(root).getConfigurationSection("entry").getConfigurationSection("item-condition");
        assertEquals(Map.of("sample.ns:tool`test.key", "value"), condition.get("components"));
    }

    @Test
    void rejectsAnExplicitlyEmptyTrailLocator(@TempDir @NonNull Path root) throws IOException {
        val file = root.resolve("test.yml");
        Files.writeString(file, "entry: {locator: null}");
        assertThrows(IOException.class, () -> TRAILS.loadDirectory(root));
        Files.writeString(file, "entry: {type: trail, locator: null}");
        assertThrows(IOException.class, () -> TRAILS.loadDirectory(root));
        Files.writeString(file, "entry: {type: trail}");
        assertTrue(TRAILS.loadDirectory(root).contains("entry"));
    }

    @Test
    void missingTooltipExampleDependenciesDoNotReplaceCustomConditions(@TempDir @NonNull Path root) throws IOException {
        for (val state : List.of("empty", "custom", "legacy")) {
            val dir = Files.createDirectory(root.resolve(state));
            val conditions = Files.createDirectory(dir.resolve("item-conditions"));
            if (state.equals("custom")) Files.writeString(conditions.resolve("own.yml"), "mine: {material: COAL}\n");
            if (state.equals("legacy")) Files.writeString(dir.resolve("tooltips.yml"), "COAL: own-tip\n");
            ConfigFolder.installAll(dir, logger);
            assertFalse(Files.exists(conditions.resolve("example.yml")));
            assertFalse(Files.exists(dir.resolve("tooltips/example.yml")));
            assertEquals(state.equals("custom"), CONDITIONS.load(dir).contains("mine"));
            if (state.equals("legacy")) assertEquals("own-tip", TOOLTIPS.load(dir).getString("minecraft:coal"));
            else assertTrue(TOOLTIPS.load(dir).getKeys(false).isEmpty());
        }
    }

    @Test
    void onlyAnUnmodifiedBundledTooltipMaySkipMissingExamples(@TempDir @NonNull Path root) throws IOException {
        ConfigFolder.installAll(root, logger);
        val file = root.resolve("tooltips/example.yml");
        val original = Files.readString(file);
        val legacy = new HashSet<String>();
        assertEquals(Set.of("named-item"), tooltips(root, legacy, Set.of(), logger).getKeys(false));
        assertEquals(Set.of("gems", "named-item"), tooltips(root, legacy, Set.of("diamond"), logger).getKeys(false));
        assertEquals(original, Files.readString(file));
        Files.writeString(file, original + "\n# 已自定义。\n");
        assertEquals(Set.of("gems", "named-item", "rare-shard"), tooltips(root, legacy, Set.of(), logger).getKeys(false));
    }

    @Test
    void explicitNullInNestedEntitySelectorIsRejected(@TempDir @NonNull Path root) throws IOException {
        val file = root.resolve("bar.yml");
        for (val bad : List.of("names: [first, null]", "health: {min: null}", "entity-types: [{invalid: [null]}]")) {
            Files.writeString(file, "boss: {" + bad + "}");
            assertThrows(IOException.class, () -> ENTITY_CONDITIONS.loadDirectory(root), bad);
            Files.writeString(file, "bar: {entity-condition: {" + bad + "}}");
            assertThrows(IOException.class, () -> HEALTH_BARS.loadDirectory(root), bad);
        }
    }

    @Test
    void bundledScreensKeepTheOriginalBukkitValues(@TempDir @NonNull Path root) throws Exception {
        for (val id : List.of("agent-test", "overlay-test", "layout-test", "item-tooltip")) {
            val file = root.resolve(id + ".yml");
            try (val stream = getClass().getResourceAsStream("/gui/" + file.getFileName())) {
                assertNotNull(stream);
                Files.copy(stream, file);
            }
            val bukkit = new YamlConfiguration();
            bukkit.load(file.toFile());
            assertEquals(GuiManager.rawMap(bukkit), GuiManager.rawMap(ConfigFolder.gui(file)), id);
        }
    }

    @Test
    void postChecksDistinguishOmittedConditionsFromEmptyValues(@TempDir @NonNull Path root) throws IOException {
        val file = root.resolve("screen.yml");
        for (val field : List.of("post", "handlers")) {
            for (val value : List.of("null", "''", "'   '", "false", "{}")) {
                val handler = field + ": {buy: {condition: " + value + ", actions: pay}}";
                Files.writeString(file, handler);
                val error = assertThrows(IOException.class, () -> ConfigFolder.gui(file), handler);
                assertTrue(error.getMessage().contains("screen.yml") && error.getMessage().contains(field + ".buy"));
                Files.writeString(file, "bar: {gui: {" + handler + "}}");
                assertThrows(IOException.class, () -> HEALTH_BARS.loadDirectory(root));
            }
            Files.writeString(file, field + ": {free: {actions: ok}, buy: {condition: 'false'}}");
            val gui = ConfigFolder.gui(file);
            assertEquals("ok", gui.getString(field + ".free.actions"));
            assertEquals("false", gui.getString(field + ".buy.condition"));
        }
    }

    @Test
    void disabledSelectorsMayBeUnfinishedUntilEnabled(@TempDir @NonNull Path dir) throws IOException {
        val file = dir.resolve("disabled.yml");
        for (val folder : List.of(ITEMS, WEAPONS)) {
            Files.writeString(file, "sample: {enabled: false, item-condition: null, rule: null}\n");
            assertFalse(folder.loadDirectory(dir).getConfigurationSection("sample").getBoolean("enabled", true));
            Files.writeString(file, "sample: {enabled: true, item-condition: null, rule: null}\n");
            assertThrows(IOException.class, () -> folder.loadDirectory(dir));
        }
    }

    @Test
    void dottedConditionNamesAreLiteralAcrossFilesAndReloads(@TempDir @NonNull Path root) throws IOException {
        val folder = Files.createDirectories(root.resolve("item-conditions"));
        Files.writeString(folder.resolve("a.yml"), "ore.rare: {material: DIAMOND}\n");
        Files.writeString(folder.resolve("b.yml"), "ore.common: {material: COAL}\n");
        val manager = new ItemConditionManager();
        manager.reload(folder.toFile());
        assertEquals(List.of("ore.rare", "ore.common"), List.copyOf(manager.getConditions().keySet()));
        assertEquals("DIAMOND", manager.get("ore.rare").getRaw().get("material"));
        assertEquals("COAL", manager.get("ore.common").getRaw().get("material"));
        Files.writeString(folder.resolve("c.yml"), "ore.rare: {material: EMERALD}\n");
        assertThrows(IOException.class, () -> CONDITIONS.load(root));
    }

    @Test
    void invalidNamedConditionsCannotLoseFieldsDuringConversion(@TempDir @NonNull Path root) throws IOException {
        val file = root.resolve("item.yml");
        for (val entry : List.of("null: {material: STONE}", "sample: {material: null, amount: '1'}",
            "sample: {material: {any: [STONE, null]}}", "sample: {nbt: {'': COAL}}",
            "sample: {components: {null: {exists: true}}}", "sample: {index-lore: {1: first, '1': other}}")) {
            Files.writeString(file, entry);
            assertThrows(IOException.class, () -> CONDITIONS.loadDirectory(root), entry);
        }
    }

    @Test
    void emptyOrMistypedKeyAndRegionChecksCannotBecomeUnconditional(@TempDir @NonNull Path root) throws IOException {
        val file = root.resolve("sample.yml");
        for (val key : List.of("condition", "enter-condition", "leave-condition")) {
            val folder = key.equals("condition") ? KEYS : REGIONS;
            for (val value : List.of("null", "''", "'   '", "true", "[]")) {
                Files.writeString(file, "sample: {" + key + ": " + value + "}\n");
                val error = assertThrows(IOException.class, () -> folder.loadDirectory(root), key + " " + value);
                assertTrue(error.getMessage().contains("sample.yml") && error.getMessage().contains(key));
            }
            Files.writeString(file, "disabled: {enabled: false, " + key + ": null}\nfree: {}\nrestricted: {" + key + ": 'false'}\n");
            val loaded = folder.loadDirectory(root);
            assertFalse(loaded.getConfigurationSection("free").contains(key));
            assertEquals("false", loaded.getConfigurationSection("restricted").getString(key));
        }
    }

    @Test
    void singleFileInspectionUsesLiteralIds(@TempDir @NonNull Path root) throws IOException {
        val file = Files.writeString(root.resolve("sample.yml"), "ore.rare: {name: first}\nore.common: {name: second}\n");
        for (val folder : List.of(CONDITIONS, ITEMS, TOOLTIPS, WEAPONS, ENTITY_CONDITIONS)) {
            val result = folder.loadDirectory(file);
            assertEquals(Set.of("ore.rare", "ore.common"), result.getKeys(false), folder.name());
            assertEquals("first", result.getConfigurationSection("ore.rare").getString("name"));
        }
    }

    @Test
    void inlineNbtKeysKeepLiteralDotsInAllMatchers(@TempDir @NonNull Path root) throws IOException {
        val file = Files.writeString(root.resolve("sample.yml"),
            "sample: {item-condition: {nbt: {'neige`tier.type': rare}}}\n");
        for (val folder : List.of(TOOLTIPS, ITEMS, WEAPONS)) {
            val entry = folder.loadDirectory(file).getConfigurationSection("sample");
            val condition = entry.getConfigurationSection("item-condition");
            assertEquals(Map.of("neige`tier.type", "rare"), GuiManager.rawMap(condition).get("nbt"), folder.name());
        }
    }

    @Test
    void postTakesPrecedenceOverLegacyHandlers(@TempDir @NonNull Path root) throws IOException {
        val file = Files.writeString(root.resolve("screen.yml"),
            "post: {free: {actions: ok}}\nhandlers: {free: {condition: null}}\n");
        assertEquals("ok", ConfigFolder.gui(file).getString("post.free.actions"));
    }

    @Test
    void presetExamplesOmitOnlyTheInferredType(@TempDir @NonNull Path root) throws Exception {
        ConfigFolder.installAll(root, logger);
        val catalog = loadPresets(root);
        val types = Map.of("cameras", "camera", "models", "model", "particles", "particle", "sounds", "sound",
            "sprites", "sprite", "trails", "trail", "shockwaves", "shockwave", "gifs", "gif",
            "environments", "environment", "screen-effects", "screen");
        for (val folder : types.entrySet()) {
            val raw = new YamlConfiguration();
            raw.load(root.resolve(folder.getKey()).resolve("example.yml").toFile());
            assertFalse(raw.getKeys(false).isEmpty(), folder.getKey());
            for (val id : raw.getKeys(false)) {
                assertFalse(raw.contains(id + ".type"), id);
                assertEquals(folder.getValue(), catalog.getConfigurationSection(id).getString("type"), id);
            }
        }
    }

    @Test
    void explicitPresetTypeMustAgreeAndNestedTypesSurvive(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectories(root.resolve("models/group")).resolve("model.yml");
        Files.writeString(file, """
            # 旧版同值声明。
            old:
              # 与目录对应的类型。
              type: model
            # 自动推断类型的预设。
            current:
              # 保留内部扩展字段。
              attachment:
                # 嵌套类型由其所属功能解释。
                type: sound
            """);
        val catalog = loadPresets(root);
        assertEquals("model", catalog.getConfigurationSection("old").getString("type"));
        assertEquals("model", catalog.getConfigurationSection("current").getString("type"));
        assertEquals("sound", catalog.getConfigurationSection("current").getString("attachment.type"));
        for (val wrong : List.of("sound", "null", "''", "42")) {
            Files.writeString(file, "# 类型填写错误。\nbad:\n  # 不能按目录推断。\n  type: " + wrong + "\n");
            val error = assertThrows(IOException.class, () -> loadPresets(root), wrong);
            assertTrue(error.getMessage().contains("model.yml") && error.getMessage().contains("type 应为 model"));
        }
    }

    @Test
    void removedMixedFolderNeverSuppressesDefaultsOrContributesPresets(@TempDir @NonNull Path root) throws IOException {
        val old = Files.writeString(root.resolve("effects.yml"), "# 自有预设。\nfocus:\n  type: camera\n  yaw: 7\n");
        ConfigFolder.installAll(root, logger);
        assertFalse(Files.exists(root.resolve("effects")));
        assertTrue(Files.readString(old).contains("yaw: 7"));
        Files.writeString(Files.createDirectory(root.resolve("effects")).resolve("bad.yml"), "bad: [");
        assertTrue(Files.isDirectory(root.resolve("cameras")));
        assertTrue(CAMERAS.load(root).contains("focus"));
        Files.writeString(Files.createDirectory(root.resolve("sounds/stage")).resolve("intro.yaml"),
            "gong:\n  sound: test.gong\n");
        ConfigFolder.installAll(root, logger);
        val presets = loadPresets(root);
        assertEquals(CAMERAS.load(root).getConfigurationSection("focus").get("yaw"), presets.getConfigurationSection("focus").get("yaw"));
        assertEquals("sound", presets.getConfigurationSection("gong").getString("type"));
        assertFalse(presets.contains("bad"));
        Files.writeString(root.resolve("models/another.yml"), "focus: {}\n");
        val duplicate = assertThrows(IOException.class, () -> loadPresets(root));
        assertTrue(duplicate.getMessage().contains("another.yml") && duplicate.getMessage().contains("example.yml"));
        Files.writeString(root.resolve("models/another.yml"), "different:\n  type: camera\n");
        assertTrue(assertThrows(IOException.class, () -> loadPresets(root)).getMessage().contains("model"));
    }

    @Test
    void dottedPresetsKeepIdsAndInternalPathsAcrossEveryDirectory(@TempDir @NonNull Path root) throws IOException {
        val types = Map.ofEntries(Map.entry(EFFECT_EXTENSIONS, "extension"), Map.entry(CAMERAS, "camera"),
            Map.entry(MODELS, "model"), Map.entry(PARTICLES, "particle"), Map.entry(SOUNDS, "sound"),
            Map.entry(SPRITES, "sprite"), Map.entry(TRAILS, "trail"), Map.entry(SHOCKWAVES, "shockwave"),
            Map.entry(GIFS, "gif"), Map.entry(ENVIRONMENTS, "environment"), Map.entry(SCREEN_EFFECTS, "screen"));
        val file = root.resolve("entry.yml");
        for (val entry : types.entrySet()) {
            val type = entry.getValue();
            Files.writeString(file, "stage.one: {type: " + type + ", actions.start: test}\n"
                + "stage.two: {type: " + type + ", attachment: {type: sound}}\n");
            val definitions = entry.getKey().loadDirectory(root);
            assertEquals(List.of("stage.one", "stage.two"), List.copyOf(definitions.getKeys(false)), type);
            val first = definitions.getConfigurationSection("stage.one");
            assertEquals(type, first.getString("type"));
            assertEquals("test", first.getString("actions.start"));
            assertEquals("sound", definitions.getConfigurationSection("stage.two").getString("attachment.type"));
        }
    }

    @Test
    void dottedExtensionIdCannotOverwritePrefixMetadata(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectory(root.resolve("effect-extensions")).resolve("extensions.yml");
        val base = "stage: {type: sample, enabled: false, actions.start: first}\n";
        val sibling = "stage.enabled: {type: sample, enabled: false, actions.start: second}\n";
        for (val yaml : List.of(base + sibling, sibling + base)) {
            Files.writeString(file, yaml);
            val definitions = loadPresets(root);
            assertEquals(Set.of("stage", "stage.enabled"), definitions.getKeys(false));
            val first = definitions.getConfigurationSection("stage");
            val second = definitions.getConfigurationSection("stage.enabled");
            assertFalse(first.getBoolean("enabled", true));
            assertFalse(second.getBoolean("enabled", true));
            assertEquals("first", first.getString("actions.start"));
            assertEquals("second", second.getString("actions.start"));
        }
    }

    @Test
    void duplicateAndOverwrittenPresetFieldsDoNotReplacePreviousLoad(@TempDir @NonNull Path root) throws IOException {
        Files.writeString(Files.createDirectory(root.resolve("environments")).resolve("sky.yml"),
            "stage.sky: {weather: snow, condition: 'false'}\n");
        val previous = loadPresets(root);
        val mixed = Files.createDirectory(root.resolve("effect-extensions")).resolve("custom.yml");
        Files.writeString(mixed, "stage.sky: {type: extension}\n");
        val duplicate = assertThrows(IOException.class, () -> loadPresets(root));
        assertTrue(duplicate.getMessage().contains("stage.sky") && duplicate.getMessage().contains("sky.yml")
            && duplicate.getMessage().contains("custom.yml"), duplicate.getMessage());
        for (val invalid : List.of("missing: {}", "reserved: {type: camera}", "null: {type: extension}", "\"stage\\0shadow\": {type: camera}",
            "stage.one: {type: screen, .type: camera}", "stage.one: {type: screen, condition: 'false', .condition: null}",
            "stage.one: {type: environment, permission: test.sky, permission.other: 1}")) {
            Files.writeString(mixed, invalid);
            val failure = assertThrows(IOException.class, () -> loadPresets(root), invalid);
            assertTrue(failure.getMessage().contains("custom.yml"), failure.getMessage());
        }
        assertEquals("false", previous.getConfigurationSection("stage.sky").getString("condition"));
    }

    @Test
    void variableFoldersUseIndependentNamesAndRejectDottedPaths(@TempDir @NonNull Path root) throws IOException {
        for (val folder : List.of(PAPI, SERVER_NODES)) {
            folder.install(root, logger);
            assertFalse(folder.load(root).getBoolean("necalc.enabled", true));
        }
        val nested = Files.createDirectory(root.resolve("server-nodes/extra"));
        val node = Files.writeString(nested.resolve("node.yaml"), "# 含下划线的节点。\nvalid_id: {}\n");
        assertTrue(SERVER_NODES.load(root).contains("valid_id"));
        Files.copy(node, root.resolve("papi/invalid.yml"));
        assertThrows(IOException.class, () -> PAPI.load(root));
        Files.writeString(node, "# 点号不能展开成配置路径。\ninvalid.id: {}\n");
        assertThrows(IOException.class, () -> SERVER_NODES.load(root));
    }

    @Test
    void malformedVariableSwitchCannotEnableDisabledDefinitions(@TempDir @NonNull Path root) throws IOException {
        for (val folder : List.of(PAPI, SERVER_NODES, CLIENT_NODES)) {
            val directory = Files.createTempDirectory(root, "variables");
            for (val enabled : List.of("'false'", "null")) {
                Files.writeString(directory.resolve("bad.yml"), "demo: {enabled: " + enabled + ", value: x}\n");
                assertThrows(IOException.class, () -> folder.loadDirectory(directory), folder.name());
            }
        }
    }

    @Test
    void newCategoriesIgnoreUnrelatedRootFiles(@TempDir @NonNull Path root) throws IOException {
        for (val name : List.of("events", "maps")) {
            val unrelated = Files.writeString(root.resolve(name + ".yml"), "unrelated: {}");
            val folder = "events".equals(name) ? EVENTS : MAPS;
            folder.install(root, logger);
            assertTrue(Files.exists(root.resolve(name + "/example.yml")));
            assertFalse(Files.exists(root.resolve(name + "/legacy.yml")));
            assertFalse(folder.load(root).contains("unrelated"));
            assertEquals("unrelated: {}", Files.readString(unrelated));
        }
    }

    @Test
    void oldFileCopiedOnceWithoutInjectingExamples(@TempDir @NonNull Path root) throws IOException {
        val original = "# 原有注释\r\npreview:\r\n  key: key.keyboard.n\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        val old = Files.write(root.resolve("keys.yml"), original);
        KEYS.install(root, logger);
        val copy = root.resolve("keys/legacy.yml");
        assertArrayEquals(original, Files.readAllBytes(copy));
        assertFalse(Files.exists(root.resolve("keys/example.yml")));
        Files.writeString(copy, "preview:\n  key: key.keyboard.m\n");
        KEYS.install(root, logger);
        assertArrayEquals(original, Files.readAllBytes(old));
        assertEquals("key.keyboard.m", KEYS.load(root).getConfigurationSection("preview").getString("key"));
    }

    @Test
    void extensionDirectoryIsOptionalAndMixedSourcesAreIgnored(@TempDir @NonNull Path root) throws IOException {
        Files.createDirectory(root.resolve("effects"));
        Files.writeString(root.resolve("effects.yml"), "old: {}");
        EFFECT_EXTENSIONS.install(root, logger);
        assertTrue(loadPresets(root).getKeys(false).isEmpty());
        assertFalse(Files.exists(root.resolve("effects/legacy.yml")));
        assertFalse(Files.exists(root.resolve("effects/example.yml")));
    }

    @Test
    void recursiveLoadIsOrderedAndReportsBothDuplicateSources(@TempDir @NonNull Path root) throws IOException {
        val sub = Files.createDirectories(root.resolve("cameras/group"));
        val file = Files.writeString(sub.resolve("one.yaml"), "a: {}\nb: {}\n");
        Files.writeString(sub.resolve("two.yml.bak"), "a: {}");
        Files.writeString(root.resolve("cameras/main.yml"), "main: {}");
        val first = loadPresets(root);
        assertEquals(List.of("a", "b", "main"), List.copyOf(first.getKeys(false)));
        Files.writeString(file, "main: {}");
        val failure = assertThrows(IOException.class, () -> loadPresets(root));
        assertTrue(failure.getMessage().contains("重复配置标识 main"));
        assertTrue(failure.getMessage().contains("one.yaml"));
        assertTrue(failure.getMessage().contains("main.yml"));
        assertEquals(List.of("a", "b", "main"), List.copyOf(first.getKeys(false)));
    }

    @Test
    void tooltipAliasesMustBeUniqueAcrossWrappedAndPlainFiles(@TempDir @NonNull Path root) throws IOException {
        val directory = Files.createDirectory(root.resolve("tooltips"));
        Files.writeString(directory.resolve("empty.yml"), "mappings:\n");
        Files.writeString(directory.resolve("old.yml"), "mappings:\n  STONE: stone-tooltip\n");
        val file = Files.writeString(directory.resolve("new.yaml"), "sand:\n  gui: sand-tooltip\n  rule: custom\n");
        val loaded = TOOLTIPS.load(root);
        assertEquals("stone-tooltip", loaded.getString("minecraft:stone"));
        assertEquals("custom", loaded.getConfigurationSection("sand").getString("rule"));
        Files.writeString(file, "minecraft:stone: other-tooltip");
        assertTrue(assertThrows(IOException.class, () -> TOOLTIPS.load(root)).getMessage().contains("minecraft:stone"));
    }

    @Test
    void explicitNullDoesNotRemoveAConstraint(@TempDir @NonNull Path dir) throws IOException {
        val path = dir.resolve("item.yml");
        for (val fields : List.of("item-condition: null, rule: gem",
                "item-condition: {material: DIAMOND}, rule: null")) {
            Files.writeString(path, "entry: {" + fields + "}\n");
            for (val folder : List.of(TOOLTIPS, ITEMS, WEAPONS)) {
                val error = assertThrows(IOException.class, () -> folder.loadDirectory(dir), folder.name());
                assertTrue(error.getMessage().contains("entry") && error.getMessage().contains("item.yml"));
            }
        }
        Files.writeString(path, "mappings: {DIAMOND: {gui: old, item-condition: null}}\n");
        assertEquals("old", TOOLTIPS.loadDirectory(dir).getConfigurationSection("minecraft:diamond").getString("gui"));
        Files.writeString(path, "legacy: {material: DIAMOND, rule: null}\n");
        assertTrue(ITEMS.loadDirectory(dir).contains("legacy"));
    }

    @Test
    void malformedYamlHasLocationAndNoConfigDump(@TempDir @NonNull Path root) throws IOException {
        val path = Files.createDirectory(root.resolve("keys")).resolve("binding.yml");
        Files.writeString(path, "a:\n  key: one\n  key: two\n");
        val duplicate = assertThrows(IOException.class, () -> KEYS.load(root));
        assertTrue(duplicate.getMessage().contains("重复键"));
        assertTrue(duplicate.getMessage().contains("第 3 行"));
        Files.writeString(path, "a: [invalid yaml");
        val error = assertThrows(IOException.class, () -> KEYS.load(root));
        assertTrue(error.getMessage().contains("binding.yml"));
        assertFalse(error.getMessage().contains("invalid yaml"));
    }
}
