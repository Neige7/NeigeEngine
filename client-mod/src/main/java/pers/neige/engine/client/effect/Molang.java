package pers.neige.engine.client.effect;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import lombok.NonNull;
import lombok.val;

/** Numeric model keys only. No reflection, user functions, loops, scripts or access to the game. */
public final class Molang {
    public record Query(float life, float speed, float vertical, float health, float maxHealth,
                        float yaw, float pitch, float bodyYaw, boolean ground, boolean sneak,
                        boolean sprint, boolean swim, boolean alive) {
        public static @NonNull Query clock(float seconds) {
            return new Query(seconds, 0, 0, 0, 0, 0, 0, 0, false, false, false, false, true);
        }
    }

    /** Owned by one playback, never by the shared model. Each pass at the same instant starts with the same inputs. */
    public static final class Variables {
        private static final class Value {
            long frame, pass;
            float previous, latest;
        }

        private final @NonNull Map<String, Value> values = new HashMap<>();
        private float instant = Float.NaN;
        private long frame, pass;

        public void begin(float seconds) {
            if (instant != seconds) {
                frame++;
                instant = seconds;
            }
            pass++;
        }

        float read(@NonNull String key) {
            val value = values.get(key);
            if (value == null) return 0;
            return value.frame == frame && value.pass != pass ? value.previous : value.latest;
        }

        void write(@NonNull String key, float number) {
            var value = values.get(key);
            if (value == null) {
                if (values.size() >= 128) return;
                value = new Value();
                values.put(key, value);
            }
            // Keep the last write even when a later pass samples only a locator's ancestors.
            if (value.frame != frame) {
                value.previous = value.latest;
                value.frame = frame;
            }
            value.pass = pass;
            value.latest = number;
        }
    }

    public static final class Context {
        private final @NonNull Query q;
        private final @NonNull Variables variables;
        private final float[] temporary = new float[32];
        public float time;

        public Context(@NonNull Query query, @NonNull Variables variables) {
            q = query;
            this.variables = variables;
            variables.begin(query.life);
        }
    }

    @FunctionalInterface
    public interface Expression {
        float eval(@NonNull Context context);
    }

    private final @NonNull String input;
    private final @NonNull Map<String, Integer> slots = new HashMap<>();
    private int index, depth, nodes;

    private Molang(@NonNull String input) {
        if (input.length() > 1024) throw invalid();
        this.input = input.toLowerCase(Locale.ROOT);
    }

    public static @NonNull Expression compile(@NonNull String input) {
        return new Molang(input).program();
    }

    private static @NonNull IllegalArgumentException invalid() {
        return new IllegalArgumentException("invalid, unsupported or excessive MoLang expression");
    }

    private static float finite(float v) {
        return Float.isFinite(v) ? v : 0;
    }

    private @NonNull Expression program() {
        val statements = new ArrayList<Expression>();
        Expression result;
        while (true) {
            int start = index;
            val id = word();
            if (id.equals("return")) {
                result = expression(0);
                break;
            }
            if (variable(id) && take("=") && !take("=")) {
                val target = name(id);
                val value = expression(0);
                if (target.startsWith("t.")) {
                    int slot = slot(target);
                    statements.add(c -> c.temporary[slot] = finite(value.eval(c)));
                } else statements.add(c -> {
                    float v = finite(value.eval(c));
                    c.variables.write(target, v);
                    return v;
                });
                if (!take(";") || end()) {
                    result = c -> 0;
                    break;
                }
            } else {
                index = start;
                result = expression(0);
                break;
            }
        }
        take(";");
        if (!end()) throw invalid();
        val operations = statements.toArray(Expression[]::new);
        val output = result;
        int count = slots.size();
        return c -> {
            if (count > 0) java.util.Arrays.fill(c.temporary, 0, count, 0);
            for (val op : operations) op.eval(c);
            return finite(output.eval(c));
        };
    }

    private int slot(@NonNull String key) {
        int slot = slots.computeIfAbsent(key, k -> slots.size());
        if (slot >= 32) throw invalid();
        return slot;
    }

