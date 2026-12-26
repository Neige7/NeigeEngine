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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.world.BedrockEventLimits;

/** Both model formats share compiled tracks. Sampling never parses JSON or expressions. */
public record AnimationClip(float duration, boolean loop, @NonNull Map<String, Channels> bones,
                            @NonNull List<Cue> cues) {
    public record Cue(long micros, @NonNull String type, @NonNull String effect, @NonNull String locator,
                      boolean bindToActor) {
        public Cue(long micros, @NonNull String type, @NonNull String effect, @NonNull String locator) {
            this(micros, type, effect, locator, true);
        }
    }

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

    private static boolean readCues(@NonNull JsonObject data, @NonNull String type, float duration,
                                    @NonNull List<Cue> cues, int maximum) {
        val events = data.getAsJsonObject(type + "_effects");
        if (events == null) return true;
        for (val entry : events.entrySet()) {
            float time = Float.parseFloat(entry.getKey());
            if (!Float.isFinite(time) || time < 0 || time > duration || duration < 0.05f || duration > 3600) {
                throw new IllegalArgumentException("Invalid event time");
            }
            val value = entry.getValue();
            Iterable<JsonElement> rows = value.isJsonArray() ? value.getAsJsonArray() : List.of(value);
            for (val row : rows) {
                if (cues.size() >= maximum) return false;
                val event = row.getAsJsonObject();
                val id = event.get("effect").getAsString();
                if (id.isBlank()) throw new IllegalArgumentException("Invalid animation event");
                boolean bind = true;
                if ("particle".equals(type) && event.has("bind_to_actor")) {
                    val flag = event.get("bind_to_actor");
                    if (!flag.isJsonPrimitive() || !flag.getAsJsonPrimitive().isBoolean()) {
                        throw new IllegalArgumentException("Expected boolean bind_to_actor");
                    }
                    bind = flag.getAsBoolean();
                }
                cues.add(new Cue(Math.round(time * 1000000d), type, id,
                    event.has("locator") ? event.get("locator").getAsString() : "", bind));
            }
        }
        return true;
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
            if (!value.isJsonObject() || value.getAsJsonObject().size() == 0 || value.getAsJsonObject().size() > 32768)
                throw new IllegalArgumentException("Expected 1 to 32768 visibility keys");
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
                        Molang.Expression @Nullable [][] expressions, boolean quaternion, boolean global,
                        Key @Nullable [] incoming, Interpolation @Nullable [] modes, boolean defined) {
        public Track(float @NonNull [] times, @NonNull Vector3f[] values,
                     Molang.Expression @Nullable [][] expressions, boolean quaternion, boolean global,
                     Key @Nullable [] incoming, Interpolation @Nullable [] modes) {
            this(times, values, expressions, quaternion, global, incoming, modes, true);
        }

        public Track(float @NonNull [] times, @NonNull Vector3f[] values,
                     Molang.Expression @Nullable [][] expressions, boolean quaternion, boolean global) {
            this(times, values, expressions, quaternion, global, null, null);
        }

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

        private boolean split(int i) { return incoming != null && incoming[i] != null; }

        private void read(int i, boolean before, @NonNull Vector3f out, Molang.@Nullable Context context) {
            val key = before && split(i) ? incoming[i] : null;
            out.set(key == null ? values[i] : key.value);
            if (expressions == null) return;
            val axes = key == null ? expressions[i] : key.axes;
            if (axes == null) return;
            if (axes[0] != null) out.x = axes[0].eval(context);
            if (axes[1] != null) out.y = axes[1] == axes[0] ? out.x : axes[1].eval(context);
            if (axes[2] != null) out.z = axes[2] == axes[0] ? out.x : axes[2].eval(context);
        }

        public void sample(float time, @NonNull Vector3f output) {
            sample(time, output, null, null);
        }

        private static final float RAD = (float) (Math.PI / 180);
        private static final class Scratch {
            final Vector3f end = new Vector3f(), previous = new Vector3f(), next = new Vector3f();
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
            if (time < times[0]) { read(0, true, output, context); return; }
            if (time >= times[last]) { read(last, false, output, context); return; }
            int lo = 0, hi = last;
            while (hi - lo > 1) {
                int mid = (lo + hi) >>> 1;
                if (times[mid] <= time) lo = mid;
                else hi = mid;
            }
            float blend = (time - times[lo]) / (times[hi] - times[lo]);
            if (expressions != null) context.keyLerp = blend;
            if (expressions == null && !quaternion && modes == null) {
                values[lo].lerp(split(hi) ? incoming[hi].value : values[hi], blend, output);
                return;
            }
            read(lo, false, output, context);
            if (blend == 0 || modes != null && modes[lo] == Interpolation.STEP) return;
            if (expressions != null && !split(hi) && expressions[lo] != null && expressions[lo] == expressions[hi]) return;
            val scratch = TEMP.get();
            val end = scratch.end;
            read(hi, true, end, context);
            if (modes != null && (modes[lo] == Interpolation.CATMULLROM || modes[hi] == Interpolation.CATMULLROM)) {
                // Never sample the far side of a discontinuity for a tangent.
                val a = scratch.previous;
                val d = scratch.next;
                if (lo == 0 || split(lo) || modes[lo - 1] == Interpolation.STEP) a.set(output);
                else read(lo - 1, false, a, context);
                if (hi == last || split(hi) || modes[hi] == Interpolation.STEP) d.set(end);
                else read(hi + 1, true, d, context);
                output.set(cubic(a.x, output.x, end.x, d.x, blend), cubic(a.y, output.y, end.y, d.y, blend),
                    cubic(a.z, output.z, end.z, d.z, blend));
                return;
            }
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

    private static @NonNull Key point(@Nullable JsonElement element, float fallback) {
        if (element == null || element.isJsonPrimitive()) {
            return Key.read(element, null, null, fallback, new Vector3f(1), true);
        }
        val xyz = element.getAsJsonArray();
        if (xyz.size() != 3) throw new IllegalArgumentException("Expected XYZ");
        return Key.read(xyz.get(0), xyz.get(1), xyz.get(2), fallback, new Vector3f(1), false);
    }

    public static @NonNull Track track(@Nullable JsonElement element, float fallback) {
        if (element == null) {
            // Missing (or rejected) channels sample at rest but do not mask a lower-priority track.
            return new Track(new float[]{0}, new Vector3f[]{new Vector3f(fallback)}, null, false, false, null, null, false);
        }
        if (!element.isJsonObject()) {
            return Track.keys(new float[]{0}, List.of(point(element, fallback)), false, false);
        }
        val frames = new TreeMap<Float, JsonElement>();
        for (val entry : element.getAsJsonObject().entrySet()) {
            float time = Float.parseFloat(entry.getKey());
            if (!Float.isFinite(time) || time < 0 || frames.size() >= 32768 ||
                frames.put(time == 0 ? 0f : time, entry.getValue()) != null) {
                throw new IllegalArgumentException("Invalid keyframe time");
            }
        }
        if (frames.isEmpty()) throw new IllegalArgumentException("Empty track");
        val times = new float[frames.size()];
        val values = new Vector3f[times.length];
        Key[] incoming = null;
        Molang.Expression[][] dynamic = null;
        Interpolation[] modes = null;
        int i = 0;
        for (val entry : frames.entrySet()) {
            times[i] = entry.getKey();
            var value = entry.getValue();
            if (value.isJsonObject()) {
                val frame = value.getAsJsonObject();
                if (!frame.has("pre") && !frame.has("post")) throw new IllegalArgumentException("Missing pre/post");
                if (frame.has("pre") && frame.has("post")) {
                    if (incoming == null) incoming = new Key[times.length];
                    incoming[i] = point(frame.get("pre"), fallback);
                }
                val mode = switch (frame.has("lerp_mode") ? frame.get("lerp_mode").getAsString() : "linear") {
                    case "linear" -> Interpolation.LINEAR;
                    case "step" -> Interpolation.STEP;
                    case "catmullrom" -> Interpolation.CATMULLROM;
                    default -> throw new IllegalArgumentException("Unknown keyframe interpolation");
                };
                if (mode != Interpolation.LINEAR) {
                    if (modes == null) modes = new Interpolation[times.length];
                    modes[i] = mode;
                }
                value = frame.get(frame.has("post") ? "post" : "pre");
            }
            val post = point(value, fallback);
            values[i] = post.value;
            if (post.axes != null || incoming != null && incoming[i] != null && incoming[i].axes != null) {
                if (dynamic == null) dynamic = new Molang.Expression[times.length][];
                dynamic[i] = post.axes;
            }
            i++;
        }
        return new Track(times, values, dynamic, false, false, incoming, modes);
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
        return parse(data, warning, BedrockEventLimits.CLIENT.events());
    }

    static @NonNull AnimationClip parse(@NonNull JsonObject data, int maximum) {
        return parse(data, null, maximum);
    }

    private static @NonNull AnimationClip parse(@NonNull JsonObject data, @Nullable Consumer<String> warning, int maximum) {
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
            Visibility visible = null;
            try { visible = Visibility.read(node.get("visible")); }
            catch (RuntimeException error) {
                if (warning == null) throw error;
                warning.accept(name + ".visible");
            }
            channels.put(name, new Channels(channel(node, name, "rotation", 0, warning),
                channel(node, name, "position", 0, warning), channel(node, name, "scale", 1, warning), visible));
        }
        if (!data.has("animation_length")) {
            float last = 0;
            for (val tracks : channels.values()) {
                if (tracks.visible != null) last = Math.max(last, tracks.visible.times[tracks.visible.times.length - 1]);
                for (val track : List.of(tracks.rotation(), tracks.position(), tracks.scale())) {
                    last = Math.max(last, track.times[track.times.length - 1]);
                }
            }
            if (last > 0) duration = Math.min(last, 3600);
        }
        val cues = new ArrayList<Cue>();
        for (val kind : List.of("particle", "sound")) {
            int start = cues.size();
            try {
                if (readCues(data, kind, duration, cues, maximum)) continue;
            }
            catch (RuntimeException error) {
                if (warning == null) throw error;
                cues.subList(start, cues.size()).clear();
                warning.accept(kind + "_effects");
                continue;
            }
            val message = "Animation event limit=" + maximum;
            if (warning == null) throw new IllegalArgumentException(message);
            warning.accept(kind + "_effects (" + message + ")");
            cues.clear();
            break;
        }
        cues.sort(Comparator.comparingLong(Cue::micros));
        return new AnimationClip(duration, data.has("loop") && data.get("loop").getAsBoolean(),
            Map.copyOf(channels), List.copyOf(cues));
    }
}
