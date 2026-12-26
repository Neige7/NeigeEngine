package pers.neige.engine.client.effect.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Set;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Per-physical-arm views in model pixels. Camera motion stays in the game's arm pose. */
record FirstPersonArms(Side right, Side left) {
    static final String KEY = "neigeengine:first_person";
    static final int MAX_BONES = 64, MAX_CUBES = 256;

    record Side(String bone, float scale, Vector3f offset, Vector3f rotation, String clip) {
        Matrix4f position(Matrix4f matrix, boolean right, Vector3f pivot) {
            float sign = right ? 1 : -1;
            float unit = scale / 16;
            return matrix.translate(-sign * 5 / 16, 2f / 16, 0)
                .rotateZ(sign * .1f)
                .scale(-unit, -unit, unit)
                .translate(offset)
                .rotateZYX(rotation.z, rotation.y, rotation.x)
                .translate(-pivot.x, -pivot.y, -pivot.z);
        }
    }

    static FirstPersonArms read(JsonObject json, Set<String> bones, Set<String> clips) {
        keys(json, "", "version", "right", "left", "geometry");
        number(json.get("version"), 1, 1, "version");
        var right = side(json, "right", bones, clips);
        var left = side(json, "left", bones, clips);
        if (left.bone.equals(right.bone)) throw new IllegalArgumentException("left.bone overlaps right.bone");
        return new FirstPersonArms(right, left);
    }

    private static Side side(JsonObject json, String name, Set<String> bones, Set<String> clips) {
        if (!json.has(name) || !json.get(name).isJsonObject()) throw new IllegalArgumentException(name);
        var value = json.getAsJsonObject(name);
        keys(value, name + ".", "bone", "offset", "rotation", "scale", "clip");
        String bone = reference(value.get("bone"), bones, name + ".bone");
        String clip = value.has("clip") ? reference(value.get("clip"), clips, name + ".clip") : "";
        return new Side(bone, value.has("scale") ? number(value.get("scale"), .25f, 2, name + ".scale") : 1,
            vector(value.get("offset"), 16, name + ".offset"),
            vector(value.get("rotation"), 180, name + ".rotation").mul((float) Math.PI / 180), clip);
    }

    private static void keys(JsonObject value, String prefix, String... allowed) {
        var names = Set.of(allowed);
        for (var key : value.keySet()) if (!names.contains(key)) throw new IllegalArgumentException(prefix + key);
    }

    private static String reference(JsonElement value, Set<String> names, String path) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
            || value.getAsString().isBlank() || !names.contains(value.getAsString())) throw new IllegalArgumentException(path);
        return value.getAsString();
    }

    private static float number(JsonElement value, float min, float max, String path) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(path);
        double n = value.getAsDouble();
        if (!Double.isFinite(n) || n < min || n > max) throw new IllegalArgumentException(path);
        return (float) n;
    }

    private static Vector3f vector(JsonElement value, int limit, String path) {
        if (value == null) return new Vector3f();
        if (!value.isJsonArray() || value.getAsJsonArray().size() != 3) throw new IllegalArgumentException(path);
        var v = value.getAsJsonArray();
        return new Vector3f(number(v.get(0), -limit, limit, path + "[0]"),
            number(v.get(1), -limit, limit, path + "[1]"), number(v.get(2), -limit, limit, path + "[2]"));
    }
}
