package pers.neige.engine.client.gui;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ActorFocusTest {
    @Test
    void pitchIsScaledAsAnAngleAboutTheConfiguredTarget() {
        var focus = new SurfaceActor.Focus(480, 120.5f, .5f);
        for (float center : new float[]{40, 131.5f, 241}) {
            for (float y : new float[]{0, 120.5f, 213, 252, 388}) {
                double result = 20 * Math.atan((center - focus.cursorY(center, y)) / 40.0);
                assertEquals(10 * Math.atan((120.5 - y) / 40.0), result, .00001);
            }
        }
        assertEquals(316, focus.cursorX(480, 316));
        assertEquals(336, focus.cursorX(500, 316));
    }

    @Test
    void focusLimitsAndInvalidValues() {
        assertEquals(44, new SurfaceActor.Focus(31, 32, 0).cursorY(44, 93));
        assertEquals(105, new SurfaceActor.Focus(31, 32, 1).cursorY(44, 93));
        assertThrows(IllegalArgumentException.class, () -> new SurfaceActor.Focus(0, Float.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new SurfaceActor.Focus(0, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> new SurfaceActor.Focus(0, 0, 1.1f));
    }
}
