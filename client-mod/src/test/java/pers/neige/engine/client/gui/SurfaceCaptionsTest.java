package pers.neige.engine.client.gui;

import java.util.*;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.gui.SurfaceCaptions.Cue;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceCaptionsTest {
    @Test void skipAndRewindUseTheCurrentCaptionOnly(){
        var s=new SurfaceCaptions(List.of(new Cue(0,40,"最初的台词"),new Cue(7500,40,"接着是你"),new Cue(57600,0,"")),0);
        assertEquals(-1,s.sample(-1).index());
        assertEquals(1,s.sample(0).glyphs());
        assertEquals(2,s.sample(40).glyphs());
        assertEquals(0,s.sample(7499).index());
        assertEquals(1,s.sample(7500).index());
        assertEquals(1,s.sample(7500).glyphs());
        assertEquals("",s.sample(57600).text());
        assertEquals("接着是你",s.sample(57599).text());
        assertEquals("",s.sample(Long.MAX_VALUE).text());
    }
    @Test void repeatNeverAccumulatesDrift(){
        var s=new SurfaceCaptions(List.of(new Cue(0,0,""),new Cue(200,0,"."),new Cue(400,0,".."), new Cue(600,0,"...")),800);
        for(int i=0;i<10000;i++) assertEquals((i%800)/200,s.sample(i).index());
        assertEquals("...",s.sample(800000799L).text());
        assertThrows(IllegalArgumentException.class,()->new SurfaceCaptions(List.of(new Cue(0,0,""),new Cue(0,0,"bad")),0));
        assertThrows(IllegalArgumentException.class,()->new SurfaceCaptions(List.of(new Cue(80,0,"bad")),80));
    }
    @Test void alphaAtBothEnds(){
        int[] times={-1,0,450,900,57599,57600,58050,58500,59300};
        int[] values={0,0,128,255,255,255,128,0,0};
        for(int i=0;i<times.length;i++)assertEquals(values[i],SurfaceCaptions.fade(times[i],0,900,57600,900));
        assertEquals(255,SurfaceCaptions.fade(0,0,0,0,0));
    }
}
