package pers.neige.engine.manager;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.data.ItemMatcher;
import pers.neige.engine.utils.condition.item.ItemSource;

class ItemMatcherTest {
    private record Stack(@NonNull String getMaterial) implements ItemSource {
        public @NonNull String getName() { return "Gem"; }
        public @NonNull List<String> getLore() { return List.of(); }
        public @NonNull String getAmount() { return "1"; }
        public @NonNull String getDamage() { return "0"; }
        public @Nullable String getNbt(@NonNull String path) { return path.equals("neige`tier.type") ? "rare" : null; }
        public @Nullable String getComponent(@NonNull String path) {
            return path.equals("test.ns:tool`key.name") ? "yes" : null;
        }
    }

    private record Gear(@NonNull String getName, @NonNull List<String> getLore, boolean unbreakable) implements ItemSource {
        public @NonNull String getMaterial() { return "IRON_SWORD"; }
        public @NonNull String getAmount() { return "1"; }
        public @NonNull String getDamage() { return "20"; }
        public @Nullable String getNbt(@NonNull String path) { return null; }
        public @NonNull List<String> getLore(boolean plain) { return plain ? getLore : List.of("§7带色描述"); }
        public @Nullable Boolean hasComponent(@NonNull String path) {
            return switch (path) {
                case "minecraft:custom_model_data`strings`0" -> true;
                case "minecraft:unbreakable" -> unbreakable;
                default -> null;
            };
        }
        public @Nullable String getComponent(@NonNull String path) {
            return switch (path) {
                case "minecraft:rarity" -> "rare";
                case "minecraft:custom_model_data`floats`0" -> "7.0";
                default -> null;
            };
        }
    }

    @Test
    void bundledExamplesKeepExistingNamesAndMatchBothTextModes(@TempDir @NonNull Path root) throws IOException {
        ConfigFolder.CONDITIONS.install(root, Logger.getAnonymousLogger());
        val manager = new ItemConditionManager();
        manager.prepareReload(ConfigFolder.CONDITIONS.load(root)).run();
        assertTrue(manager.getConditions().keySet().containsAll(Set.of("diamond", "stone-custom", "rare-tag")));
        val trial = manager.get("trial-gear").getConditionInstance();
        assertTrue(trial.testSource(new Gear("试炼", List.of("品质 稀有", "归属 已绑定"), false)));
        assertFalse(trial.testSource(new Gear("试炼", List.of("品质 稀有", "归属 已过期 已绑定"), false)));
        assertFalse(trial.testSource(new Gear("试炼", List.of("品质 稀有", "描述", "归属 已绑定"), false)));
        val star = manager.get("morning-star").getConditionInstance();
        assertTrue(star.testSource(new Gear("§6晨星", List.of(), false)));
        assertFalse(star.testSource(new Gear("晨星", List.of(), false)));
        assertFalse(star.testSource(new Gear("§6晨星", List.of(), true)));
        val wire = NbtCompound.fromMap(manager.rawConditions());
        assertEquals(wire, NbtCodec.decode(NbtCodec.encode(wire)));
    }

    @Test
    void localIsScopedAndTheWholeExpressionTakesPrecedence() throws IOException {
        val conditions = new MemoryConfiguration();
        conditions.createSection("this-gem", Map.of("material", "DIAMOND"));
        val manager = new ItemConditionManager();
        val pending = manager.prepareReload(conditions);
        assertNull(manager.get("this-gem"));
        val entry = new MemoryConfiguration();
        entry.createSection("item-condition", Map.of("material", "EMERALD"));
        val diamond = new Stack("DIAMOND");
        val emerald = new Stack("EMERALD");
        val local = ItemMatcher.load(entry, "first", pending.named());
        assertTrue(local.matches(emerald));
        assertFalse(local.matches(diamond));
        entry.set("rule", "this-gem || this && !this-gem");
        val either = ItemMatcher.load(entry, "second", pending.named());
        assertTrue(either.matches(diamond));
        assertTrue(either.matches(emerald));
        assertFalse(either.matches(new Stack("QUARTZ")));
        assertEquals(Set.of("this-gem"), either.rule().names());
        entry.set("rule", "this-gem");
        assertTrue(ItemMatcher.load(entry, "third", pending.named()).matches(diamond));
        entry.set("rule", "!this");
        assertTrue(ItemMatcher.load(entry, "fourth", pending.named()).matches(diamond));
        entry.set("item-condition.material", "DIAMOND");
        entry.set("rule", "this-gem && (this || !this-gem)");
        assertFalse(ItemMatcher.load(entry, "fifth", pending.named()).matches(emerald));
        assertTrue(local.matches(emerald));
        pending.run();
        assertEquals(Set.of("this-gem"), manager.getConditions().keySet());
    }

