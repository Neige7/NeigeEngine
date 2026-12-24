package pers.neige.engine.client.effect.block;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SkullModelsTest {
    private static void bounds(SkullBounds b, double x, double z, double w, double d) {
        assertEquals(x, b.minX(), 1e-9);
        assertEquals(z, b.minZ(), 1e-9);
        assertEquals(x + w, b.maxX(), 1e-9);
        assertEquals(z + d, b.maxZ(), 1e-9);
        assertEquals(.2, b.minY(), 1e-9);
        assertEquals(1.4, b.maxY(), 1e-9);
    }
    @Test void rotatesOffsetAroundCellCenter() {
        var bracket = new SkullBounds(.25, .2, .80, .75, 1.4, 1);
        bounds(SkullBounds.rotated(bracket, 0), .25, .80, .5, .2);
        bounds(SkullBounds.rotated(bracket, 4), 0, .25, .2, .5);
        bounds(SkullBounds.rotated(bracket, 8), .25, 0, .5, .2);
        bounds(SkullBounds.rotated(bracket, 12), .80, .25, .2, .5);
    }

    @Test void preservesOversizeAndAllSixteenHeadDirections() {
        var bench = new SkullBounds(-.5, .2, .1, 1.5, 1.4, .9);
        bounds(SkullBounds.rotated(bench, 4), .1, -.5, .8, 2);
        for (int i = 0; i < 16; i++) {
            var b = SkullBounds.rotated(bench, i);
            assertEquals(b, SkullBounds.rotated(bench, i - 16));
            assertEquals(1, b.minX() + b.maxX(), 1e-9);
            assertEquals(1, b.minZ() + b.maxZ(), 1e-9);
            assertTrue(b.getXsize() * b.getZsize() >= 1.6 - 1e-9);
        }
    }
}
