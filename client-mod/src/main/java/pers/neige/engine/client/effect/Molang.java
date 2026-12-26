package pers.neige.engine.client.effect;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Compiled model expressions. Game state is supplied as detached values, never live game objects. */
public final class Molang {
    /** Snapshot requests. The interpreter never walks the level from a render callback. */
    public record Block(int x, int y, int z, boolean relative, boolean height, boolean solid) {}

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
            @Nullable Object previous, latest;
        }

        private final @NonNull Map<String, Value> values = new HashMap<>();
        private @Nullable Map<String, SecondOrder> followers;
        private float instant = Float.NaN;

        private float follow(String key, float target, float frequency, float damping, float response) {
            if (followers == null) followers = new HashMap<>();
            var filter = followers.get(key);
            if (filter == null) {
                if (followers.size() >= 64) return target;
                followers.put(key, filter = new SecondOrder());
            }
            return filter.sample(instant, target, frequency, damping, response);
        }
        private long frame, pass;
        private @NonNull Map<String, ?> inputs = Map.of();
        private int remaining;
        private @Nullable Map<Block, Object> samples;
        private @Nullable Set<Block> requested;
        private @Nullable Map<String, Map<String, ?>> bones, nextBones;
        private float @Nullable [] times;
        private int cursor, filled;

        public boolean needsBlocks() { return requested != null && !requested.isEmpty(); }

        public void captureBlocks(@NonNull java.util.function.Function<Block, Object> lookup) {
            if (!needsBlocks()) return;
            samples.clear();
            for (val block : requested) samples.put(block, lookup.apply(block));
            requested.clear();
        }

        private @Nullable Object block(@NonNull Block block) {
            if (requested == null) {
                requested = new java.util.HashSet<>();
                samples = new HashMap<>();
            }
            if (requested.size() < 32) requested.add(block);
            return samples.get(block);
        }

        public void sampleTime(float elapsed) {
            if (elapsed <= 0 || !Float.isFinite(elapsed)) return;
            if (times == null) times = new float[30];
            times[cursor] = elapsed;
            cursor = (cursor + 1) % times.length;
            filled = Math.min(filled + 1, times.length);
        }

        private float frameTime(@NonNull String key, int back) {
            if (filled == 0) return 0;
            back = Math.min(filled - 1, Math.max(0, back));
            int at = (cursor + times.length - 1) % times.length;
            if (key.equals("q.last_frame_time")) return times[(at + times.length - back) % times.length];
            float result = times[at];
            for (int i = 1; i <= back; i++) {
                float next = times[(at + times.length - i) % times.length];
                result = switch (key) {
                    case "q.minimum_frame_time" -> Math.min(result, next);
                    case "q.maximum_frame_time" -> Math.max(result, next);
                    default -> result + next;
                };
            }
            return key.equals("q.average_frame_time") ? result / (back + 1) : result;
        }

        /** Read-only snapshot for this instance. Keys use q., c. and array. prefixes. */
        public void bind(@NonNull Map<String, ?> inputs) {
            this.inputs = inputs;
        }

        public void begin(float seconds) {
            if (instant != seconds) {
                frame++;
                instant = seconds;
                if (nextBones != null) {
                    bones = nextBones;
                    // A child may have requested its parent after the parent was already drawn.
                    nextBones = new HashMap<>();
                    for (val key : bones.keySet()) nextBones.put(key, null);
                }
            }
            pass++;
            remaining = 16384;
        }

        @Nullable Object read(@NonNull String key) {
            val value = values.get(key);
            if (value == null) return null;
            return value.frame == frame && value.pass != pass ? value.previous : value.latest;
        }

        void write(@NonNull String key, @Nullable Object number) {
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
        private Object @Nullable [] temporary;
        private @NonNull Map<String, ?> inputs;
        private int iterations, random;
        private float result;
        public float time, keyLerp;

        public Context(@NonNull Query query, @NonNull Variables variables) {
            q = query;
            this.variables = variables;
            inputs = variables.inputs;
            variables.begin(query.life);
        }

        boolean firstFrame() { return variables.frame == 1; }

        /** Tick events precede every draw pass, including partial locator passes. */
        public void publish() {
            for (val value : variables.values.values()) {
                if (value.pass == variables.pass) value.frame = variables.frame - 1;
            }
        }

        /** The completed base pose becomes visible at the next instant, never partway through traversal. */
        public boolean needsBone(@NonNull String name) {
            return variables.nextBones != null && variables.nextBones.containsKey(name)
                && variables.nextBones.get(name) == null;
        }

        public void recordBone(@NonNull String name, @NonNull Map<String, ?> value) {
            if (needsBone(name)) variables.nextBones.put(name, value);
        }

        private void spend() {
            if (--iterations < 0 || --variables.remaining < 0) throw LIMIT;
        }

        private float draw(float low, float high, boolean integer) {
            random ^= random << 13;
            random ^= random >>> 17;
            random ^= random << 5;
            double unit = (random >>> 1) * 0x1.0p-31;
            if (integer) {
                double min = (int) Math.min(low, high), max = (int) Math.max(low, high);
                return (float) Math.floor(min + (max - min + 1) * unit);
            }
            return (float) (low + (high - (double) low) * unit);
        }
    }

    @FunctionalInterface
    public interface Expression {
        float eval(@NonNull Context context);
        default @NonNull Set<String> inputs() { return Set.of(); }
    }

    private record Program(@NonNull Expression body, @NonNull Set<String> inputs, boolean negate) implements Expression {
        @Override public float eval(@NonNull Context c) { return negate ? -body.eval(c) : body.eval(c); }
    }

    // Keep arithmetic primitive. Only assignments, query arguments and typed comparisons need objects.
    private interface Reference extends Expression {
        @Nullable Object get(@NonNull Context c);
        @Override default float eval(@NonNull Context c) { return number(get(c)); }
    }

    private static float number(@Nullable Object value) {
        return value instanceof Number n ? finite(n.floatValue()) : Boolean.TRUE.equals(value) ? 1 : 0;
    }

    private static @Nullable Object value(@NonNull Expression expression, @NonNull Context c) {
        return expression instanceof Reference r ? r.get(c) : (Object) finite(expression.eval(c));
    }

    private static boolean equal(@Nullable Object a, @Nullable Object b) {
        if (a instanceof String || b instanceof String) return a instanceof String && a.equals(b);
        if (a instanceof List || b instanceof List || a instanceof Map || b instanceof Map) return a == b;
        return number(a) == number(b);
    }

    private static final class Flow extends RuntimeException {
        private Flow() { super(null, null, false, false); }
    }
    private static final @NonNull Flow BREAK = new Flow(), NEXT = new Flow(), RETURN = new Flow(), LIMIT = new Flow();

    private final @NonNull String input;
    private final @NonNull Map<String, Integer> slots = new HashMap<>();
    private final @NonNull Set<String> inputs = new java.util.HashSet<>();
    private int index, depth, nodes, loops;

    private Molang(@NonNull String input) {
        if (input.length() > 1024) throw invalid();
        this.input = input;
    }

    public static @NonNull Expression compile(@NonNull String input) {
        return compile(input, false);
    }

    static @NonNull Expression compile(@NonNull String input, boolean negate) {
        val parser = new Molang(input);
        return new Program(parser.program(), Set.copyOf(parser.inputs), negate);
    }

    private static @NonNull IllegalArgumentException invalid() {
        return new IllegalArgumentException("invalid, unsupported or excessive MoLang expression");
    }

    private static float finite(float v) {
        return Float.isFinite(v) ? v : 0;
    }

    private @NonNull Expression program() {
        val body = sequence(false);
        int count = slots.size();
        int salt = input.hashCode();
        boolean random = usesRandom;
        return c -> {
            if (count > 0) {
                if (c.temporary == null) c.temporary = new Object[32];
                else java.util.Arrays.fill(c.temporary, 0, count, null);
            }
            c.iterations = 1024;
            if (random) c.random = (salt ^ (int) c.variables.frame * 0x9e3779b9 ^ System.identityHashCode(c.variables)) | 1;
            try { return finite(body.eval(c)); }
            catch (Flow signal) { return signal == RETURN ? c.result : 0; }
        };
    }

    private @NonNull Expression sequence(boolean block) {
        val statements = new ArrayList<Expression>();
        Expression result = null;
        while (!end() && (!block || input.charAt(index) != '}')) {
            // A final top-level return is the usual per-frame case. Only early exits need unwinding.
            int start = index;
            if (!block && word().equals("return")) {
                result = expression(0);
                take(";");
                break;
            }
            index = start;
            statements.add(expression(0));
            if (!take(";")) break;
        }
        if (block) require("}");
        else if (!end() || statements.isEmpty() && result == null) throw invalid();
        if (statements.isEmpty() && result != null) return result;
        if (statements.size() == 1 && result == null) return statements.get(0);
        val operations = statements.toArray(Expression[]::new);
        val output = result;
        return c -> {
            for (val op : operations) op.eval(c);
            return output == null ? 0 : output.eval(c);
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
        if (id.endsWith(".") || id.contains("..")) throw invalid();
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
        return input.substring(start, index).toLowerCase(Locale.ROOT);
    }

    private static final String[][] OPS = {{"||"}, {"&&"}, {"==", "!="}, {"<=", ">=", "<", ">"}, {"+", "-"}, {"*", "/", "%"}};

    private static final class Struct extends HashMap<Object, Object> {
        int depth;
    }

    private static final class Target implements Reference {
        private final @NonNull String key;
        private final @NonNull String[] path;
        private final int temp;

        Target(@NonNull Molang parser, @NonNull String id) {
            if (!variable(id)) throw invalid();
            val parts = name(id).split("\\.", 3);
            key = parts[0] + "." + parts[1];
            path = parts.length == 3 ? parts[2].split("\\.") : new String[0];
            if (path.length > 16) throw invalid();
            temp = key.startsWith("t.") ? parser.slot(key) : -1;
            if (key.equals("v.attack_time") || key.equals("v.is_first_person")) parser.inputs.add(key);
        }

        private @Nullable Object root(@NonNull Context c) {
            if (temp >= 0) return c.temporary[temp];
            val stored = c.inputs == c.variables.inputs ? c.variables.read(key) : null;
            return stored != null ? stored : c.inputs.get(key);
        }

        public @Nullable Object get(@NonNull Context c) {
            Object result = root(c);
            for (val part : path) result = result instanceof Map<?, ?> map ? map.get(part) : null;
            return result;
        }

        void set(@NonNull Context c, @Nullable Object value) {
            if (path.length != 0) value = update(root(c), 0, value);
            if (temp >= 0) c.temporary[temp] = value;
            else if (c.inputs == c.variables.inputs) c.variables.write(key, value);
        }

        private @NonNull Object update(@Nullable Object old, int offset, @Nullable Object value) {
            val copy = new Struct();
            if (old instanceof Map<?, ?> map) copy.putAll(map);
            val field = path[offset];
            if (copy.size() >= 128 && !copy.containsKey(field)) throw LIMIT;
            copy.put(field, offset + 1 == path.length ? value : update(copy.get(field), offset + 1, value));
            // Persistent copies must not retain an unbounded chain such as v.x.previous = v.x.
            for (val member : copy.values()) {
                if (member instanceof Struct child) copy.depth = Math.max(copy.depth, child.depth + 1);
            }
            if (copy.depth > 16) throw LIMIT;
            return copy;
        }
    }

    private @NonNull Expression loop(boolean each) {
        require("(");
        val target = each ? new Target(this, word()) : null;
        if (each) require(",");
        val arg = expression(0);
        require(",");
        if (end() || input.charAt(index) != '{') throw invalid();
        loops++;
        val body = expression(0);
        loops--;
        require(")");
        return c -> {
            val list = each && value(arg, c) instanceof List<?> l ? l : List.of();
            int count = Math.min(1024, each ? list.size() : (int) arg.eval(c));
            for (int i = 0; i < count; i++) {
                c.spend();
                if (target != null) target.set(c, list.get(i));
                try { body.eval(c); }
                catch (Flow flow) {
                    if (flow == BREAK) break;
                    if (flow != NEXT) throw flow;
                }
            }
            return 0;
        };
    }

    @SuppressWarnings("unchecked")
    private static @NonNull Reference arrow(@NonNull Expression left, @NonNull Expression right) {
        return c -> {
            val input = value(left, c);
            if (!(input instanceof Map<?, ?> entity)) return null;
            val previous = c.inputs;
            c.inputs = (Map<String, ?>) entity;
            try { return value(right, c); }
            finally { c.inputs = previous; }
        };
    }

    private @NonNull Expression expression(int floor) {
        if (++depth > 32 || ++nodes > 128) throw invalid();
        Expression value = atom();
        while (true) {
            val base = value;
            if (take("[")) {
                val subscript = expression(0);
                require("]");
                value = (Reference) c -> {
                    val values = value(base, c);
                    if (!(values instanceof List<?> list) || list.isEmpty()) return null;
                    return list.get(Math.max(0, (int) subscript.eval(c)) % list.size());
                };
            } else if (take("->")) value = arrow(base, expression(OPS.length));
            else if (take(".")) {
                val field = word();
                if (field.isEmpty()) throw invalid();
                val fields = field.split("\\.");
                value = (Reference) c -> {
                    Object result = value(base, c);
                    for (val part : fields) result = result instanceof Map<?, ?> map ? map.get(part) : null;
                    return result;
                };
            } else break;
        }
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
                case "==", "!=" -> {
                    boolean same = op.equals("==");
                    if (a instanceof Reference || b instanceof Reference)
                        yield c -> equal(value(a, c), value(b, c)) == same ? 1 : 0;
                    yield c -> (a.eval(c) == b.eval(c)) == same ? 1 : 0;
                }
                case "<" -> c -> a.eval(c) < b.eval(c) ? 1 : 0;
                case ">" -> c -> a.eval(c) > b.eval(c) ? 1 : 0;
                case "<=" -> c -> a.eval(c) <= b.eval(c) ? 1 : 0;
                case ">=" -> c -> a.eval(c) >= b.eval(c) ? 1 : 0;
                case "&&" -> c -> a.eval(c) != 0 && b.eval(c) != 0 ? 1 : 0;
                default -> c -> a.eval(c) != 0 || b.eval(c) != 0 ? 1 : 0;
            };
        }
        if (floor == 0 && take("??")) {
            val left = value;
            val fallback = expression(0);
            value = (Reference) c -> {
                val v = value(left, c);
                return v == null ? value(fallback, c) : v;
            };
        } else if (floor == 0 && take("?")) {
            val condition = value;
            val yes = expression(0);
            val no = take(":") ? expression(0) : (Expression) c -> 0;
            value = (Reference) c -> value(condition.eval(c) != 0 ? yes : no, c);
        }
        depth--;
        return value;
    }

    private @NonNull Expression atom() {
        if (take("{")) return sequence(true);
        if (take("'")) {
            int start = index;
            index = input.indexOf('\'', start);
            if (index < 0) throw invalid();
            val literal = input.substring(start, index++);
            return (Reference) c -> literal;
        }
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
            if (index < input.length() && Character.toLowerCase(input.charAt(index)) == 'e') {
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
            val target = new Target(this, id);
            if (!end() && !input.startsWith("==", index) && take("=")) {
                val assigned = expression(0);
                return c -> { target.set(c, value(assigned, c)); return 0; };
            }
            return target;
        }
        if (id.equals("return")) {
            val result = expression(0);
            return c -> { c.result = finite(result.eval(c)); throw RETURN; };
        }
        if (id.equals("break") || id.equals("continue")) {
            if (loops == 0) throw invalid();
            val flow = id.equals("break") ? BREAK : NEXT;
            return c -> { throw flow; };
        }
        if (id.equals("loop") || id.equals("for_each")) return loop(id.equals("for_each"));
        if (id.startsWith("context.") || id.startsWith("c.") || id.startsWith("array.")) {
            val key = id.startsWith("context.") ? name(id) : id;
            inputs.add(key);
            return (Reference) c -> c.inputs.get(key);
        }
        if (id.startsWith("math.") && !id.equals("math.pi")) return function(id.substring(5));
        val key = id.startsWith("query.") ? "q." + id.substring(6) : id;
        if (key.startsWith("q.") && take("(")) {
            if (!take(")")) {
                val args = new ArrayList<Expression>();
                do { args.add(expression(0)); } while (take(","));
                require(")");
                if (!key.equals("q.head_x_rotation") && !key.equals("q.head_y_rotation")) {
                    inputs.add(switch (key) {
                        case "q.has_property" -> "q.property";
                        case "q.has_block_state" -> "q.block_state";
                        case "q.camera_distance_range_lerp" -> "q.distance_from_camera";
                        default -> key;
                    });
                    return query(key, args.toArray(Expression[]::new));
                }
                if (args.size() != 1) throw invalid();
            }
        }
        if (key.equals("q.is_item_equipped") || key.equals("q.item_is_charged") || key.endsWith("_frame_time") && MolangQueries.known(key)) {
            inputs.add(key);
            return query(key, new Expression[]{c -> 0});
        }
        Expression base = switch (key) {
            case "true" -> c -> 1;
            case "false" -> c -> 0;
            case "math.pi" -> c -> (float) Math.PI;
            case "q.anim_time" -> c -> c.time;
            case "q.key_frame_lerp_time" -> c -> c.keyLerp;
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
            default -> null;
        };
        if (base == null) {
            if (!MolangQueries.known(key)) throw invalid();
            inputs.add(key);
            return (Reference) c -> input(c, key);
        }
        if (!key.startsWith("q.")) return base;
        return new Reference() {
            @Override public @Nullable Object get(@NonNull Context c) {
                return c.inputs == c.variables.inputs ? (Object) base.eval(c) : c.inputs.get(key);
            }
            @Override public float eval(@NonNull Context c) {
                return c.inputs == c.variables.inputs ? base.eval(c) : number(c.inputs.get(key));
            }
        };
    }

    // Optional model-provided equivalents for data that Java does not synchronize.
    // Never override a real zero/false or inherit the caller's variables through an arrow.
    private static @Nullable Object input(@NonNull Context c, @NonNull String key) {
        val result = c.inputs.get(key);
        if (result != null || c.inputs != c.variables.inputs) return result;
        val supplied = c.variables.read("v.query");
        return supplied instanceof Struct fields ? fields.get(key.substring(2)) : null;
    }

    private static @Nullable String equipmentSlot(@Nullable Object value) {
        if (!(value instanceof String name)) return null;
        return switch (name) {
            case "main_hand" -> "slot.weapon.mainhand";
            case "off_hand" -> "slot.weapon.offhand";
            default -> name;
        };
    }

    private static @NonNull Expression query(@NonNull String key, @NonNull Expression[] args) {
        val x = args[0];
        switch (key) {
            case "q.bone_orientation_trs", "q.bone_orientation_matrix" -> {
                if (args.length != 1) throw invalid();
                return (Reference) c -> {
                    if (c.inputs != c.variables.inputs || !(value(x, c) instanceof String name)) return null;
                    val v = c.variables;
                    if (v.nextBones == null) v.nextBones = new HashMap<>();
                    if (v.nextBones.size() < 32) v.nextBones.putIfAbsent(name, null);
                    val pose = v.bones == null ? null : v.bones.get(name);
                    return pose == null ? null : pose.get(key);
                };
            }
            case "q.average_frame_time", "q.minimum_frame_time", "q.maximum_frame_time", "q.last_frame_time" -> {
                if (args.length != 1) throw invalid();
                return c -> c.variables.frameTime(key, (int) x.eval(c));
            }
            case "q.heightmap", "q.above_top_solid" -> {
                if (args.length != 2) throw invalid();
                boolean solid = key.equals("q.above_top_solid");
                return (Reference) c -> c.variables.block(new Block((int) Math.floor(x.eval(c)), 0,
                    (int) Math.floor(args[1].eval(c)), false, true, solid));
            }
            case "q.block_has_any_tag", "q.block_has_all_tags", "q.block_neighbor_has_any_tag",
                 "q.block_neighbor_has_all_tags", "q.relative_block_has_any_tag", "q.relative_block_has_all_tags" -> {
                if (args.length < 4) throw invalid();
                boolean relative = !key.startsWith("q.block_has_"), all = key.endsWith("_all_tags");
                return (Reference) c -> {
                    val block = new Block((int) Math.floor(x.eval(c)), (int) Math.floor(args[1].eval(c)),
                        (int) Math.floor(args[2].eval(c)), relative, false, false);
                    if (!(c.variables.block(block) instanceof List<?> tags)) return null;
                    for (int i = 3; i < args.length; i++) {
                        val tag = value(args[i], c);
                        if (!(tag instanceof String)) return false;
                        if (tags.contains(tag) != all) return !all;
                    }
                    return all;
                };
            }
            case "q.any", "q.all", "q.approx_eq" -> {
                if (args.length < 2) throw invalid();
                boolean any = key.equals("q.any"), approx = key.equals("q.approx_eq");
                return c -> {
                    val first = value(x, c);
                    for (int i = 1; i < args.length; i++) {
                        val other = value(args[i], c);
                        boolean match = approx ? Math.abs(number(first) - number(other)) <= Math.ulp(1f) : equal(first, other);
                        if (match == any) return any ? 1 : 0;
                    }
                    return any ? 0 : 1;
                };
            }
            case "q.in_range" -> {
                if (args.length != 3) throw invalid();
                return c -> { float v = x.eval(c); return v >= args[1].eval(c) && v <= args[2].eval(c) ? 1 : 0; };
            }
            case "q.noise" -> {
                if (args.length != 2 && args.length != 3) throw invalid();
                return c -> noise(x.eval(c), args[1].eval(c), args.length == 3 ? args[2].eval(c) : 0);
            }
            case "q.camera_distance_range_lerp" -> {
                if (args.length != 2) throw invalid();
                return c -> {
                    float start = x.eval(c), end = args[1].eval(c);
                    return Math.max(0, Math.min(1, finite((number(c.inputs.get("q.distance_from_camera")) - start) / (end - start))));
                };
            }
            case "q.count" -> {
                return c -> {
                    int count = 0;
                    for (val arg : args) count += value(arg, c) instanceof List<?> list ? list.size() : 1;
                    return count;
                };
            }
            case "q.combine_entities" -> {
                return (Reference) c -> {
                    val list = new ArrayList<Object>();
                    for (val arg : args) {
                        val v = value(arg, c);
                        if (v instanceof Map && !(v instanceof Struct) && list.size() < 128) list.add(v);
                        else if (v instanceof List<?> entities) {
                            for (val entity : entities) {
                                if (list.size() >= 128) break;
                                if (entity instanceof Map && !(entity instanceof Struct)) list.add(entity);
                            }
                        }
                    }
                    return list;
                };
            }
            case "q.is_name_any", "q.has_any_family", "q.is_riding_any_entity_of_type", "q.entity_biome_has_any_identifier",
                 "q.is_owner_identifier_any", "q.last_input_mode_is_any", "q.graphics_mode_is_any" -> {
                return c -> {
                    val subject = input(c, key);
                    for (val arg : args) {
                        val v = value(arg, c);
                        if (v instanceof String && (v.equals(subject) || subject instanceof List<?> list && list.contains(v))) return 1;
                    }
                    return 0;
                };
            }
            case "q.is_item_name_any" -> {
                if (args.length < 2) throw invalid();
                return c -> {
                    if (!(c.inputs.get(key) instanceof Map<?, ?> items)) return 0;
                    val slot = equipmentSlot(value(x, c));
                    val item = slot == null ? null : items.get(slot);
                    if (item == null) return 0;
                    for (int i = 1; i < args.length; i++) {
                        val target = value(args[i], c);
                        if (i == 1 && target instanceof Number n && n.intValue() != 0) return 0;
                        if (item.equals(target)) return 1;
                    }
                    return 0;
                };
            }
            case "q.all_tags", "q.any_tag", "q.equipped_item_all_tags", "q.equipped_item_any_tag",
                 "q.entity_biome_has_all_tags", "q.entity_biome_has_any_tags", "q.has_biome_tag",
                 "q.has_all_biome_tags", "q.has_any_biome_tags" -> {
                boolean all = key.contains("all_"), equipped = key.startsWith("q.equipped_item_");
                if (equipped && args.length < 2) throw invalid();
                return c -> {
                    Object tags = c.inputs.get(key);
                    if (equipped && tags instanceof Map<?, ?> bySlot) {
                        val slot = equipmentSlot(value(x, c));
                        tags = slot == null ? null : bySlot.get(slot);
                    }
                    if (!(tags instanceof List<?> list)) return 0;
                    boolean tested = false;
                    for (int i = equipped ? 1 : 0; i < args.length; i++) {
                        val tag = value(args[i], c);
                        if (equipped && i == 1 && tag instanceof Number n) {
                            if (n.intValue() != 0) return 0;
                            continue;
                        }
                        tested = true;
                        if (!(tag instanceof String)) return 0;
                        if (list.contains(tag) != all) return all ? 0 : 1;
                    }
                    return tested && all ? 1 : 0;
                };
            }
            case "q.is_item_equipped", "q.item_is_charged" -> {
                if (args.length != 1) throw invalid();
                return c -> {
                    if (!(c.inputs.get(key) instanceof List<?> hands)) return 0;
                    val which = value(x, c);
                    int slot = which instanceof String text ? switch (text) {
                        case "main_hand", "slot.weapon.mainhand" -> 0;
                        case "off_hand", "slot.weapon.offhand" -> 1;
                        default -> -1;
                    } : (int) number(which);
                    return slot >= 0 && slot < hands.size() ? number(hands.get(slot)) : 0;
                };
            }
            case "q.has_property", "q.has_block_state" -> {
                if (args.length != 1) throw invalid();
                val table = key.equals("q.has_property") ? "q.property" : "q.block_state";
                return c -> input(c, table) instanceof Map<?, ?> props
                    && value(x, c) instanceof String s && props.containsKey(s) ? 1 : 0;
            }
            default -> {
                if (!MolangQueries.known(key)) throw invalid();
                return (Reference) c -> {
                    Object result = input(c, key);
                    for (val arg : args) {
                        if (result instanceof List<?> list) {
                            int i = (int) arg.eval(c);
                            result = i < 0 || i >= list.size() ? null : list.get(i);
                        } else if (result instanceof Map<?, ?> map) {
                            val field = value(arg, c);
                            if (field == null) return null;
                            result = map.get(field instanceof Number n ? n.intValue() : field);
                        } else break;
                    }
                    return result;
                };
            }
        }
    }

    /** Fixed, world-independent gradient lattice. Never reads or exposes a level seed. */
    private static float noise(float x, float y, float z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        x -= ix;
        y -= iy;
        z -= iz;
        float u = fade(x), v = fade(y), w = fade(z), sum = 0;
        for (int i = 0; i < 8; i++) {
            int a = i & 1, b = i >> 1 & 1, d = i >> 2;
            int h = (ix + a) * 0x1f1f1f1f ^ (iy + b) * 0x5bd1e995 ^ (iz + d) * 0x9e3779b9;
            h = (h ^ h >>> 16) * 0x85ebca6b;
            h = (h ^ h >>> 13) & 15;
            float p = h < 8 ? x - a : y - b;
            float q = h < 4 ? y - b : h == 12 || h == 14 ? x - a : z - d;
            float dot = ((h & 1) == 0 ? p : -p) + ((h & 2) == 0 ? q : -q);
            sum += dot * (a == 0 ? 1 - u : u) * (b == 0 ? 1 - v : v) * (d == 0 ? 1 - w : w);
        }
        return sum;
    }

    private static float fade(float t) { return t * t * t * (t * (t * 6 - 15) + 10); }

    private static float angle(float degrees) {
        float value = degrees % 360;
        return value < -180 ? value + 360 : value >= 180 ? value - 360 : value;
    }

    private boolean usesRandom;

    private @NonNull Expression function(@NonNull String name) {
        usesRandom |= name.startsWith("random") || name.startsWith("die_roll");
        require("(");
        if (name.equals("second_order")) {
            // A literal name and the call text distinguish opposite inputs with the same model label.
            int start = index;
            require("'");
            int end = input.indexOf('\'', index);
            if (end <= index || end - index > 96) throw invalid();
            index = end + 1;
            require(",");
            val target = expression(0);
            require(",");
            val frequency = expression(0);
            require(",");
            val damping = expression(0);
            require(",");
            val response = expression(0);
            require(")");
            val key = input.substring(start, index);
            return c -> c.variables.follow(key, finite(target.eval(c)), finite(frequency.eval(c)),
                finite(damping.eval(c)), finite(response.eval(c)));
        }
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
                case "min_angle" -> c -> angle(x.eval(c));
                case "sign" -> c -> x.eval(c) > 0 ? 1 : -1;
                case "hermite_blend" -> c -> { float t = x.eval(c); return t * t * (3 - 2 * t); };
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
                case "copy_sign" -> c -> Math.copySign(x.eval(c), y.eval(c));
                case "random", "random_integer" -> c -> c.draw(x.eval(c), y.eval(c), name.endsWith("_integer"));
                default -> throw invalid();
            };
        }
        val z = expression(0);
        require(")");
        if (name.startsWith("ease_")) return MolangEasing.compile(name, x, y, z);
        return switch (name) {
            case "die_roll", "die_roll_integer" -> c -> {
                int count = (int) x.eval(c);
                float low = y.eval(c), high = z.eval(c), total = 0;
                for (int i = 0; i < count; i++) {
                    c.spend();
                    total += c.draw(low, high, name.endsWith("_integer"));
                }
                return total;
            };
            case "inverse_lerp" -> c -> {
                float a = x.eval(c), b = y.eval(c);
                return finite((z.eval(c) - a) / (b - a));
            };
            case "clamp" -> c -> Math.min(Math.max(x.eval(c), y.eval(c)), z.eval(c));
            case "lerp" -> c -> { float a = x.eval(c); return a + (y.eval(c) - a) * z.eval(c); };
            case "lerprotate" -> c -> {
                float a = x.eval(c);
                return a + angle(y.eval(c) - a) * z.eval(c);
            };
            default -> throw invalid();
        };
    }
}
