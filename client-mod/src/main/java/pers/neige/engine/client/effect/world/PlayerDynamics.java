package pers.neige.engine.client.effect.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.SecondOrder;

/** Additive, bone-local secondary motion. Only the validated coefficients are shared between actors. */
final class PlayerDynamics {
    static final String KEY = "neigeengine:player_dynamics";
    private static final Set<String> FIELDS = Set.of("frequency", "damping", "response", "min", "max",
        "forward", "right", "up", "turn", "pitch");
    private static final float[] ZERO = new float[3];

    private record Axis(int index, float frequency, float damping, float response, float min, float max,
                        float forward, float right, float up, float turn, float pitch) {}

    record Profile(Map<String, Integer> offsets, List<Axis> axes) {}

    // Gson's tree silently replaces repeated members. Check just this optional section at load time,
    // skipping the rest of the file without materializing a second animation tree.
    static Profile read(String source, JsonObject file, Set<String> bones) {
        var profile = read(object(file.get(KEY), KEY), bones);
        try (var reader = new JsonReader(new StringReader(source))) {
            reader.beginObject();
            boolean seen = false;
            while (reader.hasNext()) {
                if (!KEY.equals(reader.nextName())) reader.skipValue();
                else {
                    if (seen) throw new IllegalArgumentException("duplicate section");
                    seen = true;
                    unique(reader, 2);
                }
            }
            reader.endObject();
        } catch (IOException invalid) {
            throw new IllegalArgumentException("invalid JSON", invalid);
        }
        return profile;
    }

    private static void unique(JsonReader reader, int depth) throws IOException {
        var keys = new HashSet<String>();
        reader.beginObject();
        while (reader.hasNext()) {
            String key = reader.nextName();
            if (!keys.add(key)) throw new IllegalArgumentException("duplicate field " + label(key));
            if (depth > 0 && reader.peek() == JsonToken.BEGIN_OBJECT) unique(reader, depth - 1);
            else reader.skipValue();
        }
        reader.endObject();
    }

    static Profile read(JsonObject data, Set<String> bones) {
        number(data.get("version"), "version", 1, 1);
        if (data.size() != 2) throw new IllegalArgumentException("expected version and bones");
        var rows = object(data.get("bones"), "bones");
        if (rows.size() < 1 || rows.size() > 32) throw new IllegalArgumentException("expected 1-32 bones");
        var offsets = new HashMap<String, Integer>();
        var axes = new ArrayList<Axis>();
        for (var entry : rows.entrySet()) {
            String name = entry.getKey();
            if (name.isBlank() || !bones.contains(name)) throw new IllegalArgumentException("unknown bone " + label(name));
            int offset = offsets.size() * 3;
            offsets.put(name, offset);
            try {
                var row = object(entry.getValue(), "settings");
                for (String key : row.keySet()) {
                    if (!FIELDS.contains(key)) throw new IllegalArgumentException("unknown field " + label(key));
                }
                float hz = number(row.get("frequency"), "frequency", .1, 8);
                float damping = number(row.get("damping"), "damping", .05, 4);
                float response = row.has("response") ? number(row.get("response"), "response", -4, 4) : 0;
                var min = vector(row, "min", -90, 0);
                var max = vector(row, "max", 0, 90);
                var forward = drive(row, "forward");
                var right = drive(row, "right");
                var up = drive(row, "up");
                var turn = drive(row, "turn");
                var pitch = drive(row, "pitch");
                int before = axes.size();
                for (int i = 0; i < 3; i++) {
                    if (min[i] == max[i] || forward[i] == 0 && right[i] == 0 && up[i] == 0
                        && turn[i] == 0 && pitch[i] == 0) continue;
                    axes.add(new Axis(offset + i, hz, damping, response, min[i], max[i],
                        forward[i], right[i], up[i], turn[i], pitch[i]));
                }
                if (axes.size() == before) throw new IllegalArgumentException("no driven axis");
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException(label(name) + "." + invalid.getMessage(), invalid);
            }
        }
        return new Profile(Map.copyOf(offsets), List.copyOf(axes));
    }

    private static String label(String key) {
        return key.substring(0, Math.min(80, key.length())).replaceAll("\\p{Cntrl}", "?");
    }

    private static JsonObject object(JsonElement value, String key) {
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException(key);
        return value.getAsJsonObject();
    }

