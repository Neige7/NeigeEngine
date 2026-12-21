package pers.neige.engine.client.effect.world;

import lombok.val;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParticleAnchorTest {
    @Test
    void emptyLocatorKeepsTheExactWorldAnchor() {
        val spawn = ParticleAnchor.capture(29999999.25, 1920.5, -1234.125, null);
        assertEquals(29999999.25, spawn.x());
        assertEquals(1920.5, spawn.y());
        assertEquals(-1234.125, spawn.z());
        assertNull(spawn.orientation());
    }

    @Test
    void snapshotsTranslationOnceAndDoesNotShareTheAnimatedMatrix() {
        val locator = new Matrix4f().translate(1, 2, -3).rotateZ((float) Math.PI / 2).scale(2);
        val first = ParticleAnchor.capture(0.25, 80, -2, locator);
        assertEquals(1, locator.m30());
        locator.translation(-5, 1, 4);
        val second = ParticleAnchor.capture(8, 82, -2, locator);
        locator.zero();
        assertEquals(1.25, first.x());
        assertEquals(82, first.y());
        assertEquals(-5, first.z());
        assertEquals(3, second.x());
        assertEquals(83, second.y());
        assertEquals(2, second.z());
        assertEquals(new Vector3f(), first.orientation().getTranslation(new Vector3f()));
        val v = first.orientation().transformDirection(new Vector3f(1, 0, 0));
        assertTrue(v.equals(new Vector3f(0, 2, 0), 0.00001f));
        assertEquals(new Matrix4f(), second.orientation());
    }
}
