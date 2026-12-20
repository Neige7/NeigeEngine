package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import pers.neige.engine.common.nbt.NbtCompound;

/** Constant radial propagation, then a ballistic arc returning each block to the ground. */
record WaveProfile(int radius, float height, int travel, int lift, float tilt) {
    WaveProfile(@NonNull NbtCompound data) {
        this(Math.clamp(data.getInt("radius", 4), 1, 8),
            (float) Math.clamp(data.getDouble("height", 0.8), 0.01, 8),
            Math.clamp(data.getInt("travel-ticks", 14), 1, 1200),
            Math.clamp(data.getInt("lift-ticks", 12), 2, 1200),
            (float) Math.toRadians(Math.clamp(data.getDouble("tilt-degrees", 12), -60, 60)));
    }

    float arc(double distance, float age) {
        double phase = (age - distance * travel / radius) / lift;
        return phase <= 0 || phase >= 1 ? 0 : (float) (4 * phase * (1 - phase));
    }
}
