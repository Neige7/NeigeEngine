package pers.neige.engine.client.effect.world.blockbench;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.AnimationClip.Channels;
import pers.neige.engine.client.effect.AnimationClip.Cue;
import pers.neige.engine.client.effect.AnimationClip.Track;

import static pers.neige.engine.client.effect.world.blockbench.BlockbenchProject.array;
import static pers.neige.engine.client.effect.world.blockbench.BlockbenchProject.flag;
import static pers.neige.engine.client.effect.world.blockbench.BlockbenchProject.text;

/** Resolve UUIDs once and bake numeric curves to the existing binary-search sampler. */
final class Animations {
    private static final @NonNull Track ZERO = AnimationClip.track(null, 0), ONE = AnimationClip.track(null, 1);
    private int keyCount, sampleCount;
    private final @NonNull List<String> warnings;

    private Animations(@NonNull List<String> warnings) {
        this.warnings = warnings;
    }

    private void warn(@NonNull String path) {
        if (warnings.size() < 32) warnings.add(path);
    }

    private static final class Limit extends IllegalArgumentException {
        Limit(@NonNull String message) { super(message); }
    }

    static @NonNull Map<String, AnimationClip> read(@NonNull JsonArray animations, @NonNull Map<String, String> names,
                                                    boolean legacy, @NonNull List<String> warnings) {
        if (animations.size() > 512) throw new IllegalArgumentException("over 512 animations");
        val result = new HashMap<String, AnimationClip>();
        val reader = new Animations(warnings);
        for (val entry : animations) {
            if (!entry.isJsonObject()) { reader.warn("animations[]"); continue; }
            val animation = entry.getAsJsonObject();
            if (!animation.has("name") || !animation.get("name").isJsonPrimitive()) { reader.warn("animations[].name"); continue; }
            val name = text(animation, "name", "");
            if (name.isBlank() || result.containsKey(name)) {
                reader.warn("empty or duplicate animation name: " + name);
                continue;
            }
            try {
                result.put(name, reader.clip(animation, names, legacy));
            } catch (Limit error) {
                throw error;
            } catch (RuntimeException error) {
                reader.warn(name + " (invalid animation, using rest pose)");
                result.put(name, new AnimationClip(.05f, false, Map.of()));
            }
        }
        return result;
    }

    private @NonNull AnimationClip clip(@NonNull JsonObject animation, @NonNull Map<String, String> names, boolean legacy) {
        boolean loop = "loop".equals(text(animation, "loop", "once"));
        val name = text(animation, "name", "");
        float duration = time(animation.get("length"));
        val bones = new HashMap<String, Channels>();
        val events = new ArrayList<Cue>();
        val animators = animation.getAsJsonObject("animators");
        if (animators != null) for (val entry : animators.entrySet()) {
            val joint = names.get(entry.getKey());
            boolean effects = entry.getKey().equals("effects");
            if (!effects && joint == null) continue; // Hidden groups and editor-only helpers.
            val path = name + "." + (effects ? "effects" : joint) + ".";
            if (!entry.getValue().isJsonObject()) { warn(path + "animator"); continue; }
            val animator = entry.getValue().getAsJsonObject();
            if (animator.has("keyframes") && !animator.get("keyframes").isJsonArray()) { warn(path + "keyframes"); continue; }
            boolean global = flag(animator, "rotation_global", false);
            boolean quaternion = flag(animator, "quaternion_interpolation", false);
            val channels = new HashMap<String, List<Key>>();
            val failed = new java.util.HashSet<String>();
            for (val row : array(animator, "keyframes")) {
                if (++keyCount > 32768) throw new Limit("too many animation keys");
                if (!row.isJsonObject()) { warn(path + "keyframes"); continue; }
                val frame = row.getAsJsonObject();
                if (!frame.has("channel") || !frame.get("channel").isJsonPrimitive()) { warn(path + "channel"); continue; }
                val channel = text(frame, "channel", "");
                if (failed.contains(channel)) continue;
                try {
                    float at = time(frame.get("time"));
                    if (effects) {
                        if (!channel.equals("particle") && !channel.equals("sound")) continue;
                        for (val point : array(frame, "data_points")) {
                            val data = point.getAsJsonObject();
                            val effect = text(data, "effect", "");
                            if (effect.isBlank()) continue;
                            if (events.size() >= 128) throw new Limit("too many animation cues");
                            events.add(new Cue(Math.round(at * 1000000d), channel, effect, text(data, "locator", "")));
                        }
                    } else {
                        val value = key(frame, channel, at, legacy);
                        channels.computeIfAbsent(channel, ignored -> new ArrayList<>()).add(value);
                    }
                    duration = Math.max(duration, at);
                } catch (Limit error) {
                    throw error;
                } catch (RuntimeException error) {
                    channels.remove(channel);
                    failed.add(channel);
                    warn(path + channel + " (invalid key or unsupported MoLang)");
                }
            }
            if (!effects && (!channels.isEmpty() || !failed.isEmpty())) {
                bones.put(joint, new Channels(track(channels.get("rotation"), ZERO, loop, quaternion, global, path + "rotation"),
                    track(channels.get("position"), ZERO, loop, false, false, path + "position"),
                    track(channels.get("scale"), ONE, loop, false, false, path + "scale")));
            }
        }
        events.sort(Comparator.comparingLong(Cue::micros));
        return new AnimationClip(Math.max(.05f, duration), loop, Map.copyOf(bones), List.copyOf(events));
    }

