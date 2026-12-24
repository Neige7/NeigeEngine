package pers.neige.engine.common.network;

import java.util.Objects;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/**
 * An independent world-space instance. With a target, x/y/z are an offset in world axes.
 * Velocity is measured in blocks per tick. Rotations are right-handed degrees in Y, X, Z
 * order, relative to the body rotation when followBody is set. Size is constant for the cast.
 */
public record ScenePlacement(UUID instance, @Nullable UUID target, double x, double y, double z,
                             double vx, double vy, double vz, double yaw, double pitch, double roll,
                             double sx, double sy, double sz, int ticks, boolean followBody) {
    public static final String FEATURE = "scene-placement-v1";

    public ScenePlacement {
        Objects.requireNonNull(instance);
        if (ticks < 1 || ticks > 72000 || followBody && target == null)
            throw new IllegalArgumentException("Scene attachment or lifetime");
        double bound = target == null ? 32000000 : 1024;
        check(x, bound); check(y, bound); check(z, bound);
        check(vx, 128); check(vy, 128); check(vz, 128);
        check(yaw, 1e7); check(pitch, 1e7); check(roll, 1e7);
        if (!(sx >= .001 && sx <= 128 && sy >= .001 && sy <= 128 && sz >= .001 && sz <= 128))
            throw new IllegalArgumentException("Scene size");
    }

    private static void check(double v, double limit) {
        if (!Double.isFinite(v) || Math.abs(v) > limit) throw new IllegalArgumentException("Scene transform");
    }

    public NbtCompound data() {
        var data = new NbtCompound().putString("instance", instance.toString()).putInt("scene-ticks", ticks)
            .putDouble("vx", vx).putDouble("vy", vy).putDouble("vz", vz)
            .putDouble("yaw", yaw).putDouble("pitch", pitch).putDouble("roll", roll)
            .putDouble("sx", sx).putDouble("sy", sy).putDouble("sz", sz).putBoolean("body", followBody);
        if (target != null) return data.putString("target", target.toString())
            .putDouble("dx", x).putDouble("dy", y).putDouble("dz", z);
        return data.putDouble("x", x).putDouble("y", y).putDouble("z", z);
    }

    public static ScenePlacement read(NbtCompound data) {
        var target = data.contains("target") ? UUID.fromString(data.getString("target", "")) : null;
        if (target != null ? data.contains("x") || data.contains("y") || data.contains("z")
                           : data.contains("dx") || data.contains("dy") || data.contains("dz"))
            throw new IllegalArgumentException("Scene anchor");
        var prefix = target == null ? "" : "d";
        return new ScenePlacement(UUID.fromString(data.getString("instance", "")), target,
            data.getDouble(prefix + "x", Double.NaN), data.getDouble(prefix + "y", Double.NaN),
            data.getDouble(prefix + "z", Double.NaN), data.getDouble("vx", 0), data.getDouble("vy", 0),
            data.getDouble("vz", 0), data.getDouble("yaw", 0), data.getDouble("pitch", 0),
            data.getDouble("roll", 0), data.getDouble("sx", 1), data.getDouble("sy", 1),
            data.getDouble("sz", 1), data.getInt("scene-ticks", 0), data.getBoolean("body", false));
    }
}
