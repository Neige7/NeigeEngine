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
    void inputClockHandlesAdjacentLocksWithoutRemovingAuthoredGaps() {
        int[] main = {7500, 1500, 9000, 1500, 12000, 3000, 15000, 3000, 40000, 4000};
        for (long t : new long[]{0, 7499, 10500, 11999, 18000, 39999, 44000}) assertFalse(CameraMovement.holds(main, t));
        for (long t : new long[]{7500, 8999, 9000, 10499, 12000, 14999, 15000, 40000, 43999})
            assertTrue(CameraMovement.holds(main, t));
        int[] intro = {0, 12000, 7500, 12000, 18000, 15000, 29300, 15000, 36500, 15000, 48000, 15000};
        for (int i = 0; i < 63000; i++) assertTrue(CameraMovement.holds(intro, i));
        assertFalse(CameraMovement.holds(intro, 63000));
    }

    @Test
    void checksMovementCuesAndKeepsItsOwnCopy() {
        int[] source = {0, 12000, 7500, 12000, 18000, 15000, 20000, 0};
        int[] cues = CameraMovement.checked(source);
        source[1] = 20;
        assertEquals(12000, cues[1]);
        for (int[] invalid : List.of(new int[]{1}, new int[]{0, -1}, new int[]{9, 1, 8, 2},
                new int[]{-1, 30}, new int[]{0, 120001}, new int[1026])) {
            assertThrows(IllegalArgumentException.class, () -> CameraMovement.checked(invalid));
        }
    }

    @Test
    void distancesDriveTimingAndTheWholePathEasesOnce() throws Exception {
        val preset = new NbtCompound().putString("timing", "distance").putBoolean("smooth", false)
            .put("path", List.of(Map.of("x", 0), Map.of("x", 1), Map.of("x", 1, "z", 3)));
        val linear = new CameraPath(NbtCodec.decode(NbtCodec.encode(preset)), 40);
        assertEquals(1, linear.sample(10).x());
        assertEquals(1, linear.sample(20).z());
        val eased = new CameraPath(preset.putBoolean("smooth", true), 40);
        assertEquals(0.625, eased.sample(10).x());
        assertEquals(1, eased.sample(20).z());
        assertEquals(3, eased.sample(40).z());
    }

    @Test
    void pointSpeedsSlowDownIntoThePeakAndOffsetsRemainDegrees() throws Exception {
        val preset = new NbtCompound().putString("timing", "distance").putBoolean("smooth", false)
            .put("path", List.of(Map.of("speed", 4, "fov-offset", -2), Map.of("speed", 0.15, "y", 100,
                "fov-offset", 1.6792029), Map.of("speed", 4, "y", 0)));
        val path = new CameraPath(NbtCodec.decode(NbtCodec.encode(preset)), 200);
        assertEquals(68, path.sample(0).fieldOfView(70, 1));
        assertEquals(71.6792029, path.sample(100).fieldOfView(70, 1), 1e-6);
        assertEquals(101.6792029, path.sample(100).lookAt(20, 45, 2, 0.5).fieldOfView(100, 1), 1e-6);
        assertEquals(70, path.sample(100).fieldOfView(70, 0));
        assertEquals(175, path.sample(100).fieldOfView(174, 1));
        assertTrue(path.sample(50).y() > 70);
        assertEquals(path.sample(50).y(), path.sample(150).y(), 1e-9);
        assertEquals(0, path.sample(200).y());
    }

    @Test
    void rejectsMixedTimelinesAndUnsafeLensValues() {
        for (val p : List.of(Map.of("x", 0), Map.of("x", 1, "tick", 1), Map.of("x", 1, "speed", 0),
                Map.of("x", 1, "speed", 6.1), Map.of("x", 1, "fov-offset", Double.NaN))) {
            val data = new NbtCompound().putString("timing", "distance").put("path", List.of(Map.of("x", 0), p));
            assertThrows(IllegalArgumentException.class, () -> new CameraPath(data, 10));
        }
    }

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
