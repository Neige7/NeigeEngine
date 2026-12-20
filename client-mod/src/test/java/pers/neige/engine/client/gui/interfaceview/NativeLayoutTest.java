package pers.neige.engine.client.gui.interfaceview;

import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.gui.component.GuiBounds;
import static org.junit.jupiter.api.Assertions.*;

class NativeLayoutTest {
    @Test
    void invalidOrOffscreenControlsMustLeaveVanillaVisible() {
        assertFalse(NativeLayout.fits(null, 16, 16, 320, 240));
        assertFalse(NativeLayout.fits(new GuiBounds(-1, 0, 16, 16), 16, 16, 320, 240));
        assertFalse(NativeLayout.fits(new GuiBounds(0, 225, 16, 16), 16, 16, 320, 240));
        assertFalse(NativeLayout.fits(new GuiBounds(1, 1, 143, 64), 144, 64, 320, 240));
        assertTrue(NativeLayout.fits(new GuiBounds(176, 176, 144, 64), 144, 64, 320, 240));
    }

    @Test
    void inventoryGridPartitionsEveryPixelAndKeepsHotbarLast() {
        val region = new GuiBounds(8, 20, 167, 79);
        int area = 0;
        for (int index = 0; index < 36; index++) {
            val cell = NativeLayout.cell(region, index, 4);
            area += cell.width() * cell.height();
            assertTrue(NativeLayout.hit(cell, cell.x(), cell.y()));
            assertFalse(NativeLayout.hit(cell, cell.x() + cell.width(), cell.y()));
            assertEquals(index >= 27, cell.y() >= 20 + 79 * 3 / 4);
            for (int previous = 0; previous < index; previous++) {
                assertFalse(NativeLayout.overlaps(cell, NativeLayout.cell(region, previous, 4)));
            }
        }
        assertEquals(region.width() * region.height(), area);
    }
}
