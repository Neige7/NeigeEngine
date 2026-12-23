package pers.neige.engine.client.gui.render;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

final class UiShapeTest {
    @Test
    void eachEighthCoversItsShareWithMatchingUvsAndConsistentWinding() {
        for (int n = 0; n <= 8; n++) {
            var vertices = new ArrayList<float[]>();
            new UiShape(3, 7, 40, 20, -1, n / 8.0).draw((x, y, u, v) -> {
                assertEquals(3 + 40 * u, x, 0.0001F);
                assertEquals(7 + 20 * v, y, 0.0001F);
                assertTrue(u >= 0 && u <= 1 && v >= 0 && v <= 1);
                vertices.add(new float[]{x, y});
            });
            assertEquals(0, vertices.size() % 4);
            assertTrue(vertices.size() <= 20);
            float area = 0;
            for (int i = 0; i < vertices.size(); i += 4) {
                var a = vertices.get(i);
                var b = vertices.get(i + 1);
                var c = vertices.get(i + 2);
                assertArrayEquals(c, vertices.get(i + 3));
                float twice = (c[0]-a[0]) * (b[1]-a[1]) - (c[1]-a[1]) * (b[0]-a[0]);
                assertTrue(twice > 0);
                area += twice / 2;
            }
            assertEquals(100F * n, area, 0.001F);
        }
    }

    @Test
    void ringStopsAtFractionAndCapsOverfill() {
        var radii = new ArrayList<Double>();
        new UiShape(0, 0, 16, 16, 13, 0.25).draw((x, y, u, v) -> {
            assertTrue(x >= 0 && y <= 0);
            radii.add(Math.hypot(x, y));
        });
        assertEquals(12 * 4, radii.size());
        for (int i = 0; i < radii.size(); i++) assertEquals(i % 4 == 0 || i % 4 == 3 ? 16 : 13, radii.get(i), 0.001);
        radii.clear();
        new UiShape(0, 0, 16, 16, 13, 1.5).draw((x, y, u, v) -> radii.add(Math.hypot(x, y)));
        assertEquals(48 * 4, radii.size());
    }
}
