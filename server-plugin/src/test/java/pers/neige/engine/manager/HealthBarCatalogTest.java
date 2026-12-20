package pers.neige.engine.manager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.entity.EntityCondition;
import pers.neige.engine.common.entity.EntityRule;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.effect.ClientLink;
import static org.junit.jupiter.api.Assertions.*;

class HealthBarCatalogTest {
    private static @NonNull HealthBarCatalog load(@NonNull ConfigurationSection bars,
                                                  @NonNull ConfigurationSection definitions) throws IOException {
        return HealthBarCatalog.load(bars, definitions, (id, section) -> new NbtCompound().putString("id", id));
    }

    private static @NonNull HealthBarCatalog load(@NonNull Path root) throws IOException {
        return load(ConfigFolder.HEALTH_BARS.load(root), ConfigFolder.ENTITY_CONDITIONS.load(root));
    }

    private static @NonNull NbtCompound packet(@NonNull HealthBarCatalog bars, int features) throws IOException {
        val data = new NbtCompound();
        bars.writeTo(data, new ClientLink("ready", "", 0, features));
        return NbtCodec.decode(NbtCodec.encode(data));
    }

    @Test
    void bundledDefinitionsMatchWorldAndBothHudModes(@TempDir @NonNull Path root) throws Exception {
        ConfigFolder.HEALTH_BARS.install(root, Logger.getAnonymousLogger());
        ConfigFolder.ENTITY_CONDITIONS.install(root, Logger.getAnonymousLogger());
        val rules = ConfigFolder.HEALTH_BARS.load(root);
        val bars = load(root);
        val legacy = packet(bars, ClientCapabilities.HEALTH_GUI);
        assertFalse(legacy.contains("entity-conditions"));
        val old = legacy.getCompound("health-bars");
        assertEquals(Set.of("mob", "boss", "layered"), old.values().keySet());
        assertTrue(old.getCompound("mob").getCompound("entity-types").contains("hostile"));
        assertEquals(Set.of("minecraft:wither", "minecraft:ender_dragon", "minecraft:warden"),
            old.getCompound("boss").getCompound("entity-types").values().keySet());
        assertTrue(old.getCompound("boss").getCompound("names").contains("试炼首领"));
        assertEquals(Set.of("百管首领", "测试僵尸"), old.getCompound("layered").getCompound("names").values().keySet());
        assertTrue(packet(bars, ClientCapabilities.ENTITY_RULES).values().isEmpty());
        val modern = packet(bars, ClientCapabilities.SUPPORTED);
        val named = EntityCondition.readAll(modern.getCompound("entity-conditions"));
        assertEquals(Set.of("hostile-mob", "boss-types"), named.keySet());
        for (val id : rules.getKeys(false)) {
            val settings = modern.getCompound("health-bars").getCompound(id);
            assertFalse(settings.contains("names") || settings.contains("entity-types"));
            assertFalse(old.getCompound(id).contains("rule") || old.getCompound(id).contains("entity-condition"));
            assertEquals(id, old.getCompound(id).getCompound("gui").getString("id", ""));
            assertNotNull(EntityRule.fromNbt(settings, named).legacy());
            assertTrue(rules.isConfigurationSection(id + ".gui.components.fill"));
            assertEquals("mob".equals(id) ? "world" : "hud", settings.getString("type", ""));
            assertEquals("layered".equals(id) ? 100 : 1, settings.getInt("bars", 0));
        }
    }

