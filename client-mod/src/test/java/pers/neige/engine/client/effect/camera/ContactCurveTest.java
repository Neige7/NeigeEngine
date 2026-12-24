package pers.neige.engine.client.effect.camera;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ContactCurveTest {
    @Test void avoidsMovingBackwardsDuringAHitOrMissAndRecovers() {
        double[] cue={333.3,416.7,541.7,625,583.3};
        for (int i=0;i<cue.length;i++) {
            var curve=new ContactCurve(1.8,cue[i],i<2?25:34,i<2?16:i==4?30:22,115,145);
            for (double hit:new double[]{-1, cue[i]/1.8, cue[i]/1.8+50}) {
                double before=0;
                for (int ms=0;ms<=1000;ms++) {
                    double raw=ms*1.8;
                    double at=curve.localTime(raw,hit<0?-1:ms-hit);
                    assertTrue(at>=before && at<=raw);
                    if (ms>650) assertEquals(raw,at,1e-8);
                    before=at;
                }
            }
        }
    }
    @Test void onlyAcknowledgedContactAddsTheSecondDelay() {
        var curve=new ContactCurve(1.8,583.3,34,30,115,145);
        assertEquals(54,curve.localTime(680,-1)-curve.localTime(680,45.6),1e-9);
        assertEquals(0,curve.localTime(0,5));
        assertEquals(0,curve.localTime(Double.NaN,-1));
        assertEquals(0,curve.localTime(-1,-1));
        assertThrows(IllegalArgumentException.class,()->new ContactCurve(8,50,100,30,1,0));
    }
}
