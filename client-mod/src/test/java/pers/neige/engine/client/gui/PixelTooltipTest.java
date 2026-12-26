package pers.neige.engine.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PixelTooltipTest {
    @Test void alignThreeLinesAtTwoTimes() {
        var box = PixelTooltip.place(1920,1009,920,688,84,3,2);
        assertEquals(new PixelTooltip(936,656,100,76,2,3),box);
        assertEquals(944,box.textX());
        assertEquals(664,box.baselineTop(0));
        assertEquals(688,box.baselineTop(1));
        assertEquals(708,box.baselineTop(2));
        assertThrows(IndexOutOfBoundsException.class, () -> box.baselineTop(3));
    }
    @Test void honorBothScreenEdgesAndPartialScaleUnits() {
        var box=PixelTooltip.place(401,299,400,299,71,1,3);
        assertEquals(96,box.width());
        assertEquals(280,box.x());
        assertEquals(299,box.y()+box.height());
        assertEquals(0,PixelTooltip.place(160,91,-50,-50,88,1,2).y());
        assertNull(PixelTooltip.place(160,90,1,1,90,3,4));
        assertNull(PixelTooltip.place(960,540,1,1,18,0,1));
        assertNull(PixelTooltip.place(960,540,1,1,18,1,0));
        assertNull(PixelTooltip.place(960,540,1,1,Integer.MAX_VALUE,1,2));
    }
}
