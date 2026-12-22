package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonElement;
import java.util.Locale;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import static pers.neige.engine.client.effect.AnimationClip.number;

/**
 * Bounded arithmetic for particle data. No statements, assignments, member lookup or script engine.
 * Parse once when loading a preset. Sampling a compiled expression needs no temporary objects.
 */
final class ParticleMath {
    @FunctionalInterface
    interface Scalar {
        float at(float age, float emitterAge, float life, int seed);

        // A two-argument curve sample uses the emitter's configured lifetime.
        default float at(float age, float emitterAge) { return at(age, emitterAge, 0, 0); }
    }

    static @NonNull Scalar constant(float value) { return (a, e, l, i) -> value; }

    static @NonNull Scalar optional(@Nullable JsonElement value, float fallback) {
        return value == null ? constant(fallback) : read(value);
    }

    record Vector(@NonNull Scalar x, @NonNull Scalar y, @NonNull Scalar z) {
        static @NonNull Vector read(@NonNull JsonElement value) {
            if (value.isJsonPrimitive()) {
                val scale = ParticleMath.read(value);
                return new Vector(scale, scale, scale);
            }
            if (!value.isJsonArray() || value.getAsJsonArray().size() != 3) {
                throw new IllegalArgumentException("Expected particle XYZ");
            }
            val xyz = value.getAsJsonArray();
            return new Vector(ParticleMath.read(xyz.get(0)), ParticleMath.read(xyz.get(1)), ParticleMath.read(xyz.get(2)));
        }

        @NonNull Vector3f at(float age, float elapsed, float life, int seed, @NonNull Vector3f out) {
            return out.set(x.at(age, elapsed, life, seed), y.at(age, elapsed, life, seed), z.at(age, elapsed, life, seed));
        }
    }

    static @NonNull Scalar read(@NonNull JsonElement node) {
        if (!node.isJsonPrimitive() || !node.getAsJsonPrimitive().isString()) return constant(number(node));
        return compile(node.getAsString());
    }

    static @NonNull Scalar compile(@NonNull String value) {
        if (value.isBlank() || value.length() > 512) throw new IllegalArgumentException("Particle expression length");
        val parser = new ParticleMath(value);
        val root = parser.sum(0);
        parser.spaces();
        if (parser.cursor != parser.input.length()) throw parser.invalid();
        return (a, e, l, i) -> {
            float result = root.at(a, e, l, i);
            return Float.isFinite(result) ? result : 0;
        };
    }

    // All occurrences of particle_random_N use the same channel throughout a particle's lifetime.
    private static float random(int seed, int channel) {
        int bits = seed + channel * 0x9e3779b9;
        bits = (bits ^ bits >>> 16) * 0x7feb352d;
        bits = (bits ^ bits >>> 15) * 0x846ca68b;
        return ((bits ^ bits >>> 16) >>> 8) * 0x1.0p-24f;
    }

    private final String input;
    private int cursor, operations;

    private ParticleMath(String input) { this.input = input.toLowerCase(Locale.ROOT); }

