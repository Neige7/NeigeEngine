package pers.neige.engine.client.gui;

import java.util.List;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.gui.component.GuiBounds;
import static org.junit.jupiter.api.Assertions.*;

class PreviewAreaTest {
    @Test
    void nestedScrollClipsAndPassThroughUseHalfOpenBounds() {
        var area = PreviewArea.of(new GuiBounds(10, 30, 20, 20))
            .clip(new GuiBounds(0, 0, 40, 40)).clip(new GuiBounds(15, 35, 40, 40));
        assertTrue(area.contains(15, 35));
        assertTrue(area.contains(29.99, 39.99));
        assertFalse(area.contains(30, 35));
        assertFalse(area.contains(15, 40));
        assertFalse(area.contains(14, 35));
        assertFalse(PreviewArea.stale(area, area, 15, 35, () -> true));
        assertFalse(PreviewArea.stale(area, area, 14, 35, () -> fail("outside the clip")));
    }

    @Test
    void hoverIsIndependentOfSwallowAndHonorsOcclusion() {
        var layers = List.of("decoration", "button", "icon", "slot");
        assertNull(PreviewArea.hover(layers, part -> true, "icon"::equals, "button"::equals));
        assertEquals("icon", PreviewArea.hover(layers, part -> !part.equals("button"), "icon"::equals, "slot"::equals));
        assertNull(PreviewArea.hover(layers, part -> !part.equals("icon"), "icon"::equals, "slot"::equals));
    }

    @Test
    void rejectNewlyVisibleRemovedMovedOrChangedItemsBeforeDispatch() {
        var area = new PreviewArea(1, 2, 10, 20);
        var next = new PreviewArea(1, 4, 10, 22);
        assertTrue(PreviewArea.stale(null, area, 2, 3, () -> true));
        assertTrue(PreviewArea.stale(area, null, 2, 3, () -> true));
        assertTrue(PreviewArea.stale(area, next, 2, 3, () -> true));
        assertTrue(PreviewArea.stale(area, next, 2, 9, () -> true));
        assertTrue(PreviewArea.stale(area, next, 2, 21, () -> true));
        assertTrue(PreviewArea.stale(area, area, 2, 9, () -> false));
        assertFalse(PreviewArea.stale(null, null, 2, 9, () -> false));
    }
}