    @Test
    void rejectsMalformedAndNegatedUnknownRules() {
        for (val expression : List.of("", " ", "this", "!missing", "(missing", "A ||", "A & B", "A | B",
            "A || (B && )", "A && !this", "!".repeat(257) + "A")) {
            val entry = new MemoryConfiguration();
            entry.set("rule", expression);
            assertThrows(IOException.class, () -> ItemMatcher.load(entry, "bad", Map.of()), expression);
        }
        for (val invalid : List.of("diamond", Map.of(), Map.of("typo", "DIAMOND"), Map.of("ignore-color", true),
            Map.of("material", Map.of("not", "unknown: DIAMOND")), Map.of("name", Map.of("any", List.of())),
            Map.of("components", Map.of("foo", Map.of("exists", "false"))))) {
            val entry = new MemoryConfiguration();
            if (invalid instanceof Map<?, ?> map) entry.createSection("item-condition", map);
            else entry.set("item-condition", invalid);
            entry.set("rule", "!this");
            assertThrows(IOException.class, () -> ItemMatcher.load(entry, "bad", Map.of()));
        }
        assertThrows(IOException.class, () -> ItemMatcher.load(new MemoryConfiguration(), "empty", Map.of()));
        assertThrows(IllegalArgumentException.class, () -> ItemRule.compile(null, "A && !this"));
        assertThrows(IllegalArgumentException.class, () -> ItemRule.compile(null, "A || B & C"));
        assertTrue(ItemRule.compile(null, "A || B").test(id -> {
            assertEquals("A", id);
            return true;
        }));
    }

    @Test
    void rejectsUnusedInvalidDefinitionsAndKeepsThePreviousBatch(@TempDir @NonNull Path dir) throws IOException {
        val first = dir.resolve("a.yml");
        Files.writeString(first, "known: {material: DIAMOND}");
        val manager = new ItemConditionManager();
        manager.reload(dir.toFile());
        val previous = manager.getConditions();
        val indexed = manager.getContainer();
        Files.writeString(first, "known: {material: EMERALD}");
        for (val invalid : List.of("{}", "{ignore-color: true}", "{material: DIAMOND, amout: '2'}",
            "{name: {not: 'typo: foo'}}", "{lore: 'regex: ['}", "{amount: '>=: unknown'}",
            "{components: {foo: {exists: yes, equals: test}}}", "{components: {foo: {exists: 'false'}}}",
            "{index-lore: {'1': x, '01': y}}", "{index-lore: {'-0': x, '0': y}}",
            "{index-lore: {'2147483648': x}}", "{nbt: {tier: {any: []}}}")) {
            Files.writeString(dir.resolve("b.yml"), "unused: " + invalid);
            val error = assertThrows(UncheckedIOException.class, () -> manager.reload(dir.toFile()), invalid);
            assertTrue(error.getMessage().contains("unused"), invalid);
            assertSame(previous, manager.getConditions());
            assertSame(indexed, manager.getContainer());
            assertTrue(manager.get("known").getConditionInstance().testSource(new Stack("DIAMOND")));
        }
        Files.writeString(dir.resolve("b.yml"), "extra: {material: IRON_INGOT}");
        manager.reload(dir.toFile());
        assertTrue(manager.get("known").getConditionInstance().testSource(new Stack("EMERALD")));
        assertEquals(2, manager.getContainer().getOwners().size());
    }

