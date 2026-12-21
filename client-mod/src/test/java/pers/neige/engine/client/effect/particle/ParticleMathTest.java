package pers.neige.engine.client.effect.particle;

import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParticleMathTest {
    @Test
    void supportsDegreeAnglesArithmeticAndParticleInputs() {
        val motion = ParticleMath.compile("2 * math.sin(180 * v.particle_age / variable.particle_lifetime) + .125");
        assertEquals(2.125f, motion.at(0.25f, 1, 0.5f, 3), 1e-6);
        assertEquals(-1, ParticleMath.compile("math.cos(180)").at(0, 0), 1e-6);
        assertEquals(3, ParticleMath.compile(" Math.floor(2.5) - 2 * -(3-2) - 1e0 ").at(0, 0));
        assertEquals(1, ParticleMath.compile("math.mod(9,4)").at(0, 0));
        assertEquals(8, ParticleMath.compile("math.pow(2,3)").at(0, 0));
        assertEquals(3, ParticleMath.compile("math.lerp(2,4,math.clamp(v.emitter_age,0,1))").at(0, 0.5f));
        assertEquals(0, ParticleMath.compile("v.particle_age / 0").at(1, 0));
        assertEquals(0, ParticleMath.compile("math.pow(-1,0.5)").at(0, 0));
    }

    @Test
    void randomChannelsAreStableAcrossComponentsAndFrames() {
        val first = ParticleMath.compile("v.particle_random_1");
        val second = ParticleMath.compile("variable.particle_random_1");
        val speed = ParticleMath.compile("math.random(-4, 7)");
        for (int i = 0; i < 256; i++) {
            float value = first.at(0, 0, 1, i);
            assertEquals(value, second.at(0.5f, 0.5f, 1, i));
            assertTrue(value >= 0 && value < 1);
            assertTrue(speed.at(0, 0, 1, i) >= -4 && speed.at(0, 0, 1, i) <= 7);
        }
        assertNotEquals(first.at(0, 0, 1, 0), first.at(0, 0, 1, 1));
    }

    @Test
    void rejectsUnknownNamesStatementsUnboundedInputAndWrongArity() {
        for (String expression : new String[]{"", ".", "1e309", "nan", "3*(1+2", "()",
                "math.sin(0,1)", "math.abs()", "math.random(0,1,2)", "math.unknown(0)", "v.other",
                "v.x=1", "v.particle_age; 1", "1 2", "1".repeat(513), "-".repeat(20) + "1",
                "1+".repeat(97) + "1"}) {
            assertThrows(IllegalArgumentException.class, () -> ParticleMath.compile(expression), expression);
        }
    }
}
