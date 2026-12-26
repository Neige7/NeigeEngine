package pers.neige.engine.client.effect.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.world.PlayerControllers.*;

/** Compile and validate the entire optional controller section before publishing any of it. */
final class ControllerParser {
    private static final Condition ALWAYS = new Condition(List.of(new Term(0, 0)));
    private static final Condition NEVER = new Condition(List.of());
    private static final Set<String> ROOT = Set.of("version", "controllers", "emotes");
    private static final Set<String> GRAPH = Set.of("name", "initial", "states");
    private static final Set<String> STATE = Set.of("name", "clip", "blend_ticks", "transitions");
    private static final Set<String> EDGE = Set.of("to", "when", "after_ticks");
    private static final Set<String> EMOTE = Set.of("clip", "duration_ticks", "blend_ticks", "cancel_when");

    private final Map<String, AnimationClip> clips;
    private final Predicate<String> hasBone;
    private final Set<String> bones = new HashSet<>();
    private int remainingEdges = 128;

    private ControllerParser(Map<String, AnimationClip> clips, Predicate<String> hasBone) {
        this.clips = clips;
        this.hasBone = hasBone;
    }

    static Profile read(JsonObject data, Map<String, AnimationClip> clips, Predicate<String> hasBone) {
        object(data, ROOT);
        if (number(data, "version", 1, 1, 0) != 1) throw invalid("version");
        var parser = new ControllerParser(clips, hasBone);
        var graphs = new ArrayList<Graph>();
        var names = new HashSet<String>();
        for (var entry : array(data, "controllers", 4)) {
            var graph = parser.graph(object(entry, GRAPH));
            if (!names.add(graph.name())) throw invalid("duplicate controller " + graph.name());
            graphs.add(graph);
        }
        parser.bones.clear();
        var emotes = new HashMap<String, Emote>();
        for (var entry : array(data, "emotes", 16)) {
            var row = object(entry, EMOTE);
            String name = string(row, "clip");
            if (emotes.containsKey(name)
                || name.codePoints().anyMatch(Character::isWhitespace)) throw invalid("emote " + name);
            var clip = parser.clip(name);
            int length = number(row, "duration_ticks", 1, 1200, 0);
            if (length == 0) throw invalid("duration_ticks");
            var cancel = row.has("cancel_when") ? condition(string(row, "cancel_when")) : NEVER;
            emotes.put(name, new Emote(name, clip, length, number(row, "blend_ticks", 0, 20, 2), cancel));
        }
        if (graphs.isEmpty() && emotes.isEmpty()) throw invalid("empty profile");
        return new Profile(List.copyOf(graphs), Map.copyOf(emotes));
    }

    private Graph graph(JsonObject data) {
        bones.clear();
        String name = string(data, "name");
        var rows = array(data, "states", 16);
        var indices = new HashMap<String, Integer>();
        for (var row : rows) {
            String id = string(object(row, STATE), "name");
            if (indices.put(id, indices.size()) != null) throw invalid("duplicate state " + id);
        }
        var initial = indices.get(string(data, "initial"));
        if (initial == null) throw invalid(name + ".initial");
        var states = new ArrayList<State>();
        for (var entry : rows) {
            var row = entry.getAsJsonObject();
            String id = string(row, "name");
            String clip = row.has("clip") ? string(row, "clip") : "";
            var edges = new ArrayList<Edge>();
            for (var value : array(row, "transitions", 8)) {
                if (--remainingEdges < 0) throw invalid("too many transitions");
                var edge = object(value, EDGE);
                var target = indices.get(string(edge, "to"));
                if (target == null) throw invalid(name + "." + id + ".to");
                int delay = number(edge, "after_ticks", 1, 1200, 0);
                if (delay == 0 && !edge.has("when")) throw invalid(name + "." + id + ".when");
                var test = edge.has("when") ? condition(string(edge, "when")) : ALWAYS;
                edges.add(new Edge(target, delay, test));
            }
            states.add(new State(id, clip, clip.isEmpty() ? PlayerControllers.EMPTY : clip(clip),
                number(row, "blend_ticks", 0, 20, 0), List.copyOf(edges)));
        }
        return new Graph(name, initial, List.copyOf(states));
    }

    private AnimationClip clip(String name) {
        var clip = clips.get(name);
        if (clip == null || clip.bones().isEmpty() || !clip.cues().isEmpty()) throw invalid("clip " + name);
        for (var entry : clip.bones().entrySet()) {
            var bone = entry.getKey();
            var channels = entry.getValue();
            bones.add(bone);
            boolean keyed = channels.rotation().defined() || channels.position().defined() || channels.scale().defined();
            if (!keyed || bones.size() > 64 || !hasBone.test(bone) || channels.visible() != null
                || channels.rotation().global() || channels.rotation().quaternion()) {
                throw invalid("unsupported track " + name + "." + bone);
            }
        }
        return clip;
    }

    // Only named boolean signals, unary !, && and ||. No Molang writes, arbitrary calls or loops.
    static Condition condition(String expression) {
        if (expression.length() > 128) throw invalid("condition length");
        var terms = new ArrayList<Term>();
        int budget = 8;
        for (String group : expression.split("\\|\\|", -1)) {
            long required = 0, forbidden = 0;
            for (String literal : group.split("&&", -1)) {
                if (--budget < 0) throw invalid("condition length");
                String token = literal.strip();
                boolean negate = token.startsWith("!");
                long mask = PlayerSignals.flag(negate ? token.substring(1).strip() : token);
                if (negate) forbidden |= mask;
                else required |= mask;
            }
            if ((required & forbidden) != 0) throw invalid("contradictory condition");
            terms.add(new Term(required, forbidden));
        }
        return new Condition(List.copyOf(terms));
    }

    private static JsonObject object(JsonElement value, Set<String> keys) {
        if (!value.isJsonObject()) throw invalid("expected object");
        var row = value.getAsJsonObject();
        for (var key : row.keySet()) if (!keys.contains(key)) throw invalid("unknown field " + key);
        return row;
    }

    private static JsonArray array(JsonObject data, String key, int limit) {
        if (!data.has(key)) return new JsonArray();
        var value = data.get(key);
        if (!value.isJsonArray() || value.getAsJsonArray().size() > limit) throw invalid(key);
        return value.getAsJsonArray();
    }

    private static String string(JsonObject data, String key) {
        var value = data.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) throw invalid(key);
        String s = value.getAsString();
        if (s.isBlank() || s.length() > 128 || !s.equals(s.strip()) || s.codePoints().anyMatch(Character::isISOControl)) {
            throw invalid(key);
        }
        return s;
    }

    private static int number(JsonObject data, String key, int min, int max, int fallback) {
        if (!data.has(key)) return fallback;
        var value = data.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw invalid(key);
        if (value.getAsString().length() > 32) throw invalid(key);
        try {
            int n = value.getAsBigDecimal().intValueExact();
            if (n >= min && n <= max) return n;
        } catch (NumberFormatException | ArithmeticException ignored) {
            // Report the field instead of a low-level conversion error.
        }
        throw invalid(key);
    }

    private static IllegalArgumentException invalid(String field) {
        return new IllegalArgumentException("Invalid controller " + field);
    }
}
