package pers.neige.engine.effect.block;

import pers.neige.engine.effect.PlayerAccessTest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Material;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.effect.EffectManager;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.manager.ItemConditionManager;
import pers.neige.engine.utils.condition.item.ItemSource;
import static org.junit.jupiter.api.Assertions.*;

class CustomBlockRulesTest {
    private static final @NonNull NbtCompound NO_PRESETS = new NbtCompound();
    private static final @NonNull String SPEED_RULE =
        "%s: {carrier: STONE, place: {item-condition: {material: STONE}}, break: {speed-multiplier: %s}}\n";

    private static final class Stack extends ItemStack {
        private final @NonNull Material material;

        Stack(@NonNull Material material) { this.material = material; }
        @Override public @NonNull Material getType() { return material; }
        @Override public boolean isEmpty() { return material == Material.AIR; }
    }

    private record Source(@NonNull String getMaterial, @Nullable String getName, boolean tagged) implements ItemSource {
        public @NonNull List<String> getLore() { return List.of("用于验证基础物品"); }
        public @NonNull String getAmount() { return "1"; }
        public @NonNull String getDamage() { return "0"; }
        public @Nullable String getNbt(@NonNull String path) { return tagged && path.equals("neige`tier") ? "rare" : null; }
        public @Nullable Boolean hasComponent(@NonNull String path) { return path.equals("sample.ns:tool`field.name") && tagged; }
    }

    @Test
    void exampleIsOptionalAndUsesTheNamedBatchAndSeparatePlayerChecks(@TempDir @NonNull Path root) throws IOException {
        val logger = Logger.getAnonymousLogger();
        ConfigFolder.CUSTOM_BLOCKS.install(root, logger);
        val folder = ConfigFolder.CUSTOM_BLOCKS.load(root);
        assertSame(CustomBlockRules.EMPTY, CustomBlockRules.load(folder, Map.of(), source -> fail("禁用示例不应编译"), NO_PRESETS));
        ConfigFolder.MODELS.install(root, logger);
        val presets = EffectManager.publicData(ConfigFolder.loadPresets(root));
        ConfigFolder.CONDITIONS.install(root, logger);
        val manager = new ItemConditionManager();
        manager.reload(root.resolve("item-conditions").toFile());
        for (val id : List.of("crystal-ore", "garden-stone")) folder.getConfigurationSection(id).set("enabled", true);
        val compiled = new ArrayList<String>();
        val allowed = new HashSet<String>();
        val rules = CustomBlockRules.load(folder, manager.getConditions(), source -> {
            compiled.add(source);
            return context -> allowed.contains(source);
        }, presets);
        val ore = rules.get("crystal-ore");
        assertEquals("crystal", ore.model());
        assertTrue(ore.replace());
        assertEquals(0.5, ore.speedMultiplier());
        assertEquals("spin", presets.getCompound(ore.model()).getString("clip", ""));
        assertTrue(ore.placement().matches(new Source("STONE", "Agent", false)));
        assertFalse(ore.placement().matches(new Source("STONE", null, false)));
        assertTrue(ore.tool().matches(new Source("DIAMOND_PICKAXE", null, true)));
        assertFalse(ore.tool().matches(new Source("DIAMOND_PICKAXE", null, false)));
        assertFalse(ore.tool().matches(new Source("IRON_PICKAXE", null, true)));
        allowed.add("perm('mine.crystal.place')");
        assertTrue(ore.placeCondition().check().test(null));
        assertFalse(ore.breakCondition().check().test(null));
        allowed.clear();
        allowed.add("perm('mine.crystal.break') && !player.isSneaking()");
        assertFalse(ore.placeCondition().check().test(null));
        assertTrue(ore.breakCondition().check().test(null));
        assertEquals(2, compiled.size());
        val garden = rules.get("garden-stone");
        assertNull(garden.model());
        assertFalse(garden.replace());
        assertEquals(1.0, garden.speedMultiplier());
        assertTrue(garden.placement().matches(new Source("STONE", "庭院石", false)));
        assertFalse(garden.placement().matches(new Source("STONE", "Agent", false)));
        assertTrue(garden.matchesTool(null));
        assertNull(garden.breakCondition());
    }

