package pers.neige.engine.client.gui.overlay;

import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HealthAnimationTest {
    @Test
    void largeHitVisitsEveryBarAndEndsFullOnExactBoundaries() {
        val animation = new HealthAnimation(100, 0, 12);
        animation.tick(200, 200);
        assertEquals(100, animation.count());
        assertEquals(1, animation.fraction());
        int before = 100;
        for (int i = 0; i < 150; i++) {
            animation.tick(24, 200);
            assertTrue(before - animation.count() == 0 || before - animation.count() == 1);
            before = animation.count();
        }
        assertFalse(animation.moving());
        assertEquals(12, before);
        assertEquals(1, animation.fraction());
    }

    @Test
    void interruptedHitHealsFromShownValueAndNewMaxResets() {
        val animation = new HealthAnimation(100, 0, 12);
        animation.tick(200, 200);
        for (int i = 0; i < 6; i++) animation.tick(188, 200);
        assertEquals(97, animation.count());
        animation.tick(177, 200);
        assertTrue(animation.fraction() < 1);
        for (int i = 0; i < 12; i++) animation.tick(197, 200);
        assertEquals(99, animation.count());
        assertEquals(0.5, animation.fraction());
        animation.tick(40, 40);
        assertEquals(100, animation.count());
        assertFalse(animation.moving());
    }

    @Test
    void fixedHealthPerBarShowsPartialFirstBar() {
        val animation = new HealthAnimation(1, 10, 0);
        animation.tick(25, 25);
        assertEquals(3, animation.total());
        assertEquals(3, animation.count());
        assertEquals(0.5, animation.fraction());
        animation.tick(10, 25);
        assertEquals(1, animation.count());
        assertEquals(1, animation.fraction());
        animation.tick(0, 25);
        assertEquals(0, animation.count());
        assertEquals(0, animation.fraction());
    }
}
