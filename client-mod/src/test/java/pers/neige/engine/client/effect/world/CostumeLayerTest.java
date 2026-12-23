package pers.neige.engine.client.effect.world;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.item.CostumeCommand;

class CostumeLayerTest {
    @Test void channelsNeverDoubleAsBoneColorsAndReplacementKeepsOrder() {
        val slots = new LinkedHashMap<String, CostumeLayer>();
        for (val command : List.of("head:z@2 hat", "head:a@2 hat", "head:hair hair",
            "head:z@2 hood @r=00ff00 @g=112233 @b=ffffff r=ff0000")) {
            assertTrue(CostumeLayer.put(slots, CostumeCommand.parse(command)));
        }
        assertEquals(List.of("head:hair", "head:a@2", "head:z@2"), List.copyOf(slots.keySet()));
        val layer = slots.get("head:z@2");
        assertEquals("hood/head", layer.view());
        assertEquals(Map.of("r", 0xffff0000), layer.bones());
        assertEquals(new RgbDye(0xff00ff00, 0xff112233, -1), layer.dye());
    }

    @Test void fullCustomListStillAcceptsReplacementsAndOriginalSlots() {
        val slots = new LinkedHashMap<String, CostumeLayer>();
        for (int i = 32; i > 0; i--)
            assertTrue(CostumeLayer.put(slots, CostumeCommand.parse("head:layer@" + i + " hat")));
        for (val slot : List.of("head", "chest", "legs", "feet"))
            assertTrue(CostumeLayer.put(slots, CostumeCommand.parse(slot + " armor")));
        assertFalse(CostumeLayer.put(slots, CostumeCommand.parse("feet:extra boots")));
        assertTrue(CostumeLayer.put(slots, CostumeCommand.parse("head:layer@1 cap")));
        assertEquals(36, slots.size());
        assertEquals("cap/head", slots.values().iterator().next().view());
        slots.remove("head:layer@1");
        assertTrue(CostumeLayer.put(slots, CostumeCommand.parse("feet:extra boots")));
        assertTrue(slots.containsKey("head:layer@2"));
    }
}