    private static boolean variable(@NonNull String id) {
        return id.startsWith("v.") || id.startsWith("variable.") || id.startsWith("t.") || id.startsWith("temp.");
    }

    private static @NonNull String name(@NonNull String id) {
        if (id.endsWith(".")) throw invalid();
        return id.charAt(0) + id.substring(id.indexOf('.'));
    }

    private boolean end() {
        while (index < input.length() && Character.isWhitespace(input.charAt(index))) index++;
        return index == input.length();
    }

    private boolean take(@NonNull String token) {
        if (end() || !input.startsWith(token, index)) return false;
        index += token.length();
        return true;
    }

    private void require(@NonNull String token) {
        if (!take(token)) throw invalid();
    }

    private @NonNull String word() {
        if (end() || !Character.isLetter(input.charAt(index))) return "";
        int start = index++;
        while (index < input.length()) {
            char c = input.charAt(index);
            if (!Character.isLetterOrDigit(c) && c != '_' && c != '.') break;
            index++;
        }
        return input.substring(start, index);
    }

    private static final String[][] OPS = {{"||"}, {"&&"}, {"==", "!="}, {"<=", ">=", "<", ">"}, {"+", "-"}, {"*", "/", "%"}};

    private @NonNull Expression expression(int floor) {
        if (++depth > 32 || ++nodes > 128) throw invalid();
        Expression value = atom();
        while (true) {
            String op = null;
            int p = floor;
            outer: for (; p < OPS.length; p++) for (val candidate : OPS[p]) {
                if (take(candidate)) {
                    op = candidate;
                    break outer;
                }
            }
            if (op == null) break;
            val a = value;
            val b = expression(p + 1);
            value = switch (op) {
                case "+" -> c -> a.eval(c) + b.eval(c);
                case "-" -> c -> a.eval(c) - b.eval(c);
                case "*" -> c -> a.eval(c) * b.eval(c);
                case "/" -> c -> finite(a.eval(c) / b.eval(c));
                case "%" -> c -> finite(a.eval(c) % b.eval(c));
                case "==" -> c -> a.eval(c) == b.eval(c) ? 1 : 0;
                case "!=" -> c -> a.eval(c) != b.eval(c) ? 1 : 0;
                case "<" -> c -> a.eval(c) < b.eval(c) ? 1 : 0;
                case ">" -> c -> a.eval(c) > b.eval(c) ? 1 : 0;
                case "<=" -> c -> a.eval(c) <= b.eval(c) ? 1 : 0;
                case ">=" -> c -> a.eval(c) >= b.eval(c) ? 1 : 0;
                case "&&" -> c -> a.eval(c) != 0 && b.eval(c) != 0 ? 1 : 0;
                default -> c -> a.eval(c) != 0 || b.eval(c) != 0 ? 1 : 0;
            };
        }
        if (floor == 0 && take("?")) {
            val condition = value;
            val yes = expression(0);
            val no = take(":") ? expression(0) : (Expression) c -> 0;
            value = c -> condition.eval(c) != 0 ? yes.eval(c) : no.eval(c);
        }
        depth--;
        return value;
    }

