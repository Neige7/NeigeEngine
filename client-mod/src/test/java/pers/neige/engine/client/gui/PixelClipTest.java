package pers.neige.engine.client.gui;

import org.junit.jupiter.api.Test;
import pers.neige.engine.client.gui.PixelGrid.Rect;
import static org.junit.jupiter.api.Assertions.*;

class PixelClipTest {
    @Test void fractionalAnimationStableOnHalfTexelBoundaries() {
        Rect box = new Rect(433,319,1489,775);
        for (Rect viewport : new Rect[]{null,new Rect(447,321,1250,669)}) {
            var p = PixelClip.nearest(box,viewport,704,304);
            assertNotNull(p);
            for (int i = 0; i < p.area().width(); i++) {
                float u = p.u0() + (p.u1()-p.u0())*(i+.5f)/p.area().width();
                int texel = ((i + p.area().x() - box.x()) * 2 + 1)/3;
                assertEquals(texel,(int)(Math.nextDown(u)*704));
                assertEquals(texel,(int)(Math.nextUp(u)*704));
            }
        }
        assertEquals(PixelClip.crop(box,null),PixelClip.nearest(box,null,1056,456));
        assertNull(PixelClip.nearest(box,null,0,304));
    }
    @Test void scaledThumbPreservesAllOriginalTexelBoundaries() {
        Rect thumb = new Rect(704,329,726,365);
        PixelClip image = PixelClip.sample(thumb,null,704.2,329,21.6,36);
        assertNotNull(image);
        int[] expected = {0,0,0,1,1,2,2,3,3,3,4,4,5,5,5,6,6,7,7,8,8,8};
        for (int i = 0; i < thumb.width(); i++) {
            double u = image.u0() + (image.u1() - image.u0()) * (i + 0.5) / thumb.width();
            assertEquals(expected[i], (int) (u * 9));
        }
        assertNull(PixelClip.sample(thumb,null,1,2,Double.NaN,3));
        assertNull(PixelClip.sample(thumb,new Rect(0,0,50,80),704.2,329,21.6,36));
    }
    @Test void exactRightBoundary() {
        Rect card = new Rect(1037,630,1171,680);
        var v = PixelClip.crop(card,new Rect(749,630,1171,685));
        assertEquals(new PixelClip(card,0,1,0,1),v);
        assertTrue(v.area().contains(1170.5,645.5));
        assertFalse(v.area().contains(1171,645.5));
    }
    @Test void nestedScrollDoesNotRescaleVisiblePortion() {
        Rect view = PixelClip.intersect(new Rect(-1,0,40,20),new Rect(3,7,33,19));
        Rect art = new Rect(-7,-1,43,23);
        assertEquals(new PixelClip(new Rect(3,7,33,19),.2f,.8f,8f/24,20f/24),PixelClip.crop(art,view));
    }
    @Test void skipInvisibleAndZeroSized() {
        Rect view=new Rect(0,0,18,24);
        assertNull(PixelClip.crop(new Rect(0,24,18,48),view));
        assertNull(PixelClip.crop(new Rect(7,7,7,18),view));
        assertNull(PixelClip.crop(view,new Rect(18,2,22,19)));
        assertEquals(view,PixelClip.crop(view,null).area());
    }
}
