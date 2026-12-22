package pers.neige.engine.client.effect;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Both model formats share compiled tracks. Sampling never parses JSON or expressions. */
public record AnimationClip(float duration, boolean loop, @NonNull Map<String, Channels> bones,
                            @NonNull List<Cue> cues) {
    public record Cue(long micros, @NonNull String type, @NonNull String effect, @NonNull String locator) {}

    public AnimationClip(float duration, boolean loop, @NonNull Map<String, Channels> bones) {
        this(duration, loop, bones, List.of());
    }

    // Events advance on game ticks, independently of how often a frame is drawn.
    public void events(int previousTick, int tick, @NonNull Consumer<Cue> fire) {
        eventsBetween(previousTick * 50000L, tick * 50000L, fire);
    }

    public void eventsBetween(long previous, long end, @NonNull Consumer<Cue> fire) {
        if (cues.isEmpty() || previous >= end) return;
        long length = Math.round(duration * 1000000d);
        long start = loop ? Math.max(0, previous / length) * length : 0;
        for (; start <= end; start += length) {
            for (val cue : cues) {
                long at = start + cue.micros;
                if (at > end) break;
                if (at > previous) fire.accept(cue);
            }
            if (!loop) break;
        }
    }

    private static void readCues(@NonNull JsonObject data, @NonNull String type, float duration,
                                 @NonNull List<Cue> cues) {
        val events = data.getAsJsonObject(type + "_effects");
        if (events == null) return;
        for (val entry : events.entrySet()) {
            float time = Float.parseFloat(entry.getKey());
            if (!Float.isFinite(time) || time < 0 || time > duration || duration < 0.05f || duration > 3600) {
                throw new IllegalArgumentException("Invalid event time");
            }
            val value = entry.getValue();
            Iterable<JsonElement> rows = value.isJsonArray() ? value.getAsJsonArray() : List.of(value);
            for (val row : rows) {
                val event = row.getAsJsonObject();
                val id = event.get("effect").getAsString();
                if (id.isBlank() || cues.size() >= 128) throw new IllegalArgumentException("Invalid animation event");
                cues.add(new Cue(Math.round(time * 1000000d), type, id,
                    event.has("locator") ? event.get("locator").getAsString() : ""));
            }
        }
    }
    public record Channels(@NonNull Track rotation, @NonNull Track position, @NonNull Track scale) {}

    public record Key(@NonNull Vector3f value, Molang.Expression @Nullable [] axes) {
        public static @NonNull Key read(@Nullable JsonElement x, @Nullable JsonElement y, @Nullable JsonElement z,
                                        float fallback, @NonNull Vector3f sign, boolean uniform) {
            val value = new Vector3f(fallback);
            Molang.Expression[] axes = null;
            for (int i = 0; i < (uniform ? 1 : 3); i++) {
                val element = i == 0 ? x : i == 1 ? y : z;
                if (element == null) continue;
                if (!element.isJsonPrimitive()) throw new IllegalArgumentException("expected number or MoLang");
                if (element.getAsJsonPrimitive().isNumber()) {
                    value.setComponent(i, number(element));
                    continue;
                }
                val text = element.getAsString();
                try {
                    float f = Float.parseFloat(text);
                    if (!Float.isFinite(f)) throw new IllegalArgumentException("non-finite key");
                    value.setComponent(i, f);
                } catch (NumberFormatException ignored) {
                    if (axes == null) axes = new Molang.Expression[3];
                    axes[i] = Molang.compile(text, sign.get(i) < 0);
                }
            }
            if (uniform) {
                value.set(value.x);
                if (axes != null) axes[1] = axes[2] = axes[0];
            }
            return new Key(value.mul(sign), axes);
        }
    }

    public record Track(float @NonNull [] times, @NonNull Vector3f[] values,
                        Molang.Expression @Nullable [][] expressions, boolean quaternion, boolean global) {
        public Track(float @NonNull [] times, @NonNull Vector3f[] values) {
            this(times, values, null, false, false);
        }

        public static @NonNull Track keys(float @NonNull [] times, @NonNull List<Key> keys,
                                          boolean quaternion, boolean global) {
            val values = new Vector3f[keys.size()];
            Molang.Expression[][] dynamic = null;
            for (int i = 0; i < values.length; i++) {
                val key = keys.get(i);
                values[i] = key.value;
                if (key.axes == null) continue;
                if (dynamic == null) dynamic = new Molang.Expression[values.length][];
                dynamic[i] = key.axes;
            }
            return new Track(times, values, dynamic, quaternion, global);
        }

        private void read(int i, @NonNull Vector3f out, @Nullable Molang.Context context) {
            out.set(values[i]);
            if (expressions == null || expressions[i] == null) return;
            val axes = expressions[i];
            if (axes[0] != null) out.x = axes[0].eval(context);
            if (axes[1] != null) out.y = axes[1] == axes[0] ? out.x : axes[1].eval(context);
            if (axes[2] != null) out.z = axes[2] == axes[0] ? out.x : axes[2].eval(context);
        }

        public void sample(float time, @NonNull Vector3f output) {
            sample(time, output, null, null);
        }

        private static final float RAD = (float) (Math.PI / 180);
        private static final class Scratch {
            final Vector3f end = new Vector3f();
            final Quaternionf a = new Quaternionf(), b = new Quaternionf();
        }
        private static final ThreadLocal<Scratch> TEMP = ThreadLocal.withInitial(Scratch::new);

        public void sample(float time, @NonNull Vector3f output, @Nullable Molang.Context context,
                           @Nullable Vector3f rest) {
            if (expressions != null) {
                if (context == null) context = new Molang.Context(Molang.Query.clock(time), new Molang.Variables());
                context.time = time;
                context.keyLerp = 0;
            }
            int last = times.length - 1;
            if (last == 0 || time <= times[0]) { read(0, output, context); return; }
            if (time >= times[last]) { read(last, output, context); return; }
            int lo = 0, hi = last;
            while (hi - lo > 1) {
                int mid = (lo + hi) >>> 1;
                if (times[mid] <= time) lo = mid;
                else hi = mid;
            }
            float blend = (time - times[lo]) / (times[hi] - times[lo]);
            if (expressions != null) context.keyLerp = blend;
            if (expressions == null && !quaternion) {
                values[lo].lerp(values[hi], blend, output);
                return;
            }
            read(lo, output, context);
            if (blend == 0 || expressions != null && expressions[lo] != null && expressions[lo] == expressions[hi]) return;
            val scratch = TEMP.get();
            val end = scratch.end;
            read(hi, end, context);
            if (!quaternion) {
                output.lerp(end, blend);
                return;
            }
            if (rest != null) { output.add(rest); end.add(rest); }
            val a = scratch.a.rotationZYX(output.z * RAD, output.y * RAD, output.x * RAD);
            val b = scratch.b.rotationZYX(end.z * RAD, end.y * RAD, end.x * RAD);
            a.slerp(b, blend).getEulerAnglesZYX(output).div(RAD);
            if (rest != null) output.sub(rest);
        }
    }

    public float time(float seconds) {
        return loop ? seconds % duration : Math.min(duration, seconds);
    }

    public static float number(@NonNull JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected numeric Bedrock data");
        }
        float value = element.getAsFloat();
        if (!Float.isFinite(value)) throw new IllegalArgumentException("Non-finite value");
        return value;
    }

    public static @NonNull Vector3f vector(@Nullable JsonElement element, float fallback) {
        if (element == null) return new Vector3f(fallback);
        if (element.isJsonPrimitive()) return new Vector3f(number(element));
        val array = element.getAsJsonArray();
        if (array.size() != 3) throw new IllegalArgumentException("Expected XYZ");
        return new Vector3f(number(array.get(0)), number(array.get(1)), number(array.get(2)));
    }

    private static @NonNull Key point(@Nullable JsonElement element, float fallback) {
        if (element == null || element.isJsonPrimitive()) {
            return Key.read(element, null, null, fallback, new Vector3f(1), true);
        }
        val xyz = element.getAsJsonArray();
        if (xyz.size() != 3) throw new IllegalArgumentException("Expected XYZ");
        return Key.read(xyz.get(0), xyz.get(1), xyz.get(2), fallback, new Vector3f(1), false);
    }

    public static @NonNull Track track(@Nullable JsonElement element, float fallback) {
        if (element == null || !element.isJsonObject()) {
            return Track.keys(new float[]{0}, List.of(point(element, fallback)), false, false);
        }
        val frames = new TreeMap<Float, Key>();
        for (val entry : element.getAsJsonObject().entrySet()) {
            float time = Float.parseFloat(entry.getKey());
            val value = entry.getValue();
            val pair = value.isJsonObject() ? value.getAsJsonObject() : null;
            if (!Float.isFinite(time) || time < 0 || frames.size() >= 32768 || frames.containsKey(time)) {
                throw new IllegalArgumentException("Invalid keyframe time");
            }
            if (pair == null) frames.put(time, point(value, fallback));
            else {
                if (!pair.has("pre") && !pair.has("post")) throw new IllegalArgumentException("Missing pre/post");
                frames.put(time, point(pair.has("pre") ? pair.get("pre") : pair.get("post"), fallback));
                if (pair.has("pre") && pair.has("post") &&
                    frames.put(Math.nextUp(time), point(pair.get("post"), fallback)) != null) {
                    throw new IllegalArgumentException("Overlapping keyframes");
                }
            }
        }
        if (frames.isEmpty()) throw new IllegalArgumentException("Empty track");
        val times = new float[frames.size()];
        int i = 0;
        for (float time : frames.keySet()) times[i++] = time;
        return Track.keys(times, new ArrayList<>(frames.values()), false, false);
    }

    public static @NonNull AnimationClip parse(@NonNull JsonObject data) {
        return parse(data, null);
    }

    private static @NonNull Track channel(@NonNull JsonObject node, @NonNull String bone, @NonNull String field,
                                         float fallback, @Nullable Consumer<String> warning) {
        try {
            return track(node.get(field), fallback);
        } catch (RuntimeException error) {
            if (warning == null) throw error;
            warning.accept(bone + "." + field + " (invalid key or unsupported MoLang)");
            return track(null, fallback);
        }
    }

    public static @NonNull AnimationClip parse(@NonNull JsonObject data, @Nullable Consumer<String> warning) {
        float duration = data.has("animation_length") ? number(data.get("animation_length")) : 3600;
        if (duration < .000001f || duration > 3600) throw new IllegalArgumentException("Invalid animation length");
        val channels = new HashMap<String, Channels>();
        val bones = data.has("bones") ? data.getAsJsonObject("bones") : new JsonObject();
        if (bones.size() > 1024) throw new IllegalArgumentException("excessive animated bones");
        for (val entry : bones.entrySet()) {
            if (warning != null && !entry.getValue().isJsonObject()) {
                warning.accept(entry.getKey() + " (invalid bone channels)");
                continue;
            }
            val node = entry.getValue().getAsJsonObject();
            val name = entry.getKey();
            channels.put(name, new Channels(channel(node, name, "rotation", 0, warning),
                channel(node, name, "position", 0, warning), channel(node, name, "scale", 1, warning)));
        }
        if (!data.has("animation_length")) {
            float last = 0;
            for (val tracks : channels.values()) {
                for (val track : List.of(tracks.rotation(), tracks.position(), tracks.scale())) {
                    last = Math.max(last, track.times[track.times.length - 1]);
                }
            }
            if (last > 0) duration = Math.min(last, 3600);
        }
        val cues = new ArrayList<Cue>();
        for (val kind : List.of("particle", "sound")) {
            try { readCues(data, kind, duration, cues); }
            catch (RuntimeException error) {
                if (warning == null) throw error;
                warning.accept(kind + "_effects");
            }
        }
        cues.sort(Comparator.comparingLong(Cue::micros));
        return new AnimationClip(duration, data.has("loop") && data.get("loop").getAsBoolean(),
            Map.copyOf(channels), List.copyOf(cues));
    }
}
