package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.particle.ParticleMath.Scalar;

import static pers.neige.engine.client.effect.AnimationClip.number;

/** Compile size and color channels once. Curve references take precedence over numeric expressions. */
final class ParticleAppearance {
    final @NonNull Scalar width, height;
    final @NonNull Sheet sheet;
    final @NonNull ParticleFacing facing;
    private final @NonNull Scalar[] rgba = new Scalar[4];
    private final @Nullable ParticleGradient gradient;
    final int curves;

    ParticleAppearance(@NonNull JsonObject effect, float life, float active) {
        val variables = new HashMap<String, Scalar>();
        val definitions = effect.getAsJsonObject("curves");
        if (definitions != null) {
            if (definitions.size() > 16) throw new IllegalArgumentException("Too many particle curves");
            for (val entry : definitions.entrySet()) {
                if (!entry.getKey().matches("variable\\.[a-zA-Z0-9_]{1,64}")) throw new IllegalArgumentException("Curve name");
                variables.put(entry.getKey(), curve(entry.getValue().getAsJsonObject(), life, active));
            }
        }
        curves = variables.size();
        val components = effect.getAsJsonObject("components");
        val billboard = components.getAsJsonObject("minecraft:particle_appearance_billboard");
        facing = new ParticleFacing(billboard);
        val size = billboard.getAsJsonArray("size");
        if (size.size() != 2) throw new IllegalArgumentException("Billboard size");
        width = scalar(size.get(0), variables);
        height = scalar(size.get(1), variables);
        sheet = Sheet.read(billboard.getAsJsonObject("uv"));
        val tint = components.getAsJsonObject("minecraft:particle_appearance_tinting");
        val color = tint == null ? null : tint.get("color");
        gradient = color != null && color.isJsonObject() ? new ParticleGradient(color.getAsJsonObject()) : null;
        if (color != null && gradient == null) {
            if (color.isJsonArray()) {
                val channels = color.getAsJsonArray();
                if (channels.size() != 4) throw new IllegalArgumentException("Expected RGBA");
                for (int i = 0; i < 4; i++) rgba[i] = scalar(channels.get(i), variables);
            } else {
                val channels = ParticleGradient.rgba(color);
                for (int i = 0; i < 4; i++) rgba[i] = ParticleMath.constant(channels[i]);
            }
        }
    }

    int color(float age, float emitterAge) {
        return color(age, emitterAge, 0, 0);
    }

    int color(float age, float emitterAge, float life, int seed) {
        if (gradient != null) return gradient.color(age, emitterAge, life, seed);
        if (rgba[0] == null) return -1;
        int color = 0;
        for (int i = 0; i < 4; i++) {
            int channel = Math.round(Math.clamp(rgba[i].at(age, emitterAge, life, seed), 0, 1) * 255);
            color |= channel << ((2 - i & 3) * 8);
        }
        return color;
    }

