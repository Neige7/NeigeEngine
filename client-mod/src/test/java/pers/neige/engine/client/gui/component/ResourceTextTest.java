package pers.neige.engine.client.gui.component;

import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResourceTextTest {
    @Test void sameTextUsesTheCurrentRendererAndOneScaleAcrossLines() {
        val lines = java.util.List.of("窄 i", "AB");
        val first = TextLayout.measure(lines, line -> line.equals("AB") ? 12 : 16);
        val changed = TextLayout.measure(lines, line -> line.equals("AB") ? 12 : 48);
        assertEquals(1.25F, TextLayout.fit(1.25F, 24, first));
        assertEquals(0.5F, TextLayout.fit(1.25F, 24, changed));
        assertEquals(0.125F, TextLayout.fit(1, 6, changed));
        assertEquals(0F, TextLayout.fit(1, 0, changed));
        assertEquals(1F, TextLayout.fit(1, 24, new int[]{0}));
    }

    @Test void movingAndScalingInsideAScrollUsesOnlyTheVisibleInterval() {
        val full = new GuiBounds(10, 5, 100, 12);
        val clip = TextLayout.visible(full, 2, 10, 70, 150);
        assertEquals(new GuiBounds(30, 5, 40, 12), clip);
        assertEquals(0.5F, TextLayout.fit(1, clip.width(), new int[]{80}));
        assertEquals(30F, new TextLayout("left", false, false, false).origin(clip, 15.5F));
        assertEquals(42.25F, new TextLayout("center", false, false, false).origin(clip, 15.5F));
        assertEquals(54.5F, new TextLayout("right", false, false, false).origin(clip, 15.5F));
        assertEquals(0, TextLayout.visible(full, 2, 155, 70, 150).width());
    }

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
