package pers.neige.engine.client.effect.camera;

import lombok.NonNull;
import lombok.val;
import pers.neige.engine.common.nbt.NbtCompound;

/** Absolute or player-relative points. The first/last poses hold outside their interval. */
public final class CameraPath {
    public record Pose(double x, double y, double z, float yaw, float pitch, float roll, float fovScale, float fovOffset) {
        public Pose(double x, double y, double z, float yaw, float pitch, float roll, float fovScale) {
            this(x, y, z, yaw, pitch, roll, fovScale, 0);
        }

        double fieldOfView(double current, double weight) {
            return Math.clamp(current + (current * (fovScale - 1) + fovOffset) * weight, 1, 175);
        }

        private static float angle(float a, float b, double mix) {
            return (float) (a + Math.IEEEremainder(b - a, 360) * mix);
        }

        @NonNull Pose interpolate(@NonNull Pose end, double t) {
            return new Pose(x + (end.x - x) * t, y + (end.y - y) * t, z + (end.z - z) * t,
                angle(yaw, end.yaw, t), (float) (pitch + (end.pitch - pitch) * t), angle(roll, end.roll, t),
                (float) (fovScale + (end.fovScale - fovScale) * t),
                (float) (fovOffset + (end.fovOffset - fovOffset) * t));
        }

        @NonNull Pose lookAt(double targetX, double targetY, double targetZ, double weight) {
            double dx = targetX - x, dy = targetY - y, dz = targetZ - z;
            double horizontal = Math.hypot(dx, dz);
            if (horizontal < 1e-7 && Math.abs(dy) < 1e-7) return this;
            float heading = horizontal < 1e-7 ? yaw : (float) Math.toDegrees(Math.atan2(-dx, dz));
            float elevation = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
            return new Pose(x, y, z, angle(yaw, heading, weight),
                (float) (pitch + (elevation - pitch) * weight), roll, fovScale, fovOffset);
        }
    }

    private final @NonNull Pose[] points;
    private final double @NonNull [] ticks;
    private final double @NonNull [] speeds;
    private final boolean distance;
    private final boolean smooth;
    final boolean relative;
    final boolean collision;

    CameraPath(@NonNull NbtCompound preset, int duration) {
        val list = preset.getList("path");
        if (list == null || list.size() < 2 || list.size() > 512) throw new IllegalArgumentException("Camera path size");
        relative = switch (preset.getString("space", "relative")) {
            case "relative" -> true;
            case "world" -> false;
            default -> throw new IllegalArgumentException("Camera space");
        };
        collision = relative && preset.getBoolean("collision", false);
        smooth = preset.getBoolean("smooth", true);
        points = new Pose[list.size()];
        ticks = new double[list.size()];
        speeds = new double[list.size()];
        distance = switch (preset.getString("timing", "ticks")) {
            case "ticks" -> false;
            case "distance" -> true;
            default -> throw new IllegalArgumentException("Camera timing");
        };
        for (int i = 0; i < points.length; i++) {
            if (!(list.get(i).value() instanceof NbtCompound data)) throw new IllegalArgumentException("Camera point");
            if (distance) {
                if (data.contains("tick")) throw new IllegalArgumentException("Cannot mix distance and ticks");
                speeds[i] = value(data, "speed", 1, 0.15, 6);
            } else {
                double at = data.getDouble("tick", -1);
                if (!Double.isFinite(at) || at != (int) at || at > duration || at <= (i == 0 ? -1 : ticks[i-1])) {
                    throw new IllegalArgumentException("Expected increasing camera point ticks");
                }
                ticks[i] = at;
            }
            points[i] = new Pose(value(data, "x", 0, -30000000, 30000000), value(data, "y", 0, -30000000, 30000000),
                value(data, "z", 0, -30000000, 30000000), (float) value(data, "yaw", 0, -3600, 3600),
                (float) value(data, "pitch", 0, -90, 90), (float) value(data, "roll", 0, -3600, 3600),
                (float) value(data, "fov-scale", 1, 0.1, 2),
                (float) value(data, "fov-offset", 0, -175, 175));
            val point = points[i];
            if (collision && point.x * point.x + point.y * point.y + point.z * point.z > 128 * 128) {
                throw new IllegalArgumentException("Collision path exceeds 128 blocks");
            }
            if (distance && i > 0) {
                val prev = points[i - 1];
                double length = Math.hypot(Math.hypot(point.x - prev.x, point.z - prev.z), point.y - prev.y);
                // Integrate a linear ramp between the endpoint velocities. Normalising the
                // accumulated travel times keeps the requested total duration exact.
                ticks[i] = ticks[i - 1] + 2 * length / (speeds[i - 1] + speeds[i]);
                if (ticks[i] <= ticks[i - 1]) throw new IllegalArgumentException("Empty camera segment");
            }
        }
        if (distance) {
            int last = ticks.length - 1;
            if (duration < 1) throw new IllegalArgumentException("Camera duration");
            for (int i = 1; i < last; i++) ticks[i] = duration * (ticks[i] / ticks[last]);
            ticks[last] = duration;
        }
    }

    private static double value(@NonNull NbtCompound data, @NonNull String key, double fallback, double min, double max) {
        double value = data.getDouble(key, data.contains(key) ? Double.NaN : fallback);
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException("Camera " + key);
        return value;
    }

    @NonNull Pose sample(double time) {
        int lo = 0, hi = ticks.length - 1;
        if (time <= ticks[0]) return points[0];
        if (time >= ticks[hi]) return points[hi];
        if (distance && smooth) {
            double u = time / ticks[hi];
            time = ticks[hi] * u * u * (3 - 2 * u);
        }
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (time < ticks[mid]) hi = mid;
            else lo = mid;
        }
        double t = (time - ticks[lo]) / (ticks[hi] - ticks[lo]);
        if (distance) {
            double start = speeds[lo], end = speeds[hi];
            return points[lo].interpolate(points[hi], t * (2 * start + (end - start) * t) / (start + end));
        }
        return points[lo].interpolate(points[hi], smooth ? t * t * (3 - 2 * t) : t);
    }
}
