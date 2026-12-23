package pers.neige.engine.effect.catalog;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.manager.ItemConditionManager;

class ItemModelCatalogTest {
    @Test
    void onlyReadyClientsWithBothBitsCanReceiveExtendedCostumes() throws IOException {
        val config = new MemoryConfiguration();
        config.set("hat.views.head.preset", "prism");
        val models = ItemModelCatalog.load(config, Map.of());
        val ready = client(ClientCapabilities.SUPPORTED);
        val missingBase = new ClientLink("ready", "1.6.0", 0, ClientCapabilities.SUPPORTED & ~ClientCapabilities.ITEM_MODELS);
        val waiting = new ClientLink("waiting", "1.6.0", 0, ClientCapabilities.SUPPORTED);
        for (val command : List.of("head hat", "head restore")) {
            assertTrue(models.acceptsCostume(ready, 0, command));
            assertTrue(models.acceptsCostume(ready, 31, command));
        }
        for (val command : List.of("head:hat@2 hat", "head:hat@2 restore", "head hat @r=00FF00", "head hat ring=FF0000")) {
            assertFalse(models.acceptsCostume(ready, 31, command));
            assertFalse(models.acceptsCostume(waiting, 63, command));
            assertFalse(models.acceptsCostume(missingBase, 63, command));
            assertTrue(models.acceptsCostume(ready, 32, command));
        }
        for (val command : List.of("feet:hat hat", "head:hat absent", "head:hat hat @r=fff", "head restore ring=000000"))
            assertFalse(models.acceptsCostume(ready, 63, command));
    }

    @Test
    void dyeTextureIndexCannotSilentlySelectAnotherTexture() throws IOException {
        val config = new MemoryConfiguration();
        config.set("hat.views.head.preset", "prism");
        config.set("hat.views.head.dye-mask", "test:hat.png");
        for (val invalid : List.of(-1, 0.5, 4294967296L, true, "first")) {
            config.set("hat.views.head.dye-texture", invalid);
            val error = assertThrows(IOException.class, () -> ItemModelCatalog.load(config, Map.of()), invalid.toString());
            assertTrue(error.getMessage().contains("hat") && error.getMessage().contains("views.head.dye-texture"));
        }
        config.set("hat.views.head.dye-texture", 1);
        val item = ItemModelCatalog.load(config, Map.of()).all().getCompound("hat");
        val head = NbtCodec.decode(NbtCodec.encode(item)).getCompound("views").getCompound("head");
        assertEquals(1, head.getInt("dye-texture", -1));
        assertEquals("test:hat.png", head.getString("dye-mask", ""));
        config.set("hat.views.head.dye-mask", 123);
        assertTrue(assertThrows(IOException.class, () -> ItemModelCatalog.load(config, Map.of()))
            .getMessage().contains("views.head.dye-mask"));
    }

    private static @NonNull ClientLink client(int flags) {
        return new ClientLink("ready", "", 0, ClientCapabilities.ITEM_MODELS | flags);
    }

