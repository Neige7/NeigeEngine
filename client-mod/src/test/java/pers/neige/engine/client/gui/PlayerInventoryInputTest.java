package pers.neige.engine.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerInventoryInputTest {
    @Test void mapNativeButtonsToInventoryProtocol() {
        assertEquals(0,InventoryButtons.inventoryButton(1));
        assertEquals(1,InventoryButtons.inventoryButton(3));
        assertEquals(-1,InventoryButtons.inventoryButton(2));
        assertEquals(-1,InventoryButtons.inventoryButton(Integer.MIN_VALUE));
    }
    @Test void indicesFollowPlayerInventoryOrder() {
        for (int index = 0; index < 36; index++)
            assertEquals(index < 9 ? index + 36 : index, InventoryButtons.raw(index));
        assertEquals(-1, InventoryButtons.raw(-1));
        assertEquals(-1, InventoryButtons.raw(36));
        assertEquals(-1, InventoryButtons.raw(Integer.MAX_VALUE));
    }
}