    @Test
    void validatesIdentifiersAndRejectsUnknownNamesBeforeEvaluation() throws IOException {
        val manager = new ItemConditionManager();
        for (val id : List.of(" invalid", "invalid ", "x!", "x&y", "x(y)", "x|y", "x\ny")) {
            val invalid = new MemoryConfiguration();
            invalid.createSection(id, Map.of("material", "DIAMOND"));
            assertThrows(IOException.class, () -> manager.prepareReload(invalid), id);
        }
        val definitions = new MemoryConfiguration();
        definitions.options().pathSeparator('\0');
        definitions.createSection("known", Map.of("material", "DIAMOND"));
        definitions.createSection("this", Map.of("material", "STONE"));
        definitions.createSection("装备 一.阶", Map.of("material", "EMERALD"));
        manager.prepareReload(definitions).run();
        assertTrue(manager.matches("!known & (!this | 装备 一.阶)", null));
        for (val expression : List.of("missing", "!missing", "known || missing", "!known || missing",
            "(!known && !missing)", "missing | !this")) {
            assertFalse(manager.matches(expression, null), expression);
            val entry = new MemoryConfiguration();
            entry.set("rule", expression);
            assertThrows(IOException.class, () -> ItemMatcher.load(entry, "bad", manager.getConditions()));
        }
        val entry = new MemoryConfiguration();
        entry.set("rule", "this");
        assertThrows(IOException.class, () -> ItemMatcher.load(entry, "bad", manager.getConditions()));
        entry.createSection("item-condition", Map.of("material", "DIAMOND"));
        val matcher = ItemMatcher.load(entry, "local", manager.getConditions());
        assertTrue(matcher.matches(new Stack("DIAMOND")));
        assertFalse(matcher.matches(new Stack("STONE")));
    }

    @Test
    void rejectsDuplicateIntegerIndicesAndKeepsMixedOperandsEncodable() throws IOException {
        val entry = new MemoryConfiguration();
        entry.createSection("item-condition.index-lore", Map.of("1", "Gem", "+1", "Gem"));
        assertThrows(IOException.class, () -> ItemMatcher.load(entry, "local", Map.of()));
        val fields = Map.of("name", Map.of("all", List.of("starts: G", Map.of("ends", "m"))));
        entry.createSection("item-condition", fields);
        val local = ItemMatcher.load(entry, "local", Map.of());
        assertTrue(local.matches(new Stack("DIAMOND")));
        val definitions = new MemoryConfiguration();
        definitions.createSection("mixed", fields);
        val named = new ItemConditionManager().prepareReload(definitions).named().get("mixed");
        assertTrue(named.getConditionInstance().testSource(new Stack("DIAMOND")));
        assertEquals(local.inline(), named.getRaw());
        val encoded = NbtCodec.encode(NbtCompound.fromMap(named.getRaw()));
        assertEquals(named.getRaw(), NbtCodec.decode(encoded).toJava());
    }

    @Test
    void nbtPathsKeepLiteralDotsAfterTheBacktick() throws IOException {
        val fields = new MemoryConfiguration();
        fields.options().pathSeparator('\0');
        val named = fields.createSection("tier", Map.of("nbt", Map.of("neige`tier.type", "rare")));
        val manager = new ItemConditionManager();
        manager.prepareReload(fields).run();
        val instance = manager.get("tier").getConditionInstance();
        assertEquals(Set.of("neige`tier.type"), instance.getNbtCondition().keySet());
        assertTrue(instance.testSource(new Stack("DIAMOND")));
        named.getConfigurationSection("nbt").set("neige`tier.type", "common");
        manager.prepareReload(fields).run();
        assertFalse(manager.get("tier").getConditionInstance().testSource(new Stack("DIAMOND")));
    }

