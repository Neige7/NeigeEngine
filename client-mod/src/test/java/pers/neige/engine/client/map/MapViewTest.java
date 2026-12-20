package pers.neige.engine.client.map;

import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapViewTest {
    @Test void hudCenterAndDragUseTheSameProjectionAtAllScales() {
        for (int zoom : new int[] {1, 2, 4, 8}) {
            for (int magnify : new int[] {1, 2, 4, 8}) {
                val view = MapView.of(-110, 26, 49, zoom, 196 * magnify);
                assertEquals(0, view.pixelX(-109.5));
                assertEquals(0, view.pixelY(26.5));
                assertEquals(4 * magnify, view.pixelX(-109.5 + zoom));
                assertEquals(19, view.pixelX(view.drag(-110, 19)) - view.pixelX(-110), 1e-8);
                assertEquals(-5, view.pixelY(view.drag(26, -5)) - view.pixelY(26), 1e-8);
            }
        }
    }

    @Test void clampAtWorldBorder() {
        val view = MapView.of(0, 0, 49, 1, 196);
        assertEquals(30_000_000, view.drag(30_000_000, 1));
        assertEquals(-30_000_000, view.drag(-30_000_000, -1));
    }

    @Test void savedOffsetsMatchPreviewWithoutRoundingUntouchedAxes() {
        val view = MapView.of(-7, -3, 49, 1, 424);
        assertEquals(1.25, MapView.coordinate(-11, view.drag(-11, 106)));
        assertEquals(-6.25, MapView.coordinate(6, view.drag(6, -106)));
        assertEquals(2.13579, MapView.coordinate(2.13579, 2.13579));
    }
}
