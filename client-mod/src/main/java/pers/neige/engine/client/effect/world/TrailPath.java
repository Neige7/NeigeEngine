package pers.neige.engine.client.effect.world;

import java.util.ArrayDeque;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import pers.neige.engine.common.nbt.NbtCompound;

/** Server-independent tick samples. A teleport starts a fresh strip. */
final class TrailPath {
    record Point(int tick, double x, double y, double z) {
        double distanceSquared(double x, double y, double z) {
            double dx = x - this.x, dy = y - this.y, dz = z - this.z;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    private final @NonNull ArrayDeque<Point> history = new ArrayDeque<>();
    private final int interval;
    private final int lifetime;
    private final double cutoff;
    private @NonNull List<Point> snapshot = List.of();
    private @Nullable Point lastAnchor;

    TrailPath(@NonNull NbtCompound data) {
        interval = Math.clamp(data.getInt("sample-ticks", 1), 1, 20);
        lifetime = Math.clamp(data.getInt("lifetime-ticks", 16), interval + 1, interval * 128);
        double distance = Math.clamp(data.getDouble("break-distance", 8), 0.1, 128);
        cutoff = distance * distance;
    }

    void reset() {
        history.clear();
        snapshot = List.of();
        lastAnchor = null;
    }

    // A swing opposite a teleport can leave two nearby tips even though the wielder crossed the cutoff.
    void sampleLocator(int tick, double x, double y, double z, @NonNull Matrix4f transform) {
        if (lastAnchor != null && lastAnchor.distanceSquared(x, y, z) > cutoff) reset();
        lastAnchor = new Point(tick, x, y, z);
        sample(tick, x + transform.m30(), y + transform.m31(), z + transform.m32());
    }

    void sample(int tick, double x, double y, double z) {
        boolean changed = false;
        while (!history.isEmpty() && tick - history.getFirst().tick >= lifetime) {
            history.removeFirst();
            changed = true;
        }
        val last = history.peekLast();
        if (last != null) {
            double moved = last.distanceSquared(x, y, z);
            if (moved > cutoff) history.clear();
            else if (tick - last.tick < interval) {
                if (changed) snapshot = List.copyOf(history);
                return;
            } else if (moved < 1.0e-8) history.removeLast();
        }
        history.addLast(new Point(tick, x, y, z));
        snapshot = List.copyOf(history);
    }

    @NonNull List<Point> points() { return snapshot; }

    float opacity(@NonNull Point point, float time) {
        return Math.clamp(1 - (time - point.tick) / lifetime, 0, 1);
    }
}
