package pers.neige.engine.client.gui.component;

import com.google.gson.JsonParser;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GuiLayoutTest {
    @Test
    void wrapsWithPaddingAndGap() {
        val grid = CellLayout.parse(JsonParser.parseString(
            "{layout:{mode:'grid','cell-width':92,'cell-height':22,'gap-x':6,'gap-y':4,padding:4}}").getAsJsonObject());
        assertNotNull(grid);
        assertEquals(2, grid.across(198));
        assertEquals(1, grid.across(197));
        assertEquals(102, grid.x(3, 2));
        assertEquals(30, grid.y(3, 2));
        assertEquals(56, grid.y(2, 1));
        assertNull(CellLayout.parse(JsonParser.parseString("{layout:{mode:'grid'}}").getAsJsonObject()));
    }

    @Test
    void ringSpansAndTimeline() {
        val fill = GuiFill.parse(JsonParser.parseString(
            "{shape:'circle',border:2,colors:['#FF000000','#FFFFFFFF'],'frame-ticks':4}"));
        assertNotNull(fill);
        assertEquals(0xff808080, fill.color(2));
        assertEquals(0xffffffff, fill.color(4));
        assertEquals(0xff000000, fill.color(8));
        val spans = fill.spans(20, 20);
        assertSame(spans, fill.spans(20, 20));
        assertEquals(2, spans.stream().filter(span -> span.y() == 10).count());
        assertTrue(spans.stream().noneMatch(s -> s.y() == 10 && s.x() <= 10 && s.x() + s.width() > 10));
        assertNull(GuiFill.parse(JsonParser.parseString("{colors:[]}")));
    }
}
