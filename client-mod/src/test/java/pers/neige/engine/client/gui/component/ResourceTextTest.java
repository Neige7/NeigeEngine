package pers.neige.engine.client.gui.component;

import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResourceTextTest {
    @Test
    void clippedRowsKeepPartialGlyphsAndRejectEmptyBoxes() {
        val layout = new TextLayout("left", true, true, false);
        val region = new GuiBounds(0, 4, 32, 8);
        assertTrue(layout.visible(region, -1, 9));
        assertTrue(layout.visible(region, 11, 9));
        assertFalse(layout.visible(region, 12, 9));
        assertFalse(layout.visible(new GuiBounds(0, 4, 32, 0), 0, 9));
        assertEquals(32, layout.limit(32));
        assertEquals(Integer.MAX_VALUE, layout.limit(0));
    }

    @Test
    void buttonCentersWholeBlockAndDoesNotWrapByDefault() {
        val layout = new TextLayout("center", false, false, true);
        val region = new GuiBounds(0, 12, 80, 30);
        assertEquals(18, layout.top(region, 18));
        assertEquals(22, layout.top(region, 9));
        assertEquals(Integer.MAX_VALUE, layout.limit(80));
        assertTrue(layout.visible(region, 50, 9));
    }

    @Test
    void overlongTextStaysAnchoredAtTheCorrectEdge() {
        val region = new GuiBounds(12, 10, 60, 12);
        assertEquals(12, new TextLayout("left", false, false, false).origin(region, 24));
        assertEquals(30, new TextLayout("center", false, false, false).origin(region, 24));
        val right = new TextLayout("right", false, false, false);
        assertEquals(48, right.origin(region, 24));
        assertEquals(2, right.origin(region, 70));
    }
}
