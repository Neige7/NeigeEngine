package pers.neige.engine.client.gui;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.gui.AlphaTrack.Cue;

class AlphaTrackTest {
    @Test void endpointsAndGaps() {
        var steps = new Cue[]{new Cue(0,650,0,1), new Cue(4300,1100,1,0)};
        var a = new AlphaTrack(steps);
        steps[0] = null;
        assertEquals(0, a.sample(-1));
        assertEquals(0, a.sample(0));
        assertEquals(128, a.sample(325));
        assertEquals(255, a.sample(650));
        assertEquals(255, a.sample(4050));
        assertEquals(255, a.sample(4300));
        assertEquals(128, a.sample(4850));
        assertEquals(0, a.sample(5400));
        assertEquals(0, a.sample(Long.MAX_VALUE));
    }
    @Test void rejectInvalidOrReorderedCues() {
        assertThrows(IllegalArgumentException.class, () -> new Cue(-1, 4, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Cue(10, 0, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Cue(10, 1, Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new Cue(10, 1, 0, 1.1));
        assertThrows(IllegalArgumentException.class, () -> new AlphaTrack());
        assertThrows(IllegalArgumentException.class, () -> new AlphaTrack(new Cue(1,5,0,1), new Cue(4,2,1,0)));
    }
}
