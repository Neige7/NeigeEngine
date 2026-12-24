package pers.neige.engine.client.effect.camera;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CameraImpactTest {
    @Test
    void requiresACurrentMatchingUnconsumedSwing() {
        assertTrue(CameraImpact.matches("attack","attack",0,800,false));
        assertTrue(CameraImpact.matches("attack","attack",800,800,false));
        assertFalse(CameraImpact.matches("attack","attack",801,800,false));
        assertFalse(CameraImpact.matches("attack","attack",20,800,true));
        assertFalse(CameraImpact.matches("attack","idle",20,800,false));
        assertFalse(CameraImpact.matches("","",0,800,false));
        assertFalse(CameraImpact.matches("attack","attack",-1,800,false));
    }

    @Test
    void returnsToZeroWithoutModifyingTheCameraBase() {
        var p=new CameraImpact.Pulse(118,.5,-.25,1.8,2.3);
        assertEquals(0,p.envelope(-1));
        assertEquals(0,p.envelope(0));
        assertTrue(p.envelope(10)>0);
        assertTrue(p.envelope(45)<0);
        assertEquals(0,p.envelope(118));
        assertEquals(0,p.envelope(195));
        assertEquals(0,p.envelope(Double.NaN));
        for (double ms=0;ms<=118;ms+=.25) assertTrue(Math.abs(p.envelope(ms))<=1);
    }

    @Test
    void rejectsUnboundedServerInput() {
        assertThrows(IllegalArgumentException.class,()->new CameraImpact.Pulse(0,1,1,1,1));
        assertThrows(IllegalArgumentException.class,()->new CameraImpact.Pulse(100,Double.NaN,1,1,1));
        assertThrows(IllegalArgumentException.class,()->new CameraImpact.Pulse(100,1,1,11,1));
        assertThrows(IllegalArgumentException.class,()->new CameraImpact.Pulse(100,1,9,1,1));
    }
}
