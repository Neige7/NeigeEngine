package pers.neige.engine.client.effect.screen;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GlowProfileTest {
    private static final GlowProfile BASE = GlowProfile.OFF.change(
        "set@enable=true@strength=1.4@radius=45@quality=1@passes=7@renderRange=32@maxResolution=1920");

    @Test
    void localSettingsAndRuntimeOverridesAreSeparate() {
        assertFalse(GlowProfile.OFF.enabled());
        assertEquals(1.4f, BASE.strength());
        assertEquals(45, BASE.radius());
        assertEquals(7, BASE.passes());
        assertEquals(6, BASE.iterations());
        assertEquals(1, BASE.divisor(1920, 1009));
        assertEquals(2, BASE.divisor(3840, 2160));
        assertEquals(3, BASE.divisor(1900, 3841));
        assertTrue(BASE.within(32,0,0));
        assertFalse(BASE.within(32,0.01f,0));
        assertFalse(BASE.change("stop").within(0,0,0));
        assertTrue(BASE.change("range@0").within(4096,4096,4096));
        var item = BASE.change("set@enable=true@strength=1.2@radius=3@quality=2@passes=2@renderRange=24@maxResolution=1920");
        assertEquals(2, item.iterations());
        assertEquals(2, item.divisor(800, 600));
        assertEquals(3, item.radius());
        assertEquals(1.2f, item.strength());
        assertEquals(1.4f, BASE.strength());
        assertEquals(24, item.range());
    }

    @Test
    void noRepeatedWideStepOrChangeInVariance() {
        double energy=0;
        var steps=new java.util.HashSet<Float>();
        for (int i=0;i<BASE.iterations();i++) {
            float step=BASE.radiusAt(i);
            energy+=step*step;
            assertTrue(steps.add(step));
        }
        assertEquals(6*45*45,energy,.01);
        for(int i=0;i<6;i++) assertEquals(3,BASE.change("radius@3").radiusAt(i));
    }

    @Test
    void boundedConvolutionRegion() {
        var mat=new org.joml.Matrix4f();
        assertEquals(new GlowArea(23,23,77,77), GlowArea.project(mat,100,100,-.5f,-.5f,0,.5f,.5f,0));
        var padded=GlowArea.project(mat,101,51,0,0,0,0,0,0).spread(101,51,200,2);
        assertEquals(new GlowArea(0,21,101,30),padded);
        assertEquals(909,padded.pixels());
        assertEquals(new GlowArea(0,0,101,51), GlowArea.project(mat.m33(-1),101,51,0,0,0,0,0,0));
    }

    @Test
    void rejectsBadParameters() {
        for (var bad : List.of("strength@NaN","radius@0","passes@-1","range@Infinity","quality@5",
                "set@range=5@renderRange=6","maxResolution@-1","start@false","set@enable=yes","custom@a")) {
            assertThrows(IllegalArgumentException.class, () -> BASE.change(bad));
        }
    }
}
