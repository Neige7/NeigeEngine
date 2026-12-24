package pers.neige.engine.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceMaskTest {
    @Test void samplingUsesTheFullImageAndExcludesRightAndBottom() {
        byte[] encoded = { 9, 1 };
        var mask = new SurfaceMask(3, 3, encoded);
        encoded[0] = 0;
        var box = new PixelGrid.Rect(-1, 2, 5, 8);
        for (int y=2; y<8; y++) for (int x=-1; x<5; x++) {
            boolean expected = x<1 && y<6 || x>=3 && y>=6;
            assertEquals(expected, mask.contains(box, x, y));
            assertEquals(expected, mask.contains(box, x+.98, y+.13));
        }
        assertFalse(mask.contains(box, 5, 7));
        assertFalse(mask.contains(box, 4, 8));
        assertFalse(mask.contains(box, Double.NaN, 4));
        assertFalse(mask.contains(new PixelGrid.Rect(5,1,5,2), 5,1));
    }

    @Test void downsizingUsesPixelCenters() {
        var rect = new PixelGrid.Rect(0, 0, 2, 1);
        var mask = new SurfaceMask(5, 1, new byte[]{10});
        assertTrue(mask.contains(rect, .01, 0));
        assertTrue(mask.contains(rect, 1.95, 0));
    }

    @Test void rejectsCorruptOrUnboundedLayouts() {
        assertThrows(IllegalArgumentException.class, () -> new SurfaceMask(3, 1, new byte[]{8}));
        assertThrows(IllegalArgumentException.class, () -> new SurfaceMask(20, 1, new byte[]{1}));
        assertThrows(IllegalArgumentException.class, () -> new SurfaceMask(0, 0, new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> new SurfaceMask(1 << 20, 1 << 20, new byte[0]));
    }
}
