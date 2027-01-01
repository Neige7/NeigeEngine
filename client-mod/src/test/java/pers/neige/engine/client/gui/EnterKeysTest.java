package pers.neige.engine.client.gui;

import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnterKeysTest {
    @Test
    void overlappingEnterKeysNeedBothReleasesInEitherOrder() {
        for (boolean keypad : new boolean[]{true, false}) {
            val keys = new EnterKeys();
            assertTrue(keys.press(keypad));
            assertFalse(keys.press(keypad));
            assertFalse(keys.press(!keypad));
            keys.release(keypad);
            assertFalse(keys.press(!keypad));
            assertFalse(keys.press(keypad));
            keys.release(!keypad);
            assertFalse(keys.press(keypad));
            keys.release(keypad);
            assertTrue(keys.press(!keypad));
        }
    }

    @Test
    void changedFocusAndReopenedScreensCannotTurnAHoldIntoASubmission() {
        val first = new EnterKeys();
        first.press(false); // No eligible target when the key went down.
        assertFalse(first.press(false));
        val next = new EnterKeys();
        next.sync(true, false);
        assertFalse(next.press(false));
        next.sync(false, false); // Released outside the window.
        assertTrue(next.press(true));
        next.sync(false, true);
        assertFalse(next.press(false));
    }
}
