package pers.neige.engine.client.effect.input;

import java.nio.file.Path;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class KeyGesturesTest {
    private static @NonNull KeyProfile profile(@NonNull Path root) {
        val keys = new KeyProfile(root, "host", "test", name -> name.matches("[a-z]"));
        keys.entries.put("single", new KeyProfile.Entry("m", 0, false, "鼠标", "测试"));
        keys.entries.put("shift", new KeyProfile.Entry("m", 1, false, "Shift", "测试"));
        keys.entries.put("chord", new KeyProfile.Entry("m", 0, true, "组合", "测试", List.of("a"), 0));
        keys.entries.put("double", new KeyProfile.Entry("m m", 0, true, "双击", "测试", List.of(), 5));
        keys.entries.put("longer", new KeyProfile.Entry("a b m", 0, true, "序列", "测试", List.of(), 8));
        keys.entries.put("fixed", new KeyProfile.Entry("c d", 0, false, "固定", "测试", List.of(), 7));
        return keys;
    }

    private static @NonNull KeyGestures gestures(@NonNull Path root) {
        return new KeyGestures(profile(root), name -> name.charAt(0));
    }

    @Test void doubleClickRequiresReleaseAndConsumesBothSteps(@TempDir @NonNull Path root) {
        val keys = gestures(root);
        assertEquals("shift", keys.press('m', 1, 0).id());
        assertNull(keys.press('m', 1, 2));
        keys.release('m');
        assertEquals("double", keys.press('m', 0, 5).id());
        assertEquals(0, keys.buffered());
        keys.release('m');
        assertEquals("single", keys.press('m', 2, 6).id());
        keys.release('m');
        assertEquals("single", keys.press('m', 0, 12).id());
        keys.expire(21);
        assertEquals(0, keys.buffered());
    }

    @Test void windowCoversEntireSequenceAndWrongInputOrGuiBreaksIt(@TempDir @NonNull Path root) {
        val keys = gestures(root);
        for (int variant = 0; variant < 4; variant++) {
            keys.clear();
            keys.press('a', 0, 1);
            keys.release('a');
            keys.press('b', 0, 5);
            keys.release('b');
            if (variant == 1) keys.press('z', 0, 6);
            if (variant == 2) keys.clear();
            val rule = keys.press('m', 0, variant == 3 ? 10 : 9);
            assertEquals(variant == 0 ? "longer" : "single", rule.id());
            assertFalse(rule.releasedBy('a'));
        }
    }

    @Test void chordReleasesOnEitherKeyAndNeverSurvivesReset(@TempDir @NonNull Path root) {
        val keys = gestures(root);
        keys.press('a', 0, 0);
        val rule = keys.press('m', 0, 30);
        assertEquals("chord", rule.id());
        assertTrue(rule.releasedBy('a'));
        assertTrue(rule.releasedBy('m'));
        assertFalse(rule.releasedBy('z'));
        keys.clear();
        assertEquals("single", keys.press('m', 0, 31).id());
    }

    @Test void wholeSequenceIsRemappedAndFixedDefaultsReserved(@TempDir @NonNull Path root) {
        val keys = profile(root);
        assertEquals("invalid", keys.bind("chord", "a"));
        assertEquals("invalid", keys.bind("double", "b"));
        assertEquals("conflict", keys.bind("double", "c d"));
        assertEquals("ok", keys.bind("double", "b b"));
        val loaded = profile(root);
        assertEquals("loaded", loaded.load());
        assertEquals("b → b", loaded.label("double"));
        assertEquals("ok", loaded.bind("double", null));
        assertEquals("m m", loaded.current("double"));
    }

    @Test void lookingUpAnActionDoesNotAdvanceOrResetThePhysicalSequence(@TempDir @NonNull Path root) {
        val keys = gestures(root);
        assertEquals("single", keys.press('m', 0, 0).id());
        assertNull(keys.button("unknown"));
        assertEquals("fixed", keys.button("fixed").id());
        assertNull(keys.press('m', 0, 1));
        keys.release('m');
        assertEquals("double", keys.press('m', 0, 2).id());
    }
}
