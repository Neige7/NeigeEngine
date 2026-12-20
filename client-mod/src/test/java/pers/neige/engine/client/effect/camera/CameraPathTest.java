package pers.neige.engine.client.effect.camera;

import java.util.List;
import java.util.Map;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class CameraPathTest {
    @Test
    void wireRoundTripHonoursPositionTimingAndShortestArc() throws Exception {
        val data = new NbtCompound().putString("space", "world").putBoolean("collision", true)
            .putBoolean("smooth", false).put("path", List.of(
                Map.of("tick", 2, "x", 1.5, "yaw", 170),
                Map.of("tick", 12, "x", 6.5, "yaw", -170, "fov-scale", 0.5)));
        val path = new CameraPath(NbtCodec.decode(NbtCodec.encode(data)), 20);
        assertFalse(path.relative);
        assertFalse(path.collision);
        assertEquals(1.5, path.sample(0).x());
        assertEquals(4, path.sample(7).x());
        assertEquals(180, path.sample(7).yaw());
        assertEquals(0.75, path.sample(7).fovScale());
        assertEquals(6.5, path.sample(20).x());
    }

    @Test
    void relativePathEasesAndCanHold() {
        val path = new CameraPath(new NbtCompound().put("path", List.of(
            Map.of("tick", 0), Map.of("tick", 8, "y", 8), Map.of("tick", 18, "y", 8))), 20);
        assertTrue(path.relative);
        assertEquals(1.25, path.sample(2).y());
        assertEquals(8, path.sample(11.5).y());
    }

    @Test
    void focusesMovingTargetsFromTheRenderedPositionAndPreservesRollAndFov() {
        val view = new CameraPath.Pose(2, 65, -4, 0, 0, 8, 0.8f);
        val left = view.lookAt(1, 64, -4, 1);
        assertEquals(90, left.yaw(), 0.001);
        assertEquals(45, left.pitch(), 0.001);
        val right = view.lookAt(3, 66, -4, 1);
        assertEquals(-90, right.yaw(), 0.001);
        assertEquals(-45, right.pitch(), 0.001);
        assertEquals(view.roll(), right.roll());
        assertEquals(view.fovScale(), right.fovScale());
        assertEquals(view, view.lookAt(2, 65, -4, 1));
    }

    @Test
    void focusCrossesTheYawSeamByTheShortArcAndKeepsHeadingAtThePoles() {
        val view = new CameraPath.Pose(0, 0, 0, 179, 20, 0, 1);
        val blended = view.lookAt(Math.sin(Math.toRadians(1)), 0, -Math.cos(Math.toRadians(1)), 0.5);
        assertEquals(180, blended.yaw(), 0.001);
        assertEquals(10, blended.pitch(), 0.001);
        assertEquals(179, view.lookAt(0, 8, 0, 1).yaw());
        assertEquals(-90, view.lookAt(0, 8, 0, 1).pitch());
    }

    @Test
    void rejectsInvalidPaths() {
        for (val point : List.of(Map.of("tick", 0), Map.of("tick", 11), Map.of("tick", 1.5),
            Map.of("tick", 1, "pitch", 100), Map.of("tick", 2, "x", Double.NaN))) {
            val data = new NbtCompound().put("path", List.of(Map.of("tick", 0), point));
            assertThrows(IllegalArgumentException.class, () -> new CameraPath(data, 10));
        }
    }
}
