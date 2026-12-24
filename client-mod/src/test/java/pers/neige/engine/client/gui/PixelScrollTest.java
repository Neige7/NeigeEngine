package pers.neige.engine.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PixelScrollTest {
    @Test void scrollAndDragUseSameEndpoints() {
        for (int unit : new int[]{1,2,3,4}) {
            PixelScroll s = new PixelScroll(48*unit, 24*unit, 123*unit);
            assertFalse(s.press(21*unit,21*unit));
            assertTrue(s.wheel(-.5));
            assertEquals(12*unit,s.offset());
            assertTrue(s.wheel(-.5));
            assertEquals(24*unit,s.offset());
            assertTrue(s.press(s.thumb()+4.75,21*unit));
            assertTrue(s.drag(123*unit+4.75));
            assertEquals(48*unit,s.offset());
            assertEquals(123*unit,s.thumb());
            assertTrue(s.drag(4.75));
            assertEquals(0,s.offset());
            assertTrue(s.release());
            assertFalse(s.drag(200));
            assertTrue(s.wheel(-50));
            assertEquals(123*unit,s.thumb());
        }
    }
    @Test void zeroOverflowAndInvalidWheelAreInert() {
        PixelScroll s = new PixelScroll(0, 1, 0);
        assertFalse(s.wheel(-1));
        assertFalse(s.press(0,1));
        assertFalse(s.drag(0));
        assertEquals(0,s.thumb());
        s = new PixelScroll(7, 1, 3);
        assertFalse(s.wheel(Double.NaN));
        assertTrue(s.wheel(-.25));
        assertTrue(s.wheel(-.75));
        assertEquals(1,s.offset());
        assertFalse(s.press(Double.NaN,4));
    }
}