    private @NonNull Expression atom() {
        if (take("(")) {
            val inner = expression(0);
            require(")");
            return inner;
        }
        if (take("-")) {
            val v = expression(OPS.length);
            return c -> -v.eval(c);
        }
        if (take("+")) return expression(OPS.length);
        if (take("!")) {
            val v = expression(OPS.length);
            return c -> v.eval(c) == 0 ? 1 : 0;
        }
        val id = word();
        if (id.isEmpty()) {
            int start = index;
            while (index < input.length() && "0123456789.".indexOf(input.charAt(index)) >= 0) index++;
            if (index < input.length() && input.charAt(index) == 'e') {
                index++;
                if (!take("-")) take("+");
                while (index < input.length() && Character.isDigit(input.charAt(index))) index++;
            }
            float v;
            try { v = Float.parseFloat(input.substring(start, index)); }
            catch (NumberFormatException e) { throw invalid(); }
            if (!Float.isFinite(v)) throw invalid();
            return c -> v;
        }
        if (variable(id)) {
            val key = name(id);
            if (key.startsWith("v.")) return c -> c.variables.read(key);
            int slot = slot(key);
            return c -> c.temporary[slot];
        }
        if (id.startsWith("math.") && !id.equals("math.pi")) return function(id.substring(5));
        return switch (id.startsWith("query.") ? "q." + id.substring(6) : id) {
            case "true" -> c -> 1;
            case "false" -> c -> 0;
            case "math.pi" -> c -> (float) Math.PI;
            case "q.anim_time" -> c -> c.time;
            case "q.life_time" -> c -> c.q.life;
            case "q.ground_speed" -> c -> c.q.speed;
            case "q.vertical_speed" -> c -> c.q.vertical;
            case "q.health" -> c -> c.q.health;
            case "q.max_health" -> c -> c.q.maxHealth;
            case "q.head_y_rotation" -> c -> c.q.yaw;
            case "q.head_x_rotation", "q.body_x_rotation" -> c -> c.q.pitch;
            case "q.body_y_rotation" -> c -> c.q.bodyYaw;
            case "q.is_on_ground" -> c -> c.q.ground ? 1 : 0;
            case "q.is_sneaking" -> c -> c.q.sneak ? 1 : 0;
            case "q.is_sprinting" -> c -> c.q.sprint ? 1 : 0;
            case "q.is_swimming" -> c -> c.q.swim ? 1 : 0;
            case "q.is_alive" -> c -> c.q.alive ? 1 : 0;
            case "q.is_moving" -> c -> c.q.speed > .001f ? 1 : 0;
            default -> throw invalid();
        };
    }

    private @NonNull Expression function(@NonNull String name) {
        require("(");
        val x = expression(0);
        if (!take(",")) {
            require(")");
            return switch (name) {
                case "sin" -> c -> (float) Math.sin(Math.toRadians(x.eval(c)));
                case "cos" -> c -> (float) Math.cos(Math.toRadians(x.eval(c)));
                case "asin" -> c -> (float) Math.toDegrees(Math.asin(x.eval(c)));
                case "acos" -> c -> (float) Math.toDegrees(Math.acos(x.eval(c)));
                case "atan" -> c -> (float) Math.toDegrees(Math.atan(x.eval(c)));
                case "abs" -> c -> Math.abs(x.eval(c));
                case "floor" -> c -> (float) Math.floor(x.eval(c));
                case "ceil" -> c -> (float) Math.ceil(x.eval(c));
                case "round" -> c -> Math.round(x.eval(c));
                case "trunc" -> c -> (int) x.eval(c);
                case "sqrt" -> c -> (float) Math.sqrt(x.eval(c));
                case "exp" -> c -> (float) Math.exp(x.eval(c));
                case "ln" -> c -> (float) Math.log(x.eval(c));
                case "min_angle" -> c -> (float) Math.IEEEremainder(x.eval(c), 360);
                default -> throw invalid();
            };
        }
        val y = expression(0);
        if (!take(",")) {
            require(")");
            return switch (name) {
                case "atan2" -> c -> (float) Math.toDegrees(Math.atan2(x.eval(c), y.eval(c)));
                case "pow" -> c -> (float) Math.pow(x.eval(c), y.eval(c));
                case "min" -> c -> Math.min(x.eval(c), y.eval(c));
                case "max" -> c -> Math.max(x.eval(c), y.eval(c));
                case "mod" -> c -> finite(x.eval(c) % y.eval(c));
                default -> throw invalid();
            };
        }
        val z = expression(0);
        require(")");
        return switch (name) {
            case "clamp" -> c -> Math.min(Math.max(x.eval(c), y.eval(c)), z.eval(c));
            case "lerp" -> c -> { float a = x.eval(c); return a + (y.eval(c) - a) * z.eval(c); };
            case "lerprotate" -> c -> {
                float a = x.eval(c);
                return (float) (a + Math.IEEEremainder(y.eval(c) - a, 360) * z.eval(c));
            };
            default -> throw invalid();
        };
    }
}