    private static @NonNull Key key(@NonNull JsonObject frame, @NonNull String channel, float at, boolean legacy) {
        if (!channel.equals("position") && !channel.equals("scale") && !channel.equals("rotation")) {
            throw new IllegalArgumentException("invalid bone channel");
        }
        val points = array(frame, "data_points");
        if (points.size() < 1 || points.size() > 2) throw new IllegalArgumentException("expected one or two key values");
        val sign = new Vector3f(legacy && !channel.equals("scale") ? -1 : 1,
            legacy && channel.equals("rotation") ? -1 : 1, 1);
        val before = point(points.get(0).getAsJsonObject(), channel, sign);
        val after = points.size() == 1 ? before : point(points.get(1).getAsJsonObject(), channel, sign);
        val mode = text(frame, "interpolation", "linear");
        if (!List.of("linear", "step", "bezier", "catmullrom").contains(mode)) {
            throw new IllegalArgumentException("unsupported interpolation");
        }
        val handles = mode.equals("bezier") ? new Handles(
            AnimationClip.vector(frame.get("bezier_left_time"), -.1f),
            AnimationClip.vector(frame.get("bezier_right_time"), .1f),
            AnimationClip.vector(frame.get("bezier_left_value"), 0).mul(sign),
            AnimationClip.vector(frame.get("bezier_right_value"), 0).mul(sign)) : null;
        return new Key(at, before, after, mode, handles);
    }

    private static float time(@Nullable JsonElement element) {
        float value = element == null ? 0 : element.getAsFloat();
        if (!(value >= 0 && value <= 3600)) throw new IllegalArgumentException("invalid animation time");
        return value;
    }

    private static AnimationClip.@NonNull Key point(@NonNull JsonObject data, @NonNull String channel, @NonNull Vector3f sign) {
        boolean scale = channel.equals("scale");
        return AnimationClip.Key.read(data.get("x"), data.get("y"), data.get("z"), scale ? 1 : 0, sign,
            scale && flag(data, "uniform", false));
    }

    private record Handles(@NonNull Vector3f leftTime, @NonNull Vector3f rightTime,
                           @NonNull Vector3f left, @NonNull Vector3f right) {}
    private record Key(float time, AnimationClip.@NonNull Key before, AnimationClip.@NonNull Key after,
                       @NonNull String mode, @Nullable Handles handles) {}

