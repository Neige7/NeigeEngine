package pers.neige.engine.manager;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import lombok.val;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.config.ConfigFolder;

class ComponentMappingTest {
    @Test
    void preservesDottedComponentAndFieldIds(@TempDir @NonNull Path root) throws IOException {
        val path = "sample.ns:some/path`key.name";
        val file = root.resolve("rule.yml");
        Files.writeString(file, "# 样例。\na:\n  # 原版组件。\n  components:\n    # 保留点号。\n    '" + path + "': 'equals: 1'\n");
        val manager = new ItemConditionManager();
        manager.prepareReload(ConfigFolder.CONDITIONS.loadDirectory(root)).run();
        assertTrue(manager.get("a").getConditionInstance().getComponentCondition().containsKey(path));
        assertTrue(((Map<?, ?>) manager.rawConditions().get("a").get("components")).containsKey(path));
    }

    @Test
    void guardsOldClientsThatTryMaterialAliases() {
        Map<String, Map<String, Object>> named = Map.of(
            "normal", Map.of("material", Map.of("any", List.of("equals: DIAMOND", "EMERALD"))),
            "unsafe", Map.of("material", Map.of("not", "equals: DIAMOND")));
        assertFalse(ItemConditionManager.requiresCanonicalMaterial(named, null, "normal", "!normal"));
        assertTrue(ItemConditionManager.requiresCanonicalMaterial(named, null, "", "normal || !unsafe"));
        assertTrue(ItemConditionManager.requiresCanonicalMaterial(named, Map.of("material", "equals: diamond"), "", ""));
        assertTrue(ItemConditionManager.requiresCanonicalMaterial(named, Map.of("any", List.of(named.get("unsafe"))), "", ""));
        assertFalse(ItemConditionManager.requiresCanonicalMaterial(named, Map.of("nbt", Map.of("material", "stone")), "", ""));
    }

    @Test
    void hidesNewConditionsEvenInNegationsAndInlineGroups() {
        Map<String, Map<String, Object>> named = Map.of(
            "a", Map.of("components", Map.of("minecraft:rarity", "common")),
            "b", Map.of("ignore-color", true, "name", "Sample"),
            "aa", Map.of("nbt", Map.of("components", "literal")));
        assertTrue(ItemConditionManager.requiresComponents(named, Map.of(), "a", ""));
        assertTrue(ItemConditionManager.requiresComponents(named, null, "", "aa || (!b && aa)"));
        assertFalse(ItemConditionManager.requiresComponents(named, null, "aa", "aa"));
        val inline = Map.of("any", List.of(named.get("a")));
        val legacy = new ItemConditionManager().legacyModels(NbtCompound.fromMap(Map.of(
            "old", Map.of("item-condition", "aa"), "new", Map.of("item-condition", inline))));
        assertNull(legacy.getCompound("new"));
        assertNotNull(legacy.getCompound("old"));
    }
}