    @Test
    void identityPrecedesAccessRegardlessOfFileOrderAndEmptyHandNeverMatchesNegation(@TempDir @NonNull Path root) throws IOException {
        val folder = Files.createDirectory(root.resolve("custom-blocks"));
        ConfigFolder.CUSTOM_BLOCKS.install(root, Logger.getAnonymousLogger());
        assertTrue(ConfigFolder.CUSTOM_BLOCKS.load(root).getKeys(false).isEmpty());
        Files.writeString(folder.resolve("a.yml"), "z: {carrier: stone, place: {item-condition: {material: STONE}}}");
        Files.writeString(Files.createDirectory(folder.resolve("ores")).resolve("z.yaml"), """
            a.ore:
              carrier: minecraft:stone
              place: {item-condition: {material: STONE}, condition: 'false'}
              break: {item-condition: {material: WOODEN_PICKAXE}, rule: '!this'}
            """);
        val rules = CustomBlockRules.load(ConfigFolder.CUSTOM_BLOCKS.load(root), Map.of(), PlayerAccessTest.COMPILER, NO_PRESETS);
        val stone = new Stack(Material.STONE);
        val ore = rules.match(Material.STONE, stone);
        assertSame(rules.get("a.ore"), ore);
        assertEquals("a.ore", ore.id());
        assertEquals(1.0, ore.speedMultiplier());
        assertEquals(Material.STONE, ore.carrier());
        assertFalse(ore.placeCondition().check().test(null));
        assertNull(rules.match(Material.DIRT, stone));
        assertNull(rules.match(Material.STONE, new Stack(Material.DIRT)));
        assertTrue(ore.matchesTool(new Stack(Material.IRON_PICKAXE)));
        assertFalse(ore.matchesTool(new Stack(Material.WOODEN_PICKAXE)));
        assertFalse(ore.matchesTool(new Stack(Material.AIR)));
        assertFalse(ore.matchesTool(null));
        Files.writeString(folder.resolve("duplicate.yml"), "a.ore: {enabled: false}");
        assertThrows(IOException.class, () -> ConfigFolder.CUSTOM_BLOCKS.load(root));
        assertSame(ore, rules.match(Material.STONE, stone));
    }

    @Test
    void nestedNullsCannotEraseRestrictionsAndComponentKeysKeepDots(@TempDir @NonNull Path root) throws IOException {
        val file = root.resolve("rule.yml");
        for (val bad : List.of("null: {}", "'': {}", "id: {enabled: null}", "id: {model: null}", "id: {replace: null}",
            "id: {place: null}", "id: {break: null}", "id: {break: {speed-multiplier: null}}",
            "id: {place: {rule: null}}", "id: {break: {item-condition: null}}", "id: {break: {condition: null}}",
            "id: {place: {condition: null}}", "id: {place: {item-condition: {name: {any: [null]}}}}",
            "id: {break: {item-condition: {index-lore: {1: x, '1': y}}}}")) {
            Files.writeString(file, bad);
            assertThrows(IOException.class, () -> ConfigFolder.CUSTOM_BLOCKS.loadDirectory(root), bad);
        }
        Files.writeString(file, """
            id:
              carrier: STONE
              place: {item-condition: {components: {'sample.ns:tool`field.name': {exists: true}}}}
              break: {condition: 'false'}
            """);
        val config = ConfigFolder.CUSTOM_BLOCKS.loadDirectory(root);
        val block = CustomBlockRules.load(config, Map.of(), PlayerAccessTest.COMPILER, NO_PRESETS).get("id");
        assertTrue(block.placement().matches(new Source("STONE", null, true)));
        assertFalse(block.placement().matches(new Source("STONE", null, false)));
        assertTrue(block.matchesTool(null));
        assertFalse(block.breakCondition().check().test(null));
    }