    @Test
    void sendsOnlyCompleteRulesAndTheirReferencesForEachProtocol() throws IOException {
        val definitions = new YamlConfiguration();
        definitions.set("enemy.entity-types", List.of("hostile"));
        definitions.set("hurt.health.max", 15);
        definitions.set("named.names", List.of("首领"));
        definitions.set("advanced.category", "monster");
        definitions.set("unused.names", List.of("未引用"));
        val bars = new YamlConfiguration();
        for (val id : List.of("mixed", "negated", "flat", "union", "guarded", "inline", "unread")) {
            bars.set(id + ".type", "world");
        }
        bars.set("flat.names", List.of("普通"));
        bars.set("union.entity-condition.names", List.of("守卫"));
        bars.set("union.rule", "this || enemy");
        bars.set("guarded.rule", "enemy && !hurt");
        bars.set("mixed.rule", "named || advanced");
        bars.set("negated.rule", "enemy && !advanced");
        bars.set("inline.entity-condition.health", ">=: 10");
        bars.set("unread.entity-condition.entity-type", "minecraft:husk");
        bars.set("unread.rule", "enemy");
        val catalog = load(bars, definitions);
        // A condition unused by health bars may still be needed by an entity model in this reload.
        assertEquals(definitions.getKeys(false), catalog.entities().named().keySet());
        assertThrows(UnsupportedOperationException.class, () -> catalog.entities().named().clear());
        int gui = ClientCapabilities.HEALTH_GUI;
        int basic = gui | ClientCapabilities.ENTITY_RULES;
        int advanced = ClientCapabilities.ENTITY_PREDICATES;
        assertEquals(8388608, advanced);
        assertTrue(packet(catalog, ClientCapabilities.ENTITY_RULES | advanced).values().isEmpty());
        val modern = packet(catalog, ClientCapabilities.SUPPORTED);
        val current = modern.getCompound("health-bars");
        assertEquals(bars.getKeys(false), current.values().keySet());
        val named = EntityCondition.readAll(modern.getCompound("entity-conditions"));
        assertEquals(Set.of("enemy", "hurt", "named", "advanced"), named.keySet());
        for (val id : List.of("mixed", "negated", "inline", "unread")) {
            val rule = EntityRule.fromNbt(current.getCompound(id), named);
            assertTrue(rule.requiresAdvanced(), id);
            assertNull(rule.legacy(), id);
        }

        val previous = packet(catalog, basic);
        val previousRules = previous.getCompound("health-bars");
        assertEquals(Set.of("flat", "union", "guarded"), previousRules.values().keySet());
        val previousConditions = previous.getCompound("entity-conditions");
        assertEquals(Map.of("enemy", Map.of("entity-types", List.of("hostile")),
            "hurt", Map.of("health", Map.of("max", 15.0))), previousConditions.toJava());
        assertEquals("enemy && !hurt", previousRules.getCompound("guarded").getString("rule", ""));
        assertFalse(EntityRule.fromNbt(previousRules.getCompound("guarded"), EntityCondition.readAll(previousConditions)).requiresAdvanced());

        val legacy = packet(catalog, gui);
        assertEquals(legacy, packet(catalog, gui | advanced));
        assertFalse(legacy.contains("entity-conditions"));
        val old = legacy.getCompound("health-bars");
        assertEquals(Set.of("flat", "union"), old.values().keySet());
        assertTrue(old.getCompound("union").getCompound("names").contains("守卫"));
        assertTrue(old.getCompound("union").getCompound("entity-types").contains("hostile"));
    }

    @Test
    void existingBarsSurviveUpgradeAndComplexSelectorsNeverWiden(@TempDir @NonNull Path root) throws Exception {
        val file = Files.createDirectory(root.resolve("health-bars")).resolve("example.yml");
        val old = "# 旧版规则。\nold:\n  # 头顶显示。\n  type: world\n  # 名称。\n  names: [测试]\n"
            + "  # 原版实体。\n  entity-types: [minecraft:husk]\n";
        Files.writeString(file, old);
        ConfigFolder.installAll(root, Logger.getAnonymousLogger());
        assertEquals(old, Files.readString(file));
        val previous = load(root);
        assertEquals(previous.all(), previous.legacy());
        assertTrue(previous.conditions().values().isEmpty());
        val group = Files.createDirectories(root.resolve("entity-conditions/group"));
        val named = Files.writeString(group.resolve("hurt.yaml"),
            "# 受伤目标。\nraid.hurt:\n  # 当前生命。\n  health:\n    # 上限。\n    max: 20\n");
        Files.writeString(root.resolve("health-bars/raid.yaml"), """
            # 同时满足两个字段。
            intersection:
              # 头顶显示。
              type: world
              # 局部筛选。
              entity-condition:
                # 名称列表。
                names: [测试]
                # 类型列表。
                entity-types: [minecraft:husk]
            # 引用带点的条件。
            dynamic:
              # 首领界面。
              type: hud
              # 局部筛选。
              entity-condition:
                # 生命上限。
                max-health:
                  # 最小值。
                  min: 100
              # 两项都需要。
              rule: "this && raid.hurt"
            """);
        val snapshot = load(root);
        assertEquals(Set.of("old", "intersection", "dynamic"), snapshot.all().values().keySet());
        assertEquals(Set.of("raid.hurt"), snapshot.conditions().values().keySet());
        assertEquals(previous.all(), snapshot.legacy());
        Files.writeString(group.resolve("bad.yml"), "# 无人引用的错误范围。\nbad:\n  # 当前生命。\n  health: {min: 5, max: 1}\n");
        assertThrows(IOException.class, () -> load(root));
        assertEquals(20, snapshot.conditions().getCompound("raid.hurt").getCompound("health").getDouble("max", -1));
        Files.writeString(group.resolve("bad.yml"), Files.readString(named));
        assertThrows(IOException.class, () -> load(root));
    }

