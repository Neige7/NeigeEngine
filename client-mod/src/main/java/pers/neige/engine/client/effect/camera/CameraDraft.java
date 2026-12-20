package pers.neige.engine.client.effect.camera;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.CameraCommand;

/** One in-memory world-space draft. A replay gets an immutable CameraPath snapshot. */
final class CameraDraft {
    private final @NonNull TreeMap<Integer, Map<String, Number>> frames = new TreeMap<>();
    private long started;
    private boolean recording;

    boolean recording() { return recording; }
    int size() { return frames.size(); }
    int lastTick() { return frames.isEmpty() ? -1 : frames.lastKey(); }

    boolean capture(@NonNull CameraPath.Pose pose, long now, @Nullable CameraCommand.Mark mark) {
        if (mark != null && (!recording || frames.size() >= 512)) return false;
        long tick = mark == null ? 0 : mark.tick() < 0 ? now - started : mark.tick();
        if (tick < 0 || tick > CameraCommand.MAX_TICK || mark != null && frames.containsKey((int) tick)) return false;
        if (!(Math.abs(pose.x()) <= 30000000 && Math.abs(pose.y()) <= 30000000 && Math.abs(pose.z()) <= 30000000
            && Float.isFinite(pose.yaw()) && Float.isFinite(pose.pitch()) && Float.isFinite(pose.roll())
            && Float.isFinite(pose.fovScale()) && pose.fovScale() > 0)) return false;
        if (mark == null) {
            frames.clear();
            started = now;
            recording = true;
        }
        val point = new LinkedHashMap<String, Number>();
        point.put("tick", (int) tick);
        point.put("x", pose.x());
        point.put("y", pose.y());
        point.put("z", pose.z());
        point.put("yaw", Math.IEEEremainder(pose.yaw(), 360));
        point.put("pitch", Math.clamp(pose.pitch(), -90, 90));
        point.put("roll", Math.IEEEremainder(pose.roll(), 360));
        point.put("fov-scale", Math.clamp(pose.fovScale(), 0.1f, 2));
        frames.put((int) tick, point);
        return true;
    }

    boolean edit(@NonNull CameraCommand.Edit edit) {
        val point = frames.get(edit.tick());
        if (recording || point == null) return false;
        if ("tick".equals(edit.field())) {
            int next = (int) edit.value();
            if (frames.containsKey(next)) return false;
            frames.remove(edit.tick());
            frames.put(next, point);
            point.put("tick", next);
        } else {
            point.put(edit.field(), edit.value());
        }
        return true;
    }

    boolean remove(int tick) {
        return !recording && frames.remove(tick) != null;
    }

    boolean finish() {
        boolean wasRecording = recording;
        recording = false;
        return wasRecording;
    }

    void clear() {
        recording = false;
        frames.clear();
    }

    @Nullable NbtCompound replay() {
        if (recording || size() < 2) return null;
        return new NbtCompound().putString("space", "world").putBoolean("smooth", false)
            .putInt("duration-ticks", lastTick() + 1).put("path", frames.values());
    }

    /** Validate the original order before inserting anything in a sorted map. */
    static @NonNull CameraDraft restored(@NonNull List<Map<String, Number>> points, int duration) {
        if (duration < 1 || duration > CameraCommand.MAX_TICK + 1) throw new IllegalArgumentException("Camera duration");
        new CameraPath(new NbtCompound().putString("space", "world").put("path", points), duration);
        val draft = new CameraDraft();
        for (val point : points) draft.frames.put(point.get("tick").intValue(), point);
        if (draft.lastTick() + 1 != duration) throw new IllegalArgumentException("Camera end tick");
        return draft;
    }
}