    @Test
    void speedAloneNeedsNeitherToolNorModel(@TempDir @NonNull Path root) throws IOException {
        val values = List.of("0", "0.5", "1", "2");
        val yaml = new StringBuilder();
        for (val value : values) yaml.append(SPEED_RULE.formatted("ore." + value, value));
        Files.writeString(root.resolve("speed.yml"), yaml);
        val rules = CustomBlockRules.load(ConfigFolder.CUSTOM_BLOCKS.loadDirectory(root), Map.of(),
            source -> fail("仅速度倍率无需编译条件"), NO_PRESETS);
        for (val value : values) {
            val ore = rules.get("ore." + value);
            assertEquals(Double.parseDouble(value), ore.speedMultiplier());
            assertNull(ore.model());
            assertNull(ore.tool());
            assertNull(ore.breakCondition());
        }
    }

    @Test
    void invalidSpeedsRejectTheIncomingBatch(@TempDir @NonNull Path root) throws IOException {
        val current = Files.writeString(root.resolve("a.yml"), SPEED_RULE.formatted("a", "0.5"));
        val previous = CustomBlockRules.load(ConfigFolder.CUSTOM_BLOCKS.loadDirectory(root), Map.of(),
            PlayerAccessTest.COMPILER, NO_PRESETS);
        Files.writeString(current, SPEED_RULE.formatted("a", "2"));
        for (val invalid : List.of("-1", "-0.01", ".NaN", ".inf", "-.inf", "'1'", "false", "[]", "{}")) {
            Files.writeString(root.resolve("b.yaml"), SPEED_RULE.formatted("b.invalid", invalid));
            val folder = ConfigFolder.CUSTOM_BLOCKS.loadDirectory(root);
            val error = assertThrows(IOException.class, () -> CustomBlockRules.load(folder, Map.of(),
                PlayerAccessTest.COMPILER, NO_PRESETS), invalid);
            assertTrue(error.getMessage().contains("b.invalid.break.speed-multiplier"), invalid);
        }
        assertEquals(0.5, previous.get("a").speedMultiplier());
        assertNull(previous.get("b.invalid"));
    }

    @Test
    void speedMustBeDeclaredUnderBreak() {
        for (val key : List.of("speed-multiplier", "place.speed-multiplier", "break.breakSpeed")) {
            val config = new MemoryConfiguration();
            val ore = config.createSection("ore", Map.of("carrier", "STONE",
                "place", Map.of("item-condition", Map.of("material", "STONE"))));
            ore.set(key, 2);
            assertThrows(IOException.class, () -> CustomBlockRules.load(config, Map.of(), PlayerAccessTest.COMPILER, NO_PRESETS), key);
        }
    }

    @Test
    void modelUsesOnlyTheIncomingBatchAndDefaultsToOverlay(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectory(root.resolve("models")).resolve("custom.yml");
        val id = "x".repeat(128);
        Files.writeString(file, id + ": {clip: hover}");
        val source = new MemoryConfiguration();
        val entry = source.createSection("ore", Map.of("carrier", "STONE", "model", id,
            "place", Map.of("item-condition", Map.of("material", "STONE"))));
        val incoming = EffectManager.publicData(ConfigFolder.loadPresets(root));
        val original = CustomBlockRules.load(source, Map.of(), PlayerAccessTest.COMPILER, incoming).get("ore");
        assertEquals(id, original.model());
        assertFalse(original.replace());
        Files.writeString(file, "changed: {clip: spin}");
        val next = EffectManager.publicData(ConfigFolder.loadPresets(root));
        assertThrows(IOException.class, () -> CustomBlockRules.load(source, Map.of(), PlayerAccessTest.COMPILER, next));
        entry.set("model", "changed");
        entry.set("replace", false);
        val updated = CustomBlockRules.load(source, Map.of(), PlayerAccessTest.COMPILER, next).get("ore");
        assertEquals("changed", updated.model());
        assertFalse(updated.replace());
        assertEquals(id, original.model());
    }