    private @NonNull Track track(@Nullable List<Key> keys, @NonNull Track fallback, boolean loop,
                                 boolean quaternion, boolean global, @NonNull String path) {
        if (keys == null) return fallback;
        keys.sort(Comparator.comparingDouble(Key::time));
        val times = new ArrayList<Float>();
        val values = new ArrayList<AnimationClip.Key>();
        boolean dynamic = keys.stream().anyMatch(k -> k.before.axes() != null || k.after.axes() != null);
        boolean warned = false;
        for (int i = 0; i < keys.size(); i++) {
            val a = keys.get(i);
            times.add(a.time);
            values.add(a.before);
            val b = i + 1 == keys.size() ? null : keys.get(i + 1);
            if (b != null && a.time == b.time) {
                warn(path + " (duplicate keyframe time)");
                return fallback;
            }
            if (a.before != a.after && (b == null || Math.nextUp(a.time) < b.time)) {
                times.add(Math.nextUp(a.time));
                values.add(a.after);
            }
            if (b == null) break;
            if (a.mode.equals("step")) {
                float end = Math.nextDown(b.time);
                if (end > times.get(times.size() - 1)) {
                    times.add(end);
                    values.add(a.after);
                }
            } else if (a.mode.equals("catmullrom") || b.mode.equals("catmullrom") || a.handles != null || b.handles != null) {
                if (dynamic || quaternion) {
                    if (!warned) warn(path + " (curve uses linear or quaternion interpolation)");
                    warned = true;
                    continue;
                }
                boolean wrap = loop && keys.size() > 2;
                val prev = i > 0 ? keys.get(i - 1) : wrap ? keys.get(keys.size() - 2) : a;
                val next = i + 2 < keys.size() ? keys.get(i + 2) : wrap ? keys.get(1) : b;
                for (int j = 1; j < 64; j++) {
                    float t = j / 64f;
                    float at = a.time + t * (b.time - a.time);
                    if (at <= times.get(times.size() - 1) || at >= b.time) continue;
                    times.add(at);
                    values.add(new AnimationClip.Key(curve(prev, a, b, next, t), null));
                }
            }
            if (sampleCount + times.size() > 131072) throw new Limit("animation sample budget exceeded");
        }
        sampleCount += times.size();
        if (sampleCount > 131072) throw new Limit("animation sample budget exceeded");
        val at = new float[times.size()];
        for (int i = 0; i < at.length; i++) at[i] = times.get(i);
        return Track.keys(at, values, quaternion, global);
    }

    private static @NonNull Vector3f curve(@NonNull Key prev, @NonNull Key a, @NonNull Key b, @NonNull Key next, float t) {
        val result = new Vector3f();
        for (int axis = 0; axis < 3; axis++) {
            float p = a.after.value().get(axis), q = b.before.value().get(axis);
            if (a.mode.equals("catmullrom") || b.mode.equals("catmullrom")) {
                float m = (q - (a.before == a.after ? prev.after.value().get(axis) : p)) * .5f;
                float n = ((b.before == b.after ? next.before.value().get(axis) : q) - p) * .5f;
                result.setComponent(axis, p + t * (m + t * (3 * (q - p) - 2 * m - n + t * (2 * (p - q) + m + n))));
            } else {
                float duration = b.time - a.time;
                float x1 = a.handles == null ? 0 : Math.max(0, Math.min(1, a.handles.rightTime.get(axis) / duration));
                float x2 = b.handles == null ? 1 : Math.max(0, Math.min(1, 1 + b.handles.leftTime.get(axis) / duration));
                float lo = 0, hi = 1;
                for (int i = 0; i < 16; i++) {
                    float mid = (lo + hi) * .5f;
                    if (bezier(0, x1, x2, 1, mid) < t) lo = mid;
                    else hi = mid;
                }
                float y1 = a.handles == null ? p : p + a.handles.right.get(axis);
                float y2 = b.handles == null ? q : q + b.handles.left.get(axis);
                result.setComponent(axis, bezier(p, y1, y2, q, (lo + hi) * .5f));
            }
        }
        if (!result.isFinite()) throw new IllegalArgumentException("invalid curve");
        return result;
    }

    private static float bezier(float a, float b, float c, float d, float t) {
        float s = 1 - t;
        return s*s*s*a + 3*s*t*(b*s + c*t) + t*t*t*d;
    }
}