    private IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid particle expression at " + cursor);
    }

    private void spaces() {
        while (cursor < input.length() && Character.isWhitespace(input.charAt(cursor))) cursor++;
    }

    private boolean take(char c) {
        spaces();
        if (cursor >= input.length() || input.charAt(cursor) != c) return false;
        cursor++;
        return true;
    }

    private void expect(char c) {
        if (!take(c)) throw invalid();
    }

    private Scalar sum(int depth) {
        Scalar value = product(depth);
        while (true) {
            val left = value;
            if (take('+')) {
                val right = product(depth);
                value = (a, e, l, i) -> left.at(a, e, l, i) + right.at(a, e, l, i);
            } else if (take('-')) {
                val right = product(depth);
                value = (a, e, l, i) -> left.at(a, e, l, i) - right.at(a, e, l, i);
            } else return value;
        }
    }

    private Scalar product(int depth) {
        Scalar value = term(depth);
        while (true) {
            val left = value;
            if (take('*')) {
                val right = term(depth);
                value = (a, e, l, i) -> left.at(a, e, l, i) * right.at(a, e, l, i);
            } else if (take('/')) {
                val right = term(depth);
                value = (a, e, l, i) -> {
                    float divisor = right.at(a, e, l, i);
                    return divisor == 0 ? 0 : left.at(a, e, l, i) / divisor;
                };
            } else return value;
        }
    }

    private Scalar term(int depth) {
        if (depth > 16 || ++operations > 96) throw invalid();
        if (take('-')) {
            val value = term(depth + 1);
            return (a, e, l, i) -> -value.at(a, e, l, i);
        }
        if (take('+')) return term(depth + 1);
        if (take('(')) {
            val value = sum(depth + 1);
            expect(')');
            return value;
        }
        if (cursor >= input.length()) throw invalid();
        int start = cursor;
        char first = input.charAt(cursor);
        if (first == '.' || Character.isDigit(first)) {
            while (cursor < input.length() && Character.isDigit(input.charAt(cursor))) cursor++;
            if (cursor < input.length() && input.charAt(cursor) == '.') {
                cursor++;
                while (cursor < input.length() && Character.isDigit(input.charAt(cursor))) cursor++;
            }
            if (cursor < input.length() && input.charAt(cursor) == 'e') {
                cursor++;
                if (cursor < input.length() && (input.charAt(cursor) == '-' || input.charAt(cursor) == '+')) cursor++;
                while (cursor < input.length() && Character.isDigit(input.charAt(cursor))) cursor++;
            }
            float result = Float.parseFloat(input.substring(start, cursor));
            if (!Float.isFinite(result)) throw invalid();
            return constant(result);
        }
        while (cursor < input.length()) {
            char c = input.charAt(cursor);
            if (!Character.isLetterOrDigit(c) && c != '.' && c != '_') break;
            cursor++;
        }
        if (start == cursor) throw invalid();
        String key = input.substring(start, cursor);
        if (key.startsWith("math.")) return call(key.substring(5), depth + 1);
        if (key.startsWith("v.")) key = "variable." + key.substring(2);
        return switch (key) {
            case "variable.particle_age" -> (a, e, l, i) -> a;
            case "variable.emitter_age" -> (a, e, l, i) -> e;
            case "variable.particle_lifetime" -> (a, e, l, i) -> l;
            case "variable.particle_random_1" -> (a, e, l, i) -> random(i, 1);
            case "variable.particle_random_2" -> (a, e, l, i) -> random(i, 2);
            case "variable.particle_random_3" -> (a, e, l, i) -> random(i, 3);
            case "variable.particle_random_4" -> (a, e, l, i) -> random(i, 4);
            default -> throw invalid();
        };
    }

    private Scalar call(String name, int depth) {
        expect('(');
        val x = sum(depth);
        if (take(')')) return switch (name) {
            case "sin" -> (a, e, l, i) -> (float) Math.sin(Math.toRadians(x.at(a, e, l, i)));
            case "cos" -> (a, e, l, i) -> (float) Math.cos(Math.toRadians(x.at(a, e, l, i)));
            case "floor" -> (a, e, l, i) -> (float) Math.floor(x.at(a, e, l, i));
            case "abs" -> (a, e, l, i) -> Math.abs(x.at(a, e, l, i));
            default -> throw invalid();
        };
        expect(',');
        val y = sum(depth);
        if (take(')')) {
            int channel = input.hashCode() + cursor;
            return switch (name) {
                case "min" -> (a, e, l, i) -> Math.min(x.at(a, e, l, i), y.at(a, e, l, i));
                case "max" -> (a, e, l, i) -> Math.max(x.at(a, e, l, i), y.at(a, e, l, i));
                case "pow" -> (a, e, l, i) -> (float) Math.pow(x.at(a, e, l, i), y.at(a, e, l, i));
                case "mod" -> (a, e, l, i) -> {
                    float divisor = y.at(a, e, l, i);
                    return divisor == 0 ? 0 : x.at(a, e, l, i) % divisor;
                };
                case "random" -> (a, e, l, i) -> {
                    float from = x.at(a, e, l, i);
                    return from + (y.at(a, e, l, i) - from) * random(i, channel);
                };
                default -> throw invalid();
            };
        }
        expect(',');
        val z = sum(depth);
        expect(')');
        return switch (name) {
            case "clamp" -> (a, e, l, i) -> Math.max(y.at(a, e, l, i), Math.min(x.at(a, e, l, i), z.at(a, e, l, i)));
            case "lerp" -> (a, e, l, i) -> {
                float from = x.at(a, e, l, i);
                return from + (y.at(a, e, l, i) - from) * z.at(a, e, l, i);
            };
            default -> throw invalid();
        };
    }
}
