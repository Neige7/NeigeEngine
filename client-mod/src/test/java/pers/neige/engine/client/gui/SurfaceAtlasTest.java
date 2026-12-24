package pers.neige.engine.client.gui;

import java.util.*;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.gui.PixelGrid.Rect;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceAtlasTest {
    @Test void clippedRegionRetainsAtlasOrigin(){
        var r=SurfaceAtlas.region(new Rect(17,6,69,52),new Rect(20,15,41,47),219,188,96,0,122,23);
        assertEquals(97.5/219,r.u0(),1e-6);
        assertEquals(108.0/219,r.u1(),1e-6);
        assertEquals(4.5/188,r.v0(),1e-6);
        assertEquals(20.5/188,r.v1(),1e-6);
        assertNull(SurfaceAtlas.region(new Rect(0,0,80,46),new Rect(80,0,120,46),219,188,0,0,40,23));
        assertThrows(IllegalArgumentException.class,()->SurfaceAtlas.region(new Rect(0,0,1,1),null,10,10,0,0,11,10));
    }
    @Test void nativeCapsAndPartialTilesHaveNoOverdrawOrSeams(){
        for(int scale:new int[]{1,2,3,4}) for(int w:new int[]{3,32,38,39,77,78,236,237})
            for(int h:new int[]{6,10,11,24,25,39}){
                Rect box=new Rect(-11,-3,w*scale-11,h*scale-3);
                Rect visible=new Rect(box.x()+1,box.y(),box.right(),box.bottom()-1);
                int[] pixels=new int[box.width()*box.height()];
                SurfaceAtlas.repeat(box,visible,78,24,19,5,scale,t->{
                    Rect r=t.area();
                    for(int y=r.y();y<r.bottom();y++)for(int x=r.x();x<r.right();x++){
                        int ix=x-box.x(),iy=y-box.y(),index=iy*box.width()+ix;
                        if(++pixels[index]!=1)fail("overlap");
                        double u=(t.u0()+(t.u1()-t.u0())*(x-r.x()+0.5)/r.width())*78;
                        double v=(t.v0()+(t.v1()-t.v0())*(y-r.y()+0.5)/r.height())*24;
                        if((int)u!=sample(ix,box.width(),19,78,scale)||(int)v!=sample(iy,box.height(),5,24,scale))
                            fail("altered texel at "+ix+","+iy+" of "+w+"x"+h+" @ "+scale);
                    }
                });
                assertEquals(visible.width()*visible.height(),Arrays.stream(pixels).sum());
            }
    }
    private static int sample(int x,int size,int border,int original,int unit){
        if(x<Math.min((size+1)/2,border*unit))return x/unit;
        if(size-x<=border*unit)return original-1-(size-x-1)/unit;
        return border+(x/unit-border)%(original-2*border);
    }
}
