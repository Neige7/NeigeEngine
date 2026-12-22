package pers.neige.engine.client.effect.world;

import java.util.Properties;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BedrockEventLimitsTest {
    @Test
    void defaultsAndInvalidPropertiesKeepTheOriginalBounds() {
        val limits = BedrockEventLimits.read(new Properties());
        assertEquals(new BedrockEventLimits(128, 16, 32), limits);
        for (String invalid : new String[]{"", "NaN", "-2", "0", "3000000000"}) {
            assertEquals(limits, read(invalid, invalid, invalid));
        }
        assertEquals(limits, read("513", "513", "1025"));
        assertTrue(limits.accepts("particle", 15, 31));
        assertFalse(limits.accepts("particle", 16, 16));
        assertFalse(limits.accepts("particle", 0, 32));
    }

    @Test
    void extraSlotsOnlyAdmitParticlesAndBothCountsMustFit() {
        val limits = read(" 512 ", "512", "1024");
        assertEquals(new BedrockEventLimits(512, 512, 1024), limits);
        assertTrue(limits.accepts("particle", 511, 1023));
        assertFalse(limits.accepts("particle", 512, 512));
        assertFalse(limits.accepts("particle", 0, 1024));
        assertTrue(limits.accepts("sound", 15, 31));
        assertFalse(limits.accepts("sound", 16, 16));
        assertFalse(limits.accepts("sound", 0, 32));
        val small = read("0", "3", "2");
        assertEquals(new BedrockEventLimits(128, 3, 2), small);
        assertFalse(small.accepts("particle", 2, 2));
        assertFalse(small.accepts("sound", 0, 2));
    }

    private static BedrockEventLimits read(String events, String perModel, String total) {
        val settings = new Properties();
        settings.setProperty("neigeengine.bedrock.maxAnimationEvents", events);
        settings.setProperty("neigeengine.bedrock.maxParticleChildrenPerModel", perModel);
        settings.setProperty("neigeengine.bedrock.maxParticleChildren", total);
        return BedrockEventLimits.read(settings);
    }
}
