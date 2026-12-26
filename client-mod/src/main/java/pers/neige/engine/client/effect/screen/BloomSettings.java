package pers.neige.engine.client.effect.screen;

import java.util.Locale;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/** Two shared blur widths. Change the distribution of each light, never allocate a chain per model. */
public record BloomSettings(float near, float far) {
    float total() { return near + far; }

    float farShare(@NonNull Quality quality) {
        return quality == Quality.LOW || total() == 0 ? 0 : far / total();
    }

    enum Quality {
        OFF, LOW, MEDIUM, HIGH;

        static @NonNull Quality read(@NonNull String name) {
            try {
                return valueOf(name.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException invalid) {
                return OFF;
            }
        }
    }

    public static @Nullable BloomSettings read(@NonNull NbtCompound model) {
        if (!model.contains("bloom")) return null;
        val options = model.getCompound("bloom");
        if (options == null) throw new IllegalArgumentException("expected bloom section");
        if (!options.getBoolean("enabled", false)) return null;
        float intensity = value(options, "intensity", 1.3f, 0, 4);
        float radius = value(options, "radius", 1, .25f, 4);
        float near = value(options, "near-strength", .68f, 0, 2);
        float far = value(options, "far-strength", .52f, 0, 2);
        if (intensity == 0 || near + far == 0) return null;
        // Keep combined energy constant as radius shifts the weights towards the wider kernel.
        double gain = intensity * (double) (near + far) / (near + (double) far * radius);
        val result = new BloomSettings((float) (gain * near), (float) (gain * far * radius));
        return result.total() == 0 ? null : result;
    }

    private static float value(@NonNull NbtCompound options, @NonNull String key, float fallback, float min, float max) {
        if (!options.contains(key)) return fallback;
        double value = options.getDouble(key, Double.NaN);
        if (!(value >= min && value <= max)) throw new IllegalArgumentException("bloom." + key);
        return (float) value;
    }
}