    @Test
    void bundledBarsRequireBothNamedConditionsInAnExistingFolder(@TempDir @NonNull Path root) throws IOException {
        val logger = Logger.getAnonymousLogger();
        val custom = Files.createDirectories(root.resolve("entity-conditions/raid")).resolve("custom.yml");
        val content = "# 服主自建首领。\nboss-types:\n  # 目标名单。\n  names: [自定义首领]\n";
        Files.writeString(custom, content);
        ConfigFolder.installAll(root, logger);
        assertTrue(load(root).all().values().isEmpty());
        assertFalse(Files.exists(root.resolve("health-bars/example.yml")));
        assertFalse(Files.exists(root.resolve("entity-conditions/example.yml")));
        assertEquals(content, Files.readString(custom));

        val ready = Files.createDirectory(root.resolve("ready"));
        ConfigFolder.ENTITY_CONDITIONS.install(ready, logger);
        ConfigFolder.installAll(ready, logger);
        assertEquals(Set.of("mob", "boss", "layered"), load(ready).all().values().keySet());
    }

    @Test
    void brokenSelectorsAreRejectedBeforeBukkitCanEraseNulls(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectory(root.resolve("health-bars")).resolve("test.yml");
        val definition = Files.createDirectory(root.resolve("entity-conditions")).resolve("test.yml");
        Files.writeString(file, "# 测试血条。\nbar:\n  # 指定类型。\n  type: hud\n  # 引用。\n  rule: known\n");
        for (val bad : List.of("'': {names: [a]}", "null: {names: [a]}", "this: {names: [a]}", "boss: {names: [a], health: null}",
            "boss: {names: [a], '': true}", "boss: {max-health: {min: 3, max: null}}", "boss: {names: []}",
            "boss: {names: [1]}", "boss: {health: {min: 3, mx: 7}}", "boss: {names: [a], other: true}")) {
            Files.writeString(definition, bad + "\n# 额外引用目标。\nknown:\n  # 有效名称。\n  names: [a]\n");
            assertThrows(IOException.class, () -> load(root), bad);
        }
        Files.writeString(definition, "# 命名条件。\nboss:\n  # 名称。\n  names: [a]\n");
        for (val bad : List.of("entity-condition: boss", "entity-condition: {}", "entity-condition: {names: []}",
            "entity-condition: {names: [a], health: {min: null, max: 20}}", "entity-condition: {entity-types: [zombie]}",
            "rule: unknown", "rule: '!unknown'", "rule: this", "rule: true", "rule: ''", "rule: boss, names: [a]",
            "rule: boss, entity-condition: null", "rule: null, names: [a]", "rule: boss, typo: true",
            "rule: boss, '': bad", "entity-types: [hostile], entity-condition: {names: [a]}")) {
            Files.writeString(file, "bar: {type: hud, " + bad + "}");
            assertThrows(IOException.class, () -> load(root), bad);
        }
    }

    @Test
    void invalidBindingsAndBarRangesRejectReload() throws Exception {
        val yaml = new YamlConfiguration();
        for (val invalid : new String[] {"range: 0", "bars: 101", "bars: 1\nhealth-per-bar: 3", "colors: [invalid]",
                                         "animation-ticks: -1", "entity-types: [zombie]"}) {
            yaml.loadFromString("test:\n  type: world\n  names: [mob]\n  " + invalid.replace("\n", "\n  "));
            assertThrows(IOException.class, () -> load(yaml, new YamlConfiguration()));
        }
    }
}
