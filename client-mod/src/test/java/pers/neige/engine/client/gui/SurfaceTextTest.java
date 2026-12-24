package pers.neige.engine.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceTextTest {
    @Test void allowShortSingleLineInput() {
        assertTrue(SurfaceText.accepts(""));
        assertTrue(SurfaceText.accepts("水车同行 02"));
        assertTrue(SurfaceText.accepts("文".repeat(256)));
        assertTrue(SurfaceText.accepts("\ud83d\udceb"));
        assertFalse(SurfaceText.accepts("文".repeat(257)));
    }
    @Test void rejectNonTextOrIncompleteUnicode() {
        for (String value : new String[]{null,"a\u0000b","\udc00","\ud800","a\rb","\t","a\nb","\u2028","\u2029","\u202eabc"})
            assertFalse(SurfaceText.accepts(value));
    }
}
