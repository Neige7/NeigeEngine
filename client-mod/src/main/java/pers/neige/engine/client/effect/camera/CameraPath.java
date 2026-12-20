package pers.neige.engine.client.effect.camera;

import lombok.NonNull;
import lombok.val;
import pers.neige.engine.common.nbt.NbtCompound;

/** Absolute or player-relative points. The first/last poses hold outside their interval. */
public final class CameraPath {
    public record Pose(double x, double y, double z, float yaw, float pitch, float roll, float fovScale) {
        private static float angle(float a, float b, double mix) {
            return (float) (a + Math.IEEEremainder(b - a, 360) * mix);
        }

        @NonNull Pose interpolate(@NonNull Pose end, double t) {
            return new Pose(x + (end.x - x) * t, y + (end.y - y) * t, z + (end.z - z) * t,
                angle(yaw, end.yaw, t), (float) (pitch + (end.pitch - pitch) * t), angle(roll, end.roll, t),
                (float) (fovScale + (end.fovScale - fovScale) * t));
        }

        @NonNull Pose lookAt(double targetX, double targetY, double targetZ, double weight) {
            double dx = targetX - x, dy = targetY - y, dz = targetZ - z;
            double horizontal = Math.hypot(dx, dz);
            if (horizontal < 1e-7 && Math.abs(dy) < 1e-7) return this;
            float heading = horizontal < 1e-7 ? yaw : (float) Math.toDegrees(Math.atan2(-dx, dz));
            float elevation = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
            return new Pose(x, y, z, angle(yaw, heading, weight),
                (float) (pitch + (elevation - pitch) * weight), roll, fovScale);
        }
    }

    private final @NonNull Pose[] points;
    private final int @NonNull [] ticks;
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
        ticks = new int[list.size()];
        for (int i = 0; i < points.length; i++) {
            if (!(list.get(i).value() instanceof NbtCompound data)) throw new IllegalArgumentException("Camera point");
            double at = data.getDouble("tick", -1);
            if (!Double.isFinite(at) || at != (int) at || at > duration || at <= (i == 0 ? -1 : ticks[i-1])) {
                throw new IllegalArgumentException("Expected increasing camera point ticks");
            }
            ticks[i] = (int) at;
            points[i] = new Pose(value(data, "x", 0, -30000000, 30000000), value(data, "y", 0, -30000000, 30000000),
                value(data, "z", 0, -30000000, 30000000), (float) value(data, "yaw", 0, -3600, 3600),
                (float) value(data, "pitch", 0, -90, 90), (float) value(data, "roll", 0, -3600, 3600),
                (float) value(data, "fov-scale", 1, 0.1, 2));
            val point = points[i];
            if (collision && point.x * point.x + point.y * point.y + point.z * point.z > 128 * 128) {
                throw new IllegalArgumentException("Collision path exceeds 128 blocks");
            }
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
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (time < ticks[mid]) hi = mid;
            else lo = mid;
        }
        double t = (time - ticks[lo]) / (ticks[hi] - ticks[lo]);
        return points[lo].interpolate(points[hi], smooth ? t * t * (3 - 2 * t) : t);
    }
}
