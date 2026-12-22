package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Arrays;
import java.util.TreeMap;
import lombok.NonNull;
import lombok.val;
import static pers.neige.engine.client.effect.AnimationClip.number;

/** Sorted color stops. Keep components as floats until the final vertex color is packed. */
final class ParticleGradient {
    private final ParticleMath.Scalar progress;
    private final float[] times;
    private final float[][] colors;

    ParticleGradient(@NonNull JsonObject color) {
        val stops = color.getAsJsonObject("gradient");
        if (stops == null || stops.size() == 0 || stops.size() > 64 || !color.has("interpolant")) {
            throw new IllegalArgumentException("Invalid particle gradient");
        }
        progress = ParticleMath.read(color.get("interpolant"));
        val sorted = new TreeMap<Float, float[]>();
        for (val stop : stops.entrySet()) {
            float at = Float.parseFloat(stop.getKey());
            if (!Float.isFinite(at) || at < 0 || at > 1 || sorted.put(at == 0 ? 0f : at, rgba(stop.getValue())) != null) {
                throw new IllegalArgumentException("Invalid particle color stop");
            }
        }
        times = new float[sorted.size()];
        colors = sorted.values().toArray(float[][]::new);
        int i = 0;
        for (float at : sorted.keySet()) times[i++] = at;
    }

    static float @NonNull [] rgba(@NonNull JsonElement element) {
        if (element.isJsonArray() && element.getAsJsonArray().size() == 4) {
            val values = element.getAsJsonArray();
            return new float[]{number(values.get(0)), number(values.get(1)), number(values.get(2)), number(values.get(3))};
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            val hex = element.getAsString();
            if (hex.matches("#(?:[A-Fa-f0-9]{6}|[A-Fa-f0-9]{8})")) {
                int value = Integer.parseUnsignedInt(hex.substring(1), 16);
                return new float[]{(value >> 16 & 255) / 255f, (value >> 8 & 255) / 255f, (value & 255) / 255f,
                    hex.length() == 7 ? 1 : (value >>> 24) / 255f};
            }
        }
        throw new IllegalArgumentException("Expected RGBA or hexadecimal particle color");
    }

    int color(float age, float elapsed, float life, int seed) {
        float at = progress.at(age, elapsed, life, seed);
        int index = Arrays.binarySearch(times, at);
        int hi = index < 0 ? -index - 1 : index;
        int lo = Math.max(0, hi - 1);
        hi = Math.min(times.length - 1, hi);
        float t = lo == hi ? 0 : (at - times[lo]) / (times[hi] - times[lo]);
        int result = 0;
        for (int i = 0; i < 4; i++) {
            float value = colors[lo][i] * (1 - t) + colors[hi][i] * t;
            result |= Math.round(Math.clamp(value, 0, 1) * 255) << ((2 - i & 3) * 8);
        }
        return result;
    }
}