    private static float number(JsonElement value, String key, double min, double max) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(key);
        double n = value.getAsDouble();
        if (!(n >= min && n <= max)) throw new IllegalArgumentException(key);
        return (float) n;
    }

    private static float[] drive(JsonObject row, String name) {
        return row.has(name) ? vector(row, name, -32, 32) : ZERO;
    }

    private static float[] vector(JsonObject row, String name, float min, float max) {
        var v = row.get(name);
        if (v == null || !v.isJsonArray() || v.getAsJsonArray().size() != 3) throw new IllegalArgumentException(name);
        var values = new float[3];
        for (int i = 0; i < 3; i++) values[i] = number(v.getAsJsonArray().get(i), name, min, max);
        return values;
    }

    /** Both endpoints are published once. Queued meshes must remain valid after the next tick or a reload. */
    static final class Frame {
        private final Map<String, Integer> offsets;
        private final float[] from, to;
        private final float partial;

        private Frame(Map<String, Integer> offsets, float[] from, float[] to, float partial) {
            this.offsets = offsets;
            this.from = from;
            this.to = to;
            this.partial = partial;
        }

        private float at(int i) {
            return (float) (from[i] * (1.0 - partial) + (double) to[i] * partial);
        }

        boolean angles(String name, Vector3f dest) {
            Integer offset = offsets.get(name);
            if (offset == null) return false;
            dest.set(at(offset), at(offset + 1), at(offset + 2));
            return dest.x != 0 || dest.y != 0 || dest.z != 0;
        }
    }

    private final Profile profile;
    private final SecondOrder[] springs;
    private final float[] rest;
    private float[] previous, current;
    private boolean ready, reset, asleep;
    private int entity, tick, vehicle;
    private double x, y, z;
    private float yaw, pitch;

    PlayerDynamics(Profile profile) {
        this.profile = profile;
        rest = new float[profile.offsets.size() * 3];
        springs = new SecondOrder[profile.axes.size()];
        for (int i = 0; i < springs.length; i++) springs[i] = new SecondOrder();
        reset();
    }

    void reset() {
        for (var spring : springs) spring.reset();
        previous = current = rest;
        ready = false;
        reset = true;
    }

    void tick(int id, int age, double px, double py, double pz, float heading, float tilt, int seat, boolean sleeping) {
        if (ready && id == entity && age == tick) return;
        if (!Double.isFinite(px) || !Double.isFinite(py) || !Double.isFinite(pz)
            || !Float.isFinite(heading) || !Float.isFinite(tilt)) {
            reset();
            return;
        }
        double dx = px - x, dy = py - y, dz = pz - z;
        if (!ready || id != entity || age != tick + 1 || seat != vehicle || sleeping || asleep
            || dx * dx + dy * dy + dz * dz > 64) {
            reset();
        } else {
            double radians = Math.toRadians(heading);
            double sin = Math.sin(radians), cos = Math.cos(radians);
            double turn = ((double) heading - yaw) % 360;
            if (turn > 180) turn -= 360;
            if (turn < -180) turn += 360;
            // At yaw zero, forward is +Z and the actor's right is -X. Speeds are per second.
            advance((dz * cos - dx * sin) * 20, -(dx * cos + dz * sin) * 20, dy * 20,
                turn * 20, ((double) tilt - pitch) * 20);
        }
        ready = true;
        entity = id;
        tick = age;
        vehicle = seat;
        asleep = sleeping;
        x = px;
        y = py;
        z = pz;
        yaw = heading;
        pitch = tilt;
    }

    private void advance(double forward, double right, double up, double turn, double pitch) {
        previous = current;
        current = new float[rest.length];
        reset = false;
        for (int i = 0; i < springs.length; i++) {
            var a = profile.axes.get(i);
            float target = (float) (forward * a.forward + right * a.right + up * a.up + turn * a.turn + pitch * a.pitch);
            current[a.index] = springs[i].tick(target, a.frequency, a.damping, a.response, a.min, a.max);
        }
    }

    Frame frame(float partial) {
        return new Frame(profile.offsets, previous, current, partial > 0 ? Math.min(1, partial) : 0);
    }

    JsonObject describe() {
        var result = new JsonObject();
        result.addProperty("tick", tick);
        result.addProperty("reset", reset);
        var bones = new JsonObject();
        profile.offsets.forEach((name, index) -> {
            var angles = new JsonArray();
            for (int i = 0; i < 3; i++) angles.add(current[index + i]);
            bones.add(name, angles);
        });
        result.add("bones", bones);
        return result;
    }
}
