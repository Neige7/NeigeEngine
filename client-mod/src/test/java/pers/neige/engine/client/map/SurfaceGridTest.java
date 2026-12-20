package pers.neige.engine.client.map;

import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceGridTest {
    @Test
    void samplingIsBoundedAndMissingColumnsExpire() {
        val grid = new SurfaceGrid(Integer.MAX_VALUE, Integer.MAX_VALUE);
        assertEquals(97 * 97, grid.capacity);
        int[] work = {0};
        for (int i = 0; i < 40; i++) {
            grid.tick(0, 0, (x, z) -> ++work[0]);
            assertEquals((i + 1) * 256, work[0]);
            assertEquals(256, grid.last);
            assertTrue(grid.cached <= grid.capacity);
        }
        assertEquals(grid.capacity, grid.cached);
        for (int i = 0; i < 40; i++) grid.tick(0, 0, (x, z) -> 0);
        assertEquals(0, grid.cached);
    }

    @Test
    void negativeCoordinatesScrollAndTeleportWithoutWrappingOldPixels() {
        val grid = new SurfaceGrid(8, 32);
        for (int i = 0; i < 10; i++) grid.tick(-15, 12, (x, z) -> 77);
        assertEquals(77, grid.color(-15, 12));
        assertEquals(0, grid.color(-15 + grid.side, 12));
        assertTrue(grid.tick(-16, 12, (x, z) -> 77));
        assertEquals(77, grid.color(-15, 12));
        grid.tick(1000, -2000, (x, z) -> 96);
        for (int x = 992; x <= 1008; x++) {
            for (int z = -2008; z <= -1992; z++) assertNotEquals(77, grid.color(x, z));
        }
    }
}