    @Test
    void keepsPerViewOrderAndFiltersByBothCapabilities(@TempDir @NonNull Path folder) throws IOException {
        Files.writeString(folder.resolve("names.yml"), """
            # 普通命名条件。
            gem:
              # 匹配钻石。
              material: DIAMOND
            # 需要组件能力的条件。
            custom:
              # 忽略颜色。
              ignore-color: true
              # 需要这个名称。
              name: Gem
            """);
        val conditions = new ItemConditionManager();
        conditions.reload(folder.toFile());
        val config = new MemoryConfiguration();
        config.set("off.enabled", false);
        config.set("off.item-condition", "missing");
        config.set("combined.views.gui.preset", "model");
        config.set("combined.item-condition.amount", "equals: 35");
        config.set("combined.rule", "this || gem");
        config.set("old.views.gui.preset", "icon");
        config.set("old.material", "minecraft:diamond");
        config.set("old.item-condition", "gem");
        config.set("old.rule", "gem & gem");
        config.set("named.views.head.preset", "helmet");
        config.set("named.rule", "gem");
        config.set("manual.views.head.preset", "helmet");
        config.set("negated.views.head.preset", "helmet");
        config.set("negated.material", "minecraft:diamond");
        config.set("negated.rule", "!custom");
        val models = ItemModelCatalog.load(config, conditions.getConditions());
        val all = models.forClient(client(ClientCapabilities.SUPPORTED));
        assertEquals(List.of("combined", "old", "named", "manual", "negated"), List.copyOf(all.values().keySet()));
        assertEquals("this || gem", all.getCompound("combined").getString("rule", ""));
        assertFalse(all.getCompound("combined").contains("material"));
        assertEquals("equals: 35", all.getCompound("combined").getCompound("item-condition").getString("amount", ""));
        assertEquals(List.of("old", "manual", "negated"), List.copyOf(
            models.forClient(client(ClientCapabilities.ITEM_COMPONENTS)).values().keySet()));
        for (val flags : List.of(0, ClientCapabilities.ITEM_RULES)) {
            val visible = models.forClient(client(flags));
            assertEquals(List.of("old", "manual"), List.copyOf(visible.values().keySet()));
            assertEquals("gem", visible.getCompound("old").getString("item-condition", ""));
            assertFalse(visible.getCompound("manual").contains("material"));
        }
    }

    @Test
    void preservesDottedIdsAndNestedFields(@TempDir @NonNull Path root) throws IOException {
        val directory = Files.createDirectory(root.resolve("item-models"));
        Files.writeString(directory.resolve("test.yml"), """
            # 带点的模型 ID。
            blade.dual:
              # 检查带点的组件路径。
              item-condition:
                # 物品组件。
                components:
                  # 注册名称和字段名中都允许点。
                  'sample.ns:key`foo.bar': 'equals: 1'
              # 可用视角。
              views:
                # 装备槽。
                head:
                  # 预设名。
                  preset: crystal
            """);
        val models = ItemModelCatalog.load(ConfigFolder.ITEMS.load(root), Map.of());
        val blade = models.all().getCompound("blade.dual");
        assertEquals("equals: 1", blade.getCompound("item-condition").getCompound("components")
            .getString("sample.ns:key`foo.bar", ""));
        assertTrue(blade.getCompound("views").contains("head"));
    }

    @Test
    void legacyGroupsValidateTheirLeavesAndCanTransportMixedOperands() throws IOException {
        val config = new MemoryConfiguration();
        config.set("gear.views.gui.preset", "model");
        config.set("gear.material", "minecraft:diamond");
        config.set("gear.item-condition.any", List.of(Map.of("name", List.of("Gem", Map.of("length", 3)))));
        val wire = ItemModelCatalog.load(config, Map.of()).all();
        assertEquals(wire, NbtCodec.decode(NbtCodec.encode(wire)));
        config.set("gear.item-condition.any", List.of(Map.of("material", "DIAMOND"), Map.of("typo", "bad")));
        assertThrows(IOException.class, () -> ItemModelCatalog.load(config, Map.of()));
        config.set("gear.item-condition", "");
        assertThrows(IOException.class, () -> ItemModelCatalog.load(config, Map.of()));
    }

    @Test
    void rejectsMissingAutomaticRulesAndInvalidLegacyReferences() {
        val config = new MemoryConfiguration();
        config.set("gear.views.head.preset", "helmet");
        config.set("gear.views.gui.preset", "model");
        assertThrows(IOException.class, () -> ItemModelCatalog.load(config, Map.of()));
        config.set("gear.item-condition", "named");
        assertThrows(IOException.class, () -> ItemModelCatalog.load(config, Map.of()));
        config.set("gear.material", "minecraft:diamond");
        assertThrows(IOException.class, () -> ItemModelCatalog.load(config, Map.of()));
        config.set("gear.item-condition", null);
        config.set("gear.rule", "!missing");
        assertThrows(IOException.class, () -> ItemModelCatalog.load(config, Map.of()));
        config.set("gear.rule", null);
        config.set("gear.material", "");
        assertThrows(IOException.class, () -> ItemModelCatalog.load(config, Map.of()));
    }
}
