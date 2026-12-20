package pers.neige.engine.utils.condition.item;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.bukkit.configuration.file.YamlConfiguration;
import pers.neige.neigeitems.config.ConfigReader;

class ConditionContainerParityTest {
    @Test
    void signedAndPaddedLoreIndexesMatchTheClient() {
        val good = source(null, List.of("zero", "one"), "STONE", "0", "1", Map.of());
        val bad = source(null, List.of("one", "zero"), "STONE", "0", "1", Map.of());
        for (val key : List.of("-0", "+1", "01", "000000000000000000000000000001")) {
            val condition = new ConditionInstance(ConfigReader.parse(Map.of("index-lore",
                Map.of(key, key.equals("-0") ? "zero" : "one"))));
            val batch = ConditionContainer.of(List.of(condition));
            assertTrue(condition.testSource(good), key);
            assertFalse(condition.testSource(bad), key);
            assertTrue(batch.testBitSetSource(good).get(0), key);
            assertFalse(batch.testBitSetSource(bad).get(0), key);
        }
    }

    @Test
    void literalNbtKeysRemainRequiredByDirectAndIndexedChecks() {
        val path = "neige`tier.type";
        val condition = new ConditionInstance(ConfigReader.parse(Map.of("nbt", Map.of(path, "equals: rare"))));
        val batch = ConditionContainer.of(List.of(condition));
        val good = source(null, List.of(), "STONE", "0", "1", Map.of(path, "rare"));
        val missing = source(null, List.of(), "STONE", "0", "1", Map.of());
        assertTrue(condition.testSource(good));
        assertFalse(condition.testSource(missing));
        assertTrue(batch.testBitSetSource(good).get(0));
        assertFalse(batch.testBitSetSource(missing).get(0));
    }

    @Test
    void evaluatesNameLoreIndexAndNbtTogether() {
        ConditionInstance condition = new ConditionInstance(ConfigReader.parse(Map.of(
            "name", "equals: Sword",
            "name-or-lore", "contains: weapon",
            "index-lore", Map.of("0", "contains: first", "-1", "equals: last"),
            "nbt", Map.of("display.level", "equals: 7")
        )));
        ConditionContainer<ConditionContainer.InstanceWrapper> container =
            ConditionContainer.of(List.of(condition));

        ItemSource source = source(
            "Sword",
            List.of("first weapon", "last"),
            "DIAMOND",
            "0",
            "1",
            Map.of("display.level", "7")
        );

        assertTrue(container.testBitSetSource(source).get(0));
        assertFalse(container.testBitSetSource(source(
            "Sword",
            List.of("first weapon", "middle"),
            "DIAMOND",
            "0",
            "1",
            Map.of("display.level", "7")
        )).get(0));
    }

    @Test
    void allLoreRequiresNonEmptyLoreAndNegativeIndexUsesLastLine() {
        ConditionInstance condition = new ConditionInstance(ConfigReader.parse(Map.of(
            "all-lore", "contains: o",
            "index-lore", Map.of("-1", "equals: two")
        )));
        ConditionContainer<ConditionContainer.InstanceWrapper> container =
            ConditionContainer.of(List.of(condition));

        assertTrue(container.testBitSetSource(source(
            null,
            List.of("one", "two"),
            "DIAMOND",
            "0",
            "1",
            Collections.emptyMap()
        )).get(0));
        assertFalse(container.testBitSetSource(source(
            null,
            Collections.emptyList(),
            "DIAMOND",
            "0",
            "1",
            Collections.emptyMap()
        )).get(0));
    }

    @Test
    void missingNbtAndOutOfRangeIndexDoNotMatch() {
        ConditionInstance condition = new ConditionInstance(ConfigReader.parse(Map.of(
            "index-lore", Map.of("3", "equals: missing"),
            "nbt", Map.of("custom.value", "equals: 1")
        )));
        ConditionContainer<ConditionContainer.InstanceWrapper> container =
            ConditionContainer.of(List.of(condition));

        assertFalse(container.testBitSetSource(source(
            null,
            List.of("only"),
            "DIAMOND",
            "0",
            "1",
            Map.of("custom.value", "1")
        )).get(0));
    }

    @Test
    void nestedStringConditionWorksInsideItemCondition() {
        ConditionInstance condition = new ConditionInstance(ConfigReader.parse(Map.of(
            "material", Map.of("any", List.of("equals: DIAMOND", "equals: EMERALD"))
        )));
        assertTrue(condition.testSource(source(
            null,
            Collections.emptyList(),
            "DIAMOND",
            "0",
            "1",
            Collections.emptyMap()
        )));
        assertFalse(condition.testSource(source(
            null,
            Collections.emptyList(),
            "STONE",
            "0",
            "1",
            Collections.emptyMap()
        )));
    }

    @Test
    void bukkitConfigurationSectionsAreAcceptedForNestedStringConditions() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("material.any", List.of("equals: DIAMOND", "equals: EMERALD"));
        ConditionInstance condition = new ConditionInstance(ConfigReader.parse(yaml));
        assertTrue(condition.testSource(source(
            null,
            Collections.emptyList(),
            "DIAMOND",
            "0",
            "1",
            Collections.emptyMap()
        )));
    }

    private static ItemSource source(
        String name,
        List<String> lore,
        String material,
        String damage,
        String amount,
        Map<String, String> nbt
    ) {
        return new ItemSource() {
            @Override
            public String getName() {
                return name;
            }

            @Override
            public List<String> getLore() {
                return lore;
            }

            @Override
            public String getMaterial() {
                return material;
            }

            @Override
            public String getDamage() {
                return damage;
            }

            @Override
            public String getAmount() {
                return amount;
            }

            @Override
            public String getNbt(String path) {
                return nbt.get(path);
            }
        };
    }

}