    @Test
    void rejectsInvalidModelReferencesAndMisplacedDisplayOptions() {
        val source = new MemoryConfiguration();
        val entry = source.createSection("ore", Map.of("carrier", "STONE",
            "place", Map.of("item-condition", Map.of("material", "STONE"))));
        val presets = NbtCompound.fromMap(Map.of("valid", Map.of("type", "model"), "audio", Map.of("type", "sound")));
        for (val invalid : List.of("", "restore", "two words", "a\tb", "a\u00a0b", "a\u007fb", "x".repeat(129), 123)) {
            // Even a matching catalog key must not make an invalid wire identifier valid.
            presets.putCompound(invalid.toString(), new NbtCompound().putString("type", "model"));
            entry.set("model", invalid);
            assertThrows(IOException.class, () -> CustomBlockRules.load(source, Map.of(), PlayerAccessTest.COMPILER, presets));
        }
        entry.set("model", "audio");
        assertThrows(IOException.class, () -> CustomBlockRules.load(source, Map.of(), PlayerAccessTest.COMPILER, presets));
        entry.set("model", null);
        entry.set("replace", false);
        assertThrows(IOException.class, () -> CustomBlockRules.load(source, Map.of(), PlayerAccessTest.COMPILER, presets));
        entry.set("model", "valid");
        entry.set("replace", "false");
        assertThrows(IOException.class, () -> CustomBlockRules.load(source, Map.of(), PlayerAccessTest.COMPILER, presets));
        entry.set("replace", true);
        entry.set("clip", "spin");
        assertThrows(IOException.class, () -> CustomBlockRules.load(source, Map.of(), PlayerAccessTest.COMPILER, presets));
    }

    @Test
    void invalidDefinitionsFailTheBatchWithoutChangingPublishedRules() throws IOException {
        val config = new MemoryConfiguration();
        config.createSection("a", Map.of("carrier", "STONE", "place", Map.of("item-condition", Map.of("material", "STONE"))));
        val previous = CustomBlockRules.load(config, Map.of(), PlayerAccessTest.COMPILER, NO_PRESETS);
        for (val bad : List.of("", " a", "a ", "a\nb", "a".repeat(129))) assertFalse(CustomBlockRules.validId(bad));
        for (val change : List.of("enabled", "carrier", "model", "place", "place.permission", "place.rule",
            "break", "break.permission", "break.item-condition", "break.rule", "break.condition")) {
            val invalid = new MemoryConfiguration();
            val entry = invalid.createSection("test", Map.of("carrier", "STONE", "place", Map.of("item-condition", Map.of("material", "STONE"))));
            entry.set(change, "bad");
            assertThrows(IOException.class, () -> CustomBlockRules.load(invalid, Map.of(), expression -> {
                throw new IllegalArgumentException();
            }, NO_PRESETS), change);
        }
        for (val bad : List.of(Map.of(), Map.of("condition", "true"), Map.of("item-condition", "known"),
            Map.of("item-condition", Map.of("ignore-color", true)), Map.of("rule", "this"), Map.of("rule", "!missing"),
            Map.of("rule", ""), Map.of("item-condition", Map.of("material", "STONE"), "rule", "this || unknown"))) {
            config.createSection("z", Map.of("carrier", "STONE", "place", bad));
            assertThrows(IOException.class, () -> CustomBlockRules.load(config, Map.of(), PlayerAccessTest.COMPILER, NO_PRESETS));
        }
        config.createSection("z", Map.of("carrier", "STONE", "place", Map.of("item-condition", Map.of("name", "x")), "break", Map.of()));
        assertThrows(IOException.class, () -> CustomBlockRules.load(config, Map.of(), PlayerAccessTest.COMPILER, NO_PRESETS));
        assertEquals("a", previous.match(Material.STONE, new Stack(Material.STONE)).id());
        assertNull(previous.get("z"));
    }
}
