package pers.neige.engine.effect.input;

import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KeyStateTest {
    @Test
    void modifierOrderIsIrrelevantAndInvalidCombinationsAreRejected() {
        assertEquals(0, KeyState.modifiers(java.util.List.of()));
        assertEquals(3, KeyState.modifiers(java.util.List.of("CONTROL", "shift")));
        assertEquals(3, KeyState.modifiers(java.util.List.of("Shift", "control")));
        assertThrows(IllegalArgumentException.class, () -> KeyState.modifiers(java.util.List.of("shift", "SHIFT")));
        assertThrows(IllegalArgumentException.class, () -> KeyState.modifiers(java.util.List.of("invalid")));
    }

    @Test
    void pressesNeedMatchingReleaseAndCannotBypassCooldown() {
        val state = new KeyState();
        assertFalse(state.accept("k", false, 0, 0));
        assertTrue(state.accept("k", true, 1, 10));
        assertFalse(state.accept("k", true, 2, 10));
        assertTrue(state.accept("k", false, 3, 10));
        assertFalse(state.accept("k", true, 9, 10));
        assertFalse(state.accept("k", false, 10, 10));
        assertTrue(state.accept("k", true, 11, 10));
        assertFalse(state.accept("k", true, 99, 10));
        assertTrue(state.accept("l", true, 99, 10));
    }
}
