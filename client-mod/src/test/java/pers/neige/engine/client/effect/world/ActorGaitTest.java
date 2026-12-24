package pers.neige.engine.client.effect.world;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.world.ActorGait.Heading.*;

import java.util.Map;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;

class ActorGaitTest {
    @Test
    void directionsAreRelativeToTheActor() {
        assertEquals(STILL, ActorGait.heading(.001, -.001, 0));
        assertEquals(FORWARD, ActorGait.heading(0, 1, 0));
        assertEquals(LEFT, ActorGait.heading(1, 0, 0));
        assertEquals(BACK, ActorGait.heading(1, .1, 90));
        assertEquals(RIGHT, ActorGait.heading(0, -1, 90));
        assertEquals(LEFT, ActorGait.heading(-1, 0, 180));
        assertEquals(FORWARD, ActorGait.heading(1, 0, -90));
    }

    @Test
    void prioritiesAndSlowFlight() {
        var a = NbtCompound.fromMap(Map.of("ride", "a", "ride-walk", "b", "swim", "c", "swim-walk", "d",
            "glide", "e", "fly", "f", "fly-walk", "g", "fly-sprint", "h", "sneak", "i", "sneak-back", "j"));
        assertEquals("ride-walk", ActorGait.special(a, LEFT, true, true, true, true, true, true));
        assertEquals("swim-walk", ActorGait.special(a, FORWARD, false, false, true, false, false, false));
        assertEquals("glide", ActorGait.special(a, FORWARD, true, false, false, true, true, false));
        assertEquals("fly", ActorGait.special(a, STILL, true, false, false, false, true, true));
        assertEquals("fly-walk", ActorGait.special(a, LEFT, false, false, false, false, true, false));
        assertEquals("fly-sprint", ActorGait.special(a, LEFT, true, false, false, false, true, false));
        assertEquals("sneak-back", ActorGait.special(a, BACK, false, false, false, false, false, true));
        assertNull(ActorGait.special(a, STILL, false, false, false, false, false, false));
    }

    @Test
    void absentKeysPreserveOldPresets() {
        var a = NbtCompound.fromMap(Map.of("walk", "w", "sprint", "s", "sneak", "y"));
        assertNull(ActorGait.special(a, LEFT, false, false, false, false, true, false));
        assertEquals("sneak", ActorGait.special(a, BACK, false, false, false, false, false, true));
        assertEquals("w", ActorGait.ground(a, RIGHT, false, "rest"));
        assertEquals("rest", ActorGait.ground(a, STILL, false, "rest"));
        assertEquals("s", ActorGait.ground(a, STILL, true, "rest"));
        var b = NbtCompound.fromMap(Map.of("walk", "w", "walk-left", "l"));
        assertEquals("l", ActorGait.ground(b, LEFT, false, "rest"));
        assertEquals("w", ActorGait.ground(b, BACK, false, "rest"));
    }
}
