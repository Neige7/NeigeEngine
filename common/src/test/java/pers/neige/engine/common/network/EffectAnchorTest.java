package pers.neige.engine.common.network;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EffectAnchorTest {
    @Test
    void entityTargetsDefaultToSelfAndAcceptTrackedUuids() {
        var self = UUID.randomUUID();
        var other = UUID.randomUUID();
        var play = EffectAnchor.parse("attach-effect", " comet ", self);
        assertEquals("comet", play.id());
        assertEquals(self.toString(), play.data().getString("target", ""));
        var target = EffectAnchor.parse("attach-effect", "comet  " + other, self);
        assertEquals(other.toString(), target.data().getString("target", ""));
        assertNull(EffectAnchor.parse("attach-effect", "comet bad-target", self));
    }

    @Test
    void coordinatesMustBeFiniteAndComplete() {
        var self = UUID.randomUUID();
        var play = EffectAnchor.parse("play-effect-at", "impact -2.25 64 17", self);
        assertEquals(-2.25, play.data().getDouble("x", 0));
        assertEquals(64, play.data().getDouble("y", 0));
        assertEquals(17, play.data().getDouble("z", 0));
        assertNull(EffectAnchor.parse("play-effect-at", "impact 4 5", self));
        assertNull(EffectAnchor.parse("play-effect-at", "impact NaN 5 6", self));
        assertNull(EffectAnchor.parse("play-effect-at", "impact 4 5 30000001", self));
    }
}
