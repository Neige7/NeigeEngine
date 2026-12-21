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
import org.joml.Vector3f;
import pers.neige.engine.client.effect.world.BedrockEventLimits;

/** Numeric Bedrock channels, compiled once. Sampling never parses JSON or expressions. */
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

    private static void readCues(@NonNull JsonObject data, @NonNull String type, float duration,
                                 @NonNull List<Cue> cues, int maximum) {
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
                if (id.isBlank()) throw new IllegalArgumentException("Invalid animation event");
                if (cues.size() >= maximum) throw new IllegalArgumentException("Animation event limit=" + maximum);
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
    }
    public record Channels(@NonNull Track rotation, @NonNull Track position, @NonNull Track scale) {}

    public record Track(float @NonNull [] times, @NonNull Vector3f[] values) {
        public void sample(float time, @NonNull Vector3f output) {
            int last = times.length - 1;
            if (last == 0 || time <= times[0]) { output.set(values[0]); return; }
            if (time >= times[last]) { output.set(values[last]); return; }
            int lo = 0, hi = last;
            while (hi - lo > 1) {
                int mid = (lo + hi) >>> 1;
                if (times[mid] <= time) lo = mid;
                else hi = mid;
            }
            float blend = (time - times[lo]) / (times[hi] - times[lo]);
            values[lo].lerp(values[hi], blend, output);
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

    public static @NonNull Track track(@Nullable JsonElement element, float fallback) {
        if (element == null || !element.isJsonObject()) {
            return new Track(new float[]{0}, new Vector3f[]{vector(element, fallback)});
        }
        val frames = new TreeMap<Float, Vector3f>();
        for (val entry : element.getAsJsonObject().entrySet()) {
            float time = Float.parseFloat(entry.getKey());
            if (!Float.isFinite(time) || time < 0 || frames.put(time, vector(entry.getValue(), fallback)) != null) {
                throw new IllegalArgumentException("Invalid keyframe time");
            }
        }
        if (frames.isEmpty()) throw new IllegalArgumentException("Empty track");
        val times = new float[frames.size()];
        int i = 0;
        for (float time : frames.keySet()) times[i++] = time;
        return new Track(times, frames.values().toArray(Vector3f[]::new));
    }

    public static @NonNull AnimationClip parse(@NonNull JsonObject data) {
        return parse(data, BedrockEventLimits.CLIENT.events());
    }

    static @NonNull AnimationClip parse(@NonNull JsonObject data, int maximum) {
        float duration = number(data.get("animation_length"));
        if (duration <= 0) throw new IllegalArgumentException("Invalid animation length");
        val channels = new HashMap<String, Channels>();
        val bones = data.has("bones") ? data.getAsJsonObject("bones") : new JsonObject();
        for (val entry : bones.entrySet()) {
            val node = entry.getValue().getAsJsonObject();
            channels.put(entry.getKey(), new Channels(track(node.get("rotation"), 0),
                track(node.get("position"), 0), track(node.get("scale"), 1)));
        }
        val cues = new ArrayList<Cue>();
        readCues(data, "particle", duration, cues, maximum);
        readCues(data, "sound", duration, cues, maximum);
        cues.sort(Comparator.comparingLong(Cue::micros));
        return new AnimationClip(duration, data.has("loop") && data.get("loop").getAsBoolean(),
            Map.copyOf(channels), List.copyOf(cues));
    }
}
