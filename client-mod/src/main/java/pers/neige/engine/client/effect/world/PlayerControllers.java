package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.Molang;

/** A model owns the compiled graphs. State, clocks, input and pending requests belong to one actor. */
final class PlayerControllers {
    static final String STOP = "";
    static final AnimationClip EMPTY = new AnimationClip(.05f, false, Map.of());

    record Term(long required, long forbidden) {}
    record Condition(List<Term> choices) {
        boolean matches(long flags) {
            for (int i = 0; i < choices.size(); i++) {
                var term = choices.get(i);
                if ((flags & term.required) == term.required && (flags & term.forbidden) == 0) return true;
            }
            return false;
        }
    }
    record Edge(int to, int delay, Condition when) {}
    record State(String name, String clip, AnimationClip animation, int blend, List<Edge> edges) {}
    record Graph(String name, int initial, List<State> states) {}
    record Emote(String name, AnimationClip animation, int duration, int blend, Condition cancel) {}
    record Profile(List<Graph> graphs, Map<String, Emote> emotes) {}

    static Profile read(JsonObject data, Map<String, AnimationClip> clips) {
        return ControllerParser.read(data, clips, name -> true);
    }

    /** Freeze only the outgoing local channels. Unauthored channels still follow the live lower layer. */
    private static final class Track {
        private String name = "";
        private AnimationClip clip = EMPTY;
        private int start, fade;
        private @Nullable Map<String, BoneBlend.Pose> from;

        @Nullable BoneBlend blend(float age) {
            return from == null || age - start >= fade ? null : new BoneBlend(from, (age - start) / fade);
        }

        void set(String next, AnimationClip animation, int age, int ticks,
                 Molang.@Nullable Query query, Molang.@Nullable Variables variables) {
            if (ticks > 0) {
                var previous = blend(age);
                if (clip == EMPTY && previous == null) from = Map.of();
                else {
                    var context = query != null && variables != null ? new Molang.Context(query, variables) : null;
                    from = BoneBlend.capture(clip, clip.time((age - start) / 20f), previous, context);
                }
            } else from = null;
            start = age;
            fade = ticks;
            name = next;
            clip = animation;
        }

        void expire(int age) {
            if (age - start >= fade) from = null;
        }

        void sample(List<PlayerMotion.Sample> out, float age) {
            var transition = blend(age);
            if (clip == EMPTY && (transition == null || from.isEmpty())) return;
            out.add(new PlayerMotion.Sample(name, clip, clip.time((age - start) / 20f), 1,
                PlayerMotion.Mode.OVERRIDE, 0, null, transition));
        }
    }

    private static final class Cursor {
        final Graph graph;
        final Track track = new Track();
        State state;

        Cursor(Graph graph) {
            this.graph = graph;
            state = graph.states.get(graph.initial);
        }

        void start(int age) {
            state = graph.states.get(graph.initial);
            track.set(state.clip, state.animation, age, 0, null, null);
        }

        void advance(int age, long flags, Molang.@Nullable Query query, Molang.@Nullable Variables variables) {
            track.expire(age);
            for (int i = 0; i < state.edges.size(); i++) {
                var edge = state.edges.get(i);
                if (age - track.start < edge.delay || !edge.when.matches(flags)) continue;
                state = graph.states.get(edge.to);
                track.set(state.clip, state.animation, age, state.blend, query, variables);
                return; // Ordered first match, no recursive chaining or same-tick loop.
            }
        }
    }

    private final Map<String, Emote> emotes;
    private final Cursor[] cursors;
    private final Track wheel = new Track();
    private @Nullable Emote playing;
    private @Nullable String pending;
    private int lastTick = -1;
    private long flags;

    PlayerControllers(Profile profile) {
        emotes = profile.emotes;
        cursors = profile.graphs.stream().map(Cursor::new).toArray(Cursor[]::new);
    }

    // Keep at most the last registered request of a tick. Ordinary animations have a separate command.
    boolean request(String name, boolean manual) {
        if (emotes.isEmpty() || !STOP.equals(name) && !emotes.containsKey(name)) return false;
        // A registered wheel command must never replace a manual base clip or queue behind it.
        if (!manual) pending = name;
        return true;
    }

    void reset() {
        lastTick = -1;
        flags = 0;
        pending = null;
        playing = null;
        wheel.set("", EMPTY, 0, 0, null, null);
        for (var cursor : cursors) cursor.start(0);
    }

    void advance(int age, long flags) { advance(age, flags, null, null); }

    void advance(int age, long flags, Molang.@Nullable Query query, Molang.@Nullable Variables variables) {
        if (age == lastTick) return;
        if (lastTick < 0) for (var cursor : cursors) cursor.start(age);
        lastTick = age;
        this.flags = flags;
        for (var cursor : cursors) cursor.advance(age, flags, query, variables);
        wheel.expire(age);
        var next = pending == null ? playing : emotes.get(pending);
        if (next != null && (next.cancel.matches(flags) || pending == null && age - wheel.start >= next.duration)) {
            next = null;
        }
        if (next != playing || pending != null && next != null) {
            if (next == null) wheel.set("", EMPTY, age, playing.blend, query, variables);
            else wheel.set(next.name, next.animation, age, next.blend, query, variables);
            playing = next;
        }
        pending = null;
    }

    void sample(List<PlayerMotion.Sample> out, float age) {
        if (lastTick < 0) return;
        wheel.sample(out, age);
        for (var cursor : cursors) cursor.track.sample(out, age);
    }

    void describe(JsonObject data) {
        var current = new JsonObject();
        for (var cursor : cursors) current.addProperty(cursor.graph.name, cursor.state.name);
        data.add("player-controllers", current);
        data.add("player-signals", PlayerSignals.describe(flags));
        data.addProperty("player-emote", playing == null ? "" : playing.name);
    }
}
