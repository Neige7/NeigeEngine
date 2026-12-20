package pers.neige.engine.client.effect.camera;

import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.network.CameraCommand;
import static org.junit.jupiter.api.Assertions.*;

class CameraDraftTest {
    private static @NonNull CameraPath.Pose pose(double x) {
        return new CameraPath.Pose(x, 65, 2, 735, -5, 10, 1.2f);
    }

    @Test
    void replayUsesRecordedTimesAndHoldsTheLastPoseUntilExpiry() {
        val draft = new CameraDraft();
        assertFalse(draft.capture(pose(0), 99, new CameraCommand.Mark(1)));
        assertTrue(draft.capture(pose(0), 100, null));
        assertTrue(draft.recording());
        assertFalse(draft.capture(pose(99), 100, new CameraCommand.Mark(-1)));
        assertTrue(draft.capture(pose(10), 110, new CameraCommand.Mark(-1)));
        assertFalse(draft.edit(new CameraCommand.Edit(10, "x", 42)));
        assertNull(draft.replay());
        assertTrue(draft.finish());
        val data = draft.replay();
        assertEquals(11, data.getInt("duration-ticks", -1));
        val path = new CameraPath(data, 11);
        assertFalse(path.relative);
        assertEquals(2.5, path.sample(2.5).x());
        assertEquals(15, path.sample(0).yaw());
        assertEquals(10, path.sample(10.8).x());
        assertEquals(1.2f, path.sample(10).fovScale());
        val track = new CameraTrack(data, null);
        for (int i = 0; i < 10; i++) assertFalse(track.tick());
        assertTrue(track.tick());
    }

    @Test
    void editsRetimeAndDeleteWithoutDamagingThePreviousSnapshot() {
        val draft = new CameraDraft();
        draft.capture(pose(0), 100, null);
        draft.capture(pose(2), 102, new CameraCommand.Mark(20));
        draft.capture(pose(5), 103, new CameraCommand.Mark(10));
        draft.finish();
        val before = draft.replay();
        assertFalse(draft.edit(new CameraCommand.Edit(10, "tick", 20)));
        assertFalse(draft.edit(new CameraCommand.Edit(6, "x", 33)));
        assertFalse(draft.remove(5));
        assertTrue(draft.edit(new CameraCommand.Edit(10, "tick", 30)));
        assertTrue(draft.edit(new CameraCommand.Edit(30, "x", 9)));
        assertTrue(draft.edit(new CameraCommand.Edit(30, "fov-scale", 0.5)));
        assertTrue(draft.remove(20));
        assertEquals(30, draft.lastTick());
        val path = new CameraPath(draft.replay(), 31);
        assertEquals(4.5, path.sample(15).x());
        assertEquals(0.5, path.sample(30).fovScale());
        assertEquals(5, new CameraPath(before, 21).sample(10).x());
        assertTrue(draft.remove(0));
        assertNull(draft.replay());
        draft.clear();
        assertEquals(0, draft.size());
        assertEquals(-1, draft.lastTick());
    }

    @Test
    void boundsRecordingAndLeavesTheDraftIntactOnBadSamples() {
        val draft = new CameraDraft();
        draft.capture(pose(0), 0, null);
        assertFalse(draft.capture(pose(1), 72000, new CameraCommand.Mark(-1)));
        for (int i = 1; i < 512; i++) assertTrue(draft.capture(pose(i), i, new CameraCommand.Mark(-1)));
        assertFalse(draft.capture(pose(512), 512, new CameraCommand.Mark(-1)));
        assertFalse(draft.capture(pose(Double.NaN), 6, null));
        assertEquals(512, draft.size());
        draft.clear();
        assertFalse(draft.recording());
        assertFalse(draft.finish());
    }
}
