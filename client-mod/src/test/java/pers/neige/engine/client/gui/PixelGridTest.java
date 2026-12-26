package pers.neige.engine.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PixelGridTest {
    @Test void oddWindowDoesNotChangeAnchors() {
        PixelGrid g = new PixelGrid(1920, 1009, 960, 505, 686, 110, 1.5);
        var p = g.box(0, 0, 365, 458);
        assertEquals(548, p.width());
        assertEquals(687, p.height());
        assertEquals(110, p.y());
        assertEquals(797, p.bottom());
        assertEquals(1009, g.py(505));
        assertEquals(.5f, g.sx());
        assertEquals(.5f, g.sy());
        assertEquals(797, p.bottom()*g.sy()*2);
        assertEquals(1920, g.px(960));
    }
    @Test void adjacentRectsHaveNoOverlapOrHole() {
        for (double factor : new double[]{1, 1.5, 2, 3, 4}) {
            PixelGrid g = new PixelGrid(1365, 769, 683, 385, 13, 27, factor);
            for (int i = 0; i < 360; i++) {
                var one = g.box(i, 2, 1, 37);
                var two = g.box(i + 1, 2, 1, 37);
                assertEquals(one.right(), two.x());
                assertTrue(one.contains(one.right() - .001, one.y()));
                assertFalse(one.contains(one.right(), one.y()));
                assertTrue(two.contains(one.right(), one.y()));
                assertFalse(two.contains(two.x(), two.bottom()));
                assertTrue(g.hit(two, (two.x() + .5) * 683 / 1365, (two.y() + .5) * 385 / 769));
            }
        }
    }
    @Test void invalidMetricsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PixelGrid(0, 1, 1, 1, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new PixelGrid(1, 1, 1, 1, 0, 0, Double.NaN));
        var grid = new PixelGrid(10, 10, 10, 10, 0, 0, 1);
        assertThrows(IllegalArgumentException.class, () -> grid.box(2, 2, -1, 2));
        assertThrows(IllegalArgumentException.class, () -> grid.x(Double.POSITIVE_INFINITY));
    }
}
