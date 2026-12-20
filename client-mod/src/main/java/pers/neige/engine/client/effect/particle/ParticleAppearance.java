package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

import static pers.neige.engine.client.effect.AnimationClip.number;

/** Only literal curve names and the two age inputs are accepted. No script evaluation. */
final class ParticleAppearance {
    interface Scalar {
        float at(float age, float emitterAge);
    }

    final @NonNull Scalar width, height;
    final @NonNull Sheet sheet;
    private final @NonNull Scalar[] rgba = new Scalar[4];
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
        val size = billboard.getAsJsonArray("size");
        if (size.size() != 2) throw new IllegalArgumentException("Billboard size");
        width = scalar(size.get(0), variables);
        height = scalar(size.get(1), variables);
        sheet = Sheet.read(billboard.getAsJsonObject("uv"));
        val tint = components.getAsJsonObject("minecraft:particle_appearance_tinting");
        if (tint != null) {
            val channels = tint.getAsJsonArray("color");
            if (channels.size() != 4) throw new IllegalArgumentException("Expected RGBA");
            for (int i = 0; i < 4; i++) rgba[i] = scalar(channels.get(i), variables);
        }
    }

    int color(float age, float emitterAge) {
        if (rgba[0] == null) return -1;
        int color = 0;
        for (int i = 0; i < 4; i++) {
            int channel = Math.round(Math.clamp(rgba[i].at(age, emitterAge), 0, 1) * 255);
            color |= channel << ((2 - i & 3) * 8);
        }
        return color;
    }

    private static @NonNull Scalar scalar(@NonNull JsonElement element, @NonNull Map<String, Scalar> variables) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            val curve = variables.get(element.getAsString());
            if (curve == null) throw new IllegalArgumentException("Unsupported particle expression");
            return curve;
        }
        float value = number(element);
        return (age, emitter) -> value;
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
        float divisor = range == null ? 1 : range.getAsString().equals(particle ? "variable.particle_lifetime" : "variable.emitter_lifetime")
            ? duration : number(range);
        if (input.contains("/")) divisor *= duration;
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
        float length = divisor;
        return (age, emitter) -> {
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
                 boolean stretch, boolean loop) {
        static final @NonNull Sheet FULL = new Sheet(0, 0, 1, 1, 0, 0, 1, 0, false, false);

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
            val result = new Sheet(number(base.get(0)) / w, number(base.get(1)) / h,
                number(size.get(0)) / w, number(size.get(1)) / h,
                step == null ? 0 : number(step.get(0)) / w, step == null ? 0 : number(step.get(1)) / h,
                (int) frames, fps, flip != null && flip.has("stretch_to_lifetime") && flip.get("stretch_to_lifetime").getAsBoolean(),
                flip != null && flip.has("loop") && flip.get("loop").getAsBoolean());
            float lastU = result.u + result.du * (frames - 1), lastV = result.v + result.dv * (frames - 1);
            if (result.width <= 0 || result.height <= 0 || Math.min(result.u, lastU) < 0 || Math.min(result.v, lastV) < 0
                || Math.max(result.u, lastU) + result.width > 1.00001f || Math.max(result.v, lastV) + result.height > 1.00001f) {
                throw new IllegalArgumentException("Particle frame outside texture");
            }
            return result;
        }

        int frame(float age, float life) {
            int n = (int) (stretch ? age / life * count : age * fps);
            return loop && !stretch ? n % count : Math.min(n, count - 1);
        }
    }
}
