package pers.neige.engine.client.effect;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** Numeric Bedrock channels, compiled once. Sampling never parses JSON or expressions. */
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
    public record Channels(@NonNull Track rotation, @NonNull Track position, @NonNull Track scale,
                           @Nullable Visibility visible) {
        public Channels(@NonNull Track rotation, @NonNull Track position, @NonNull Track scale) {
            this(rotation, position, scale, null);
        }
    }

    /** Optional mesh visibility. A hidden mesh may still have an active locator for a particle or sound. */
    public record Visibility(float @NonNull [] times, boolean @NonNull [] states) {
        public boolean at(float time) {
            int index = Arrays.binarySearch(times, time);
            if (index < 0) index = -index - 2;
            return index < 0 || states[index];
        }

        static @Nullable Visibility read(@Nullable JsonElement value) {
            if (value == null) return null;
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
                return new Visibility(new float[]{0}, new boolean[]{value.getAsBoolean()});
            }
            if (!value.isJsonObject() || value.getAsJsonObject().isEmpty()) throw new IllegalArgumentException("Expected visibility keys");
            val points = new TreeMap<Float, Boolean>();
            for (val entry : value.getAsJsonObject().entrySet()) {
                float time = Float.parseFloat(entry.getKey());
                val flag = entry.getValue();
                if (!Float.isFinite(time) || time < 0 || !flag.isJsonPrimitive() || !flag.getAsJsonPrimitive().isBoolean()
                    || points.put(time == 0 ? 0f : time, flag.getAsBoolean()) != null) {
                    throw new IllegalArgumentException("Invalid visibility key");
                }
            }
            val times = new float[points.size()];
            val states = new boolean[points.size()];
            int i = 0;
            for (val point : points.entrySet()) {
                times[i] = point.getKey();
                states[i++] = point.getValue();
            }
            return new Visibility(times, states);
        }
    }

    public boolean visible(@NonNull String name, float time) {
        val channels = bones.get(name);
        return channels == null || channels.visible == null || channels.visible.at(time);
    }

    public enum Interpolation { LINEAR, STEP, CATMULLROM }

    // A plain numeric track needs neither a second vector array nor interpolation metadata.
    public record Track(float @NonNull [] times, @NonNull Vector3f[] values,
                        @Nullable Vector3f[] incoming, @Nullable Interpolation[] modes) {
        public Track(float @NonNull [] times, @NonNull Vector3f[] values) {
            this(times, values, null, null);
        }

        private boolean split(int index) {
            return incoming != null && incoming[index] != null;
        }

        private @NonNull Vector3f before(int index) {
            return split(index) ? incoming[index] : values[index];
        }

        public void sample(float time, @NonNull Vector3f output) {
            int last = times.length - 1;
            if (time < times[0]) { output.set(before(0)); return; }
            if (time >= times[last]) { output.set(values[last]); return; }
            int lo = 0, hi = last;
            while (hi - lo > 1) {
                int mid = (lo + hi) >>> 1;
                if (times[mid] <= time) lo = mid;
                else hi = mid;
            }
            val start = values[lo];
            if (time == times[lo] || modes != null && modes[lo] == Interpolation.STEP) {
                output.set(start);
                return;
            }
            float blend = (time - times[lo]) / (times[hi] - times[lo]);
            val end = before(hi);
            if (modes != null && (modes[lo] == Interpolation.CATMULLROM || modes[hi] == Interpolation.CATMULLROM)) {
                // Do not use a tangent across a jump or extrapolate beyond either endpoint.
                val a = lo == 0 || split(lo) ? start : values[lo - 1];
                val d = hi == last || split(hi) ? end : before(hi + 1);
                output.set(cubic(a.x, start.x, end.x, d.x, blend),
                    cubic(a.y, start.y, end.y, d.y, blend), cubic(a.z, start.z, end.z, d.z, blend));
            } else start.lerp(end, blend, output);
        }

        private static float cubic(double a, double b, double c, double d, double t) {
            return (float) (b + 0.5 * t * (c - a + t * (2*a - 5*b + 4*c - d + t * (3*b - a - 3*c + d))));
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

    private record Key(@NonNull Vector3f post, @Nullable Vector3f pre, @NonNull Interpolation mode) {
        static @NonNull Key read(@NonNull JsonElement value, float fallback) {
            if (!value.isJsonObject()) return new Key(vector(value, fallback), null, Interpolation.LINEAR);
            val frame = value.getAsJsonObject();
            if (!frame.has("pre") && !frame.has("post")) throw new IllegalArgumentException("Missing keyframe value");
            val mode = switch (frame.has("lerp_mode") ? frame.get("lerp_mode").getAsString() : "linear") {
                case "linear" -> Interpolation.LINEAR;
                case "step" -> Interpolation.STEP;
                case "catmullrom" -> Interpolation.CATMULLROM;
                default -> throw new IllegalArgumentException("Unknown keyframe interpolation");
            };
            val post = vector(frame.get(frame.has("post") ? "post" : "pre"), fallback);
            val pre = frame.has("pre") && frame.has("post") ? vector(frame.get("pre"), fallback) : null;
            return new Key(post, pre, mode);
        }
    }

    public static @NonNull Track track(@Nullable JsonElement element, float fallback) {
        if (element == null || !element.isJsonObject()) {
            return new Track(new float[]{0}, new Vector3f[]{vector(element, fallback)});
        }
        val frames = new TreeMap<Float, Key>();
        for (val entry : element.getAsJsonObject().entrySet()) {
            float time = Float.parseFloat(entry.getKey());
            if (!Float.isFinite(time) || time < 0 || frames.put(time == 0 ? 0f : time, Key.read(entry.getValue(), fallback)) != null) {
                throw new IllegalArgumentException("Invalid keyframe time");
            }
        }
        if (frames.isEmpty()) throw new IllegalArgumentException("Empty track");
        val times = new float[frames.size()];
        val values = new Vector3f[times.length];
        Vector3f[] incoming = null;
        Interpolation[] modes = null;
        int i = 0;
        for (val entry : frames.entrySet()) {
            val key = entry.getValue();
            times[i] = entry.getKey();
            values[i] = key.post();
            if (key.pre() != null) {
                if (incoming == null) incoming = new Vector3f[times.length];
                incoming[i] = key.pre();
            }
            if (key.mode() != Interpolation.LINEAR) {
                if (modes == null) modes = new Interpolation[times.length];
                modes[i] = key.mode();
            }
            i++;
        }
        return new Track(times, values, incoming, modes);
    }

    public static @NonNull AnimationClip parse(@NonNull JsonObject data) {
        float duration = number(data.get("animation_length"));
        if (duration <= 0) throw new IllegalArgumentException("Invalid animation length");
        val channels = new HashMap<String, Channels>();
        val bones = data.has("bones") ? data.getAsJsonObject("bones") : new JsonObject();
        for (val entry : bones.entrySet()) {
            val node = entry.getValue().getAsJsonObject();
            channels.put(entry.getKey(), new Channels(track(node.get("rotation"), 0),
                track(node.get("position"), 0), track(node.get("scale"), 1), Visibility.read(node.get("visible"))));
        }
        val cues = new ArrayList<Cue>();
        readCues(data, "particle", duration, cues);
        readCues(data, "sound", duration, cues);
        cues.sort(Comparator.comparingLong(Cue::micros));
        return new AnimationClip(duration, data.has("loop") && data.get("loop").getAsBoolean(),
            Map.copyOf(channels), List.copyOf(cues));
    }
}
