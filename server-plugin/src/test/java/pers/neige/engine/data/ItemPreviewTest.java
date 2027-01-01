package pers.neige.engine.data;

import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.common.nbt.NbtCodec;
import static org.junit.jupiter.api.Assertions.*;

class ItemPreviewTest {
    @Test
    void onlyExplicitItemOptionsAreForwarded() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("""
            type: item
            item-stack: '<preview>'
            show-tooltip: true
            decorations: false
            badge: '<amount>'
            lines: ['附加说明', 'Details']
            when: '<enabled>'
            mark: '<selected>'
            draw: false
            required: true
            inset: 1
            actions: {click: [close]}
            """);
        var values = GuiDefinition.itemOptions(yaml);
        assertEquals(10, values.size());
        assertFalse(values.containsKey("actions"));
        var data = new GuiComponentData("icon", "", "item", values, Map.of());
        var copy = GuiComponentData.fromNbt(NbtCodec.decode(NbtCodec.encode(data.toNbt())));
        assertEquals(values, copy.values());
        assertEquals(List.of("附加说明", "Details"), copy.value("lines"));
        yaml.loadFromString("type: item\nitem: minecraft:diamond\ncount: 2\n");
        assertTrue(GuiDefinition.itemOptions(yaml).isEmpty());
        yaml.loadFromString("type: item\ninventory-slot: 0\n");
        assertEquals(Map.of("inventory-slot", 0), GuiDefinition.itemOptions(yaml));
    }
}
