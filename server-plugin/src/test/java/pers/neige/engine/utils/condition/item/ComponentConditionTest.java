package pers.neige.engine.utils.condition.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import pers.neige.neigeitems.config.ConfigReader;

class ComponentConditionTest {
    private static final @NonNull String PATH = "minecraft:custom_model_data`floats`0";

    private static final class Source implements ItemSource {
        private int values, presence, colored, plain;
        public @NonNull String getMaterial() { return "QUARTZ"; }
        public @NonNull String getName() { throw new AssertionError(); }
        public @NonNull List<String> getLore() { throw new AssertionError(); }
        public @NonNull String getName(boolean ignoreColor) {
            if (ignoreColor) plain++; else colored++;
            return ignoreColor ? "Tool" : "§cTool";
        }
        public @NonNull List<String> getLore(boolean ignoreColor) {
            return ignoreColor ? List.of("Line") : List.of("§aLine");
        }
        public @NonNull String getAmount() { throw new AssertionError(); }
        public @NonNull String getDamage() { throw new AssertionError(); }
        public @Nullable String getNbt(@NonNull String path) { return "tier".equals(path) ? "rare" : null; }
        public @Nullable String getComponent(@NonNull String path) {
            assertEquals(PATH, path);
            values++;
            return "7.5";
        }
        public @Nullable Boolean hasComponent(@NonNull String path) {
            presence++;
            return "minecraft:unbreakable".equals(path) ? false : null;
        }
    }

    private static @NonNull ConditionInstance condition(@NonNull Map<String, Object> options) {
        return new ConditionInstance(ConfigReader.parse(options));
    }

    @Test
    void sharedComponentPathsAndColorModesRemainIndexed() {
        val conditions = new ArrayList<ConditionInstance>();
        conditions.add(condition(Map.of("material", "STONE", "components", Map.of("must-not-read", "x"))));
        conditions.add(condition(Map.of("name", "Tool", "components", Map.of("must-not-read", "x"))));
        conditions.add(condition(Map.of("name", "&cTool", "lore", "&aLine", "nbt", Map.of("tier", "rare"),
            "components", Map.of(PATH, Map.of("all", List.of(">=: 7", "<: 8")),
                                 "minecraft:unbreakable", Map.of("exists", false)))));
        conditions.add(condition(Map.of("name", "Tool", "ignore-color", true, "index-lore", Map.of("-1", "Line"),
            "name-or-lore", "Line", "all-lore", "Line", "whole-lore", "Line",
            "components", Map.of(PATH, "equals: 7.5"))));
        conditions.add(condition(Map.of("ignore-color", true, "name", "&cTool")));
        conditions.add(condition(Map.of("components", Map.of("minecraft:unbreakable", Map.of("exists", true)))));
        conditions.add(condition(Map.of("components", Map.of("not:registered", Map.of("exists", false)))));
        for (int i = 0; i < 128; i++) conditions.add(condition(Map.of("components", Map.of(PATH, "equals: " + i))));
        val item = new Source();
        val batch = ConditionContainer.of(conditions);
        val expected = new BitSet();
        expected.set(2, 4);
        assertEquals(expected, batch.testBitSetSource(item));
        assertEquals(1, item.colored);
        assertEquals(1, item.plain);
        assertEquals(1, item.values);
        assertEquals(2, item.presence);
        assertTrue(batch.testBitSetSource(null).isEmpty());
        val direct = new Source();
        for (int i = 0; i < conditions.size(); i++) assertEquals(expected.get(i), conditions.get(i).testSource(direct));
        assertEquals(130, direct.values);
    }

    @Test
    void readsBukkitConfigurationAndRejectsMalformedExistence() {
        val section = new YamlConfiguration();
        section.set("components.minecraft:unbreakable.exists", false);
        section.set("ignore-color", true);
        section.set("name", "Tool");
        assertTrue(new ConditionInstance(ConfigReader.parse(section)).testSource(new Source()));
        assertThrows(IllegalArgumentException.class, () -> condition(Map.of("components", Map.of())));
        assertThrows(IllegalArgumentException.class, () -> condition(Map.of("components",
            Map.of("minecraft:unbreakable", Map.of("exists", "nope")))));
        assertThrows(IllegalArgumentException.class, () -> condition(Map.of("components",
            Map.of("minecraft:unbreakable", Map.of("exists", false, "equals", "value")))));
    }
}