    private static @NonNull Scalar scalar(@NonNull JsonElement element, @NonNull Map<String, Scalar> variables) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            val curve = variables.get(element.getAsString());
            if (curve != null) return curve;
        }
        return ParticleMath.read(element);
    }

    private static @NonNull Scalar curve(@NonNull JsonObject node, float life, float active) {
        val input = node.get("input").getAsString().replace(" ", "");
        boolean particle = switch (input) {
            case "variable.particle_age", "variable.particle_age/variable.particle_lifetime" -> true;
            case "variable.emitter_age", "variable.emitter_age/variable.emitter_lifetime" -> false;
            default -> throw new IllegalArgumentException("Unsupported curve input");
        };
        float duration = particle ? life : active;
        val range = node.get("horizontal_range");
        boolean byLife = range != null && range.getAsString().equals(particle ? "variable.particle_lifetime" : "variable.emitter_lifetime");
        boolean normalized = input.contains("/");
        float rangeValue = range == null || byLife ? 1 : number(range);
        float divisor = (byLife ? duration : rangeValue) * (normalized ? duration : 1);
        if (!Float.isFinite(divisor) || divisor <= 0) throw new IllegalArgumentException("Invalid curve range");
        val values = node.getAsJsonArray("nodes");
        val type = node.has("type") ? node.get("type").getAsString() : "linear";
        if (values.size() > 64 || switch (type) {
            case "linear" -> values.size() < 2;
            case "catmull_rom" -> values.size() < 4;
            case "bezier" -> values.size() != 4;
            default -> true;
        }) throw new IllegalArgumentException("Invalid curve nodes or type");
        val points = new float[values.size()];
        for (int i = 0; i < points.length; i++) {
            points[i] = number(values.get(i));
            if (Math.abs(points[i]) > 1024) throw new IllegalArgumentException("Particle curve out of bounds");
        }
        return (age, emitter, lifetime, seed) -> {
            float length = particle && lifetime > 0 ? (byLife ? lifetime : rangeValue) * (normalized ? lifetime : 1) : divisor;
            if (length <= 0) return points[0];
            float t = Math.clamp((particle ? age : emitter) / length, 0, 1);
            if (type.equals("bezier")) {
                float s = 1 - t;
                return s*s*s*points[0] + 3*s*s*t*points[1] + 3*s*t*t*points[2] + t*t*t*points[3];
            }
            boolean linear = type.equals("linear");
            int segments = points.length - (linear ? 1 : 3);
            t *= segments;
            int i = Math.min((int) t, segments - 1);
            t -= i;
            float a = points[i], b = points[i + 1];
            if (linear) return a + (b - a) * t;
            float c = points[i + 2], d = points[i + 3];
            return b + 0.5f * t * (c - a + t * (2*a - 5*b + 4*c - d + t * (3*b - a - 3*c + d)));
        };
    }

    record Sheet(float u, float v, float width, float height, float du, float dv, int count, float fps,
                 boolean stretch, boolean loop, @Nullable Scalar startU, @Nullable Scalar startV) {
        static final @NonNull Sheet FULL = new Sheet(0, 0, 1, 1, 0, 0, 1, 0, false, false, null, null);

        private static @Nullable Scalar origin(@NonNull JsonElement element, float size) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) return null;
            val value = ParticleMath.read(element);
            return (a, e, l, i) -> value.at(a, e, l, i) / size;
        }

        float u(int frame, float age, float elapsed, float life, int seed) {
            if (startU == null) return u + du * frame;
            return Math.clamp(startU.at(age, elapsed, life, seed) + du * frame, 0, Math.max(0, 1 - width));
        }

        float v(int frame, float age, float elapsed, float life, int seed) {
            if (startV == null) return v + dv * frame;
            return Math.clamp(startV.at(age, elapsed, life, seed) + dv * frame, 0, Math.max(0, 1 - height));
        }

        static @NonNull Sheet read(@Nullable JsonObject uv) {
            if (uv == null) return FULL;
            float w = number(uv.get("texture_width")), h = number(uv.get("texture_height"));
            val flip = uv.getAsJsonObject("flipbook");
            val base = flip == null ? uv.getAsJsonArray("uv") : flip.getAsJsonArray("base_UV");
            val size = flip == null ? uv.getAsJsonArray("uv_size") : flip.getAsJsonArray("size_UV");
            val step = flip == null ? null : flip.getAsJsonArray("step_UV");
            float frames = flip == null ? 1 : number(flip.get("max_frame"));
            float fps = flip == null || !flip.has("frames_per_second") ? 1 : number(flip.get("frames_per_second"));
            if (base.size() != 2 || size.size() != 2 || flip != null && (step == null || step.size() != 2)
                || w < 1 || h < 1 || w > 8192 || h > 8192 || frames < 1 || frames > 256 || frames != (int) frames
                || fps <= 0 || fps > 120) throw new IllegalArgumentException("Invalid particle sheet");
            val u = origin(base.get(0), w);
            val v = origin(base.get(1), h);
            val result = new Sheet(u == null ? number(base.get(0)) / w : 0, v == null ? number(base.get(1)) / h : 0,
                number(size.get(0)) / w, number(size.get(1)) / h,
                step == null ? 0 : number(step.get(0)) / w, step == null ? 0 : number(step.get(1)) / h,
                (int) frames, fps, flip != null && flip.has("stretch_to_lifetime") && flip.get("stretch_to_lifetime").getAsBoolean(),
                flip != null && flip.has("loop") && flip.get("loop").getAsBoolean(), u, v);
            if (!fits(result.u, result.du * (frames - 1), result.width, u != null)
                || !fits(result.v, result.dv * (frames - 1), result.height, v != null)) {
                throw new IllegalArgumentException("Particle frame outside texture");
            }
            return result;
        }

        private static boolean fits(float origin, float travel, float size, boolean dynamic) {
            if (size <= 0 || Math.abs(travel) + size > 1.00001f) return false;
            return dynamic || Math.min(origin, origin + travel) >= 0 && Math.max(origin, origin + travel) + size <= 1.00001f;
        }

        int frame(float age, float life) {
            int n = (int) (stretch ? age / life * count : age * fps);
            return loop && !stretch ? n % count : Math.min(n, count - 1);
        }
    }
}
