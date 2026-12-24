package pers.neige.engine.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import pers.neige.engine.client.gui.PixelGrid.Rect;

final class SurfaceExtentTest {
    private final Rect viewport = new Rect(15,93,624,313);
    @Test void shortAndEmptyContentCannotDisappearIntoTheGutter() {
        var content = new SurfaceExtent(viewport, 0);
        assertEquals(0, content.range(250));
        content.include(new Rect(16,100,23,303));
        content.include(new Rect(30,700,30,900));
        content.include(new Rect(624,350,701,970));
        assertEquals(0, content.range(10));
        assertEquals(1, content.range(11));
    }
    @Test void restoringOffsetKeepsTheSameRangeAfterScrolling() {
        for(int y: new int[]{0, 1, 51, 76, 1000}) {
            var content = new SurfaceExtent(viewport, y);
            content.include(new Rect(17,346-y,455,380-y));
            content.include(new Rect(17,100-y,455,122-y));
            assertEquals(75, content.range(8));
        }
    }
    @Test void clippedBottomRowIsReachableAtFractionalOrigin() {
        var grid=new PixelGrid(1919,1009,960,505,0,0,3);
        var window=grid.box(20.5,37.5,120,30);
        var content=new SurfaceExtent(window,0);
        content.include(grid.box(25,61.5,28,20.5));
        assertEquals(grid.y(82)-window.bottom(),content.range(0));
        assertThrows(IllegalArgumentException.class,()->content.range(-1));
    }
}