    @Test
    void checksLegacyReferencesWithoutLosingSingleOperatorsOrNamedThis() throws IOException {
        val definitions = new MemoryConfiguration();
        definitions.createSection("this", Map.of("material", "STONE"));
        val named = new ItemConditionManager().prepareReload(definitions).named();
        val config = new MemoryConfiguration();
        config.set("stone.gui", "classic");
        config.set("stone.item-condition", "this");
        config.set("stone.rule", "this & this | !this");
        val legacy = Set.of("stone");
        val mapping = GuiManager.loadTooltips(config, legacy, named).get("stone");
        assertEquals("this", mapping.getConditionId());
        assertEquals("this & this | !this", mapping.getRule());
        for (val rule : List.of("!missing", "this | missing", "this &&")) {
            config.set("stone.rule", rule);
            assertThrows(IOException.class, () -> GuiManager.loadTooltips(config, legacy, named), rule);
        }
        config.set("stone.rule", null);
        config.set("stone.item-condition", "missing");
        assertThrows(IOException.class, () -> GuiManager.loadTooltips(config, legacy, named));
        config.createSection("stone.item-condition", Map.of("amout", "3"));
        assertThrows(IOException.class, () -> GuiManager.loadTooltips(config, legacy, named));
    }

    @Test
    void tooltipsPreserveRuleIdsAndIsolateLegacyMappings(@TempDir @NonNull Path root) throws IOException {
        val folder = Files.createDirectory(root.resolve("tooltips"));
        val old = Files.writeString(folder.resolve("old.yml"), """
            # 兼容旧写法。
            mappings:
              # 保留原物品 ID 限制。
              DIAMOND:
                # 对应界面。
                gui: classic
                # 旧版命名条件。
                item-condition: gem
              # 通配回退。
              '*': fallback
            """);
        val rules = Files.writeString(folder.resolve("first.yml"), """
            # 普通标识和旧包装同名。
            mappings:
              # 指定界面。
              gui: first
              # 内联条件。
              item-condition:
                # 匹配数量。
                amount: 'equals: 2'
            # 标识内点号保留。
            任意.ID:
              # 指定界面。
              gui: second
              # 命名条件。
              rule: gem
            """);
        val named = new MemoryConfiguration();
        named.createSection("gem", Map.of("material", "DIAMOND"));
        val snapshot = new ItemConditionManager().prepareReload(named).named();
        val legacy = new HashSet<String>();
        val entries = GuiManager.loadTooltips(ConfigFolder.tooltips(root, legacy), legacy, snapshot);
        assertEquals(List.of("mappings", "任意.ID", "minecraft:diamond", "*"), List.copyOf(entries.keySet()));
        assertFalse(entries.get("mappings").isLegacy());
        assertEquals("equals: 2", entries.get("mappings").getInlineCondition().get("amount"));
        assertEquals("gem", entries.get("任意.ID").getRule());
        assertEquals(Set.of("minecraft:diamond", "*"), legacy);
        assertEquals("gem", entries.get("minecraft:diamond").getConditionId());
        assertEquals("fallback", entries.get("*").getGuiId());
        Files.writeString(old, "mappings: {DIAMOND: old}\nother: {}\n");
        assertThrows(IOException.class, () -> ConfigFolder.tooltips(root, new HashSet<>()));
        Files.writeString(old, "");
        for (val object : List.of("gui: first", "gui: first, item-condition: gem", "gui: first, rule: this",
            "gui: first, rule: '!missing'", "gui: first, item-condition: {}")) {
            Files.writeString(rules, "diamond: {" + object + "}");
            val keys = new HashSet<String>();
            assertThrows(IOException.class, () -> GuiManager.loadTooltips(ConfigFolder.tooltips(root, keys), keys, snapshot));
        }
    }

    @Test
    void keepsLiteralComponentPathsAcrossAllThreeFolders(@TempDir @NonNull Path dir) throws IOException {
        Files.writeString(dir.resolve("test.yml"), """
            # 内联条件样例。
            entry:
              # 当前条目的内联条件。
              item-condition:
                # 检查数据组件。
                components:
                  # 组件与字段名都含有点号。
                  'test.ns:tool`key.name': 'equals: yes'
            """);
        for (val folder : List.of(ConfigFolder.ITEMS, ConfigFolder.TOOLTIPS, ConfigFolder.WEAPONS)) {
            val loaded = folder.loadDirectory(dir);
            val entry = loaded.getConfigurationSection(loaded.getKeys(false).iterator().next());
            assertTrue(ItemMatcher.load(entry, "entry", Map.of()).matches(new Stack("DIAMOND")));
        }
    }
}
