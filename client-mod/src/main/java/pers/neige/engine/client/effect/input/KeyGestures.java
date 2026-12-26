package pers.neige.engine.client.effect.input;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Only configured input codes are retained, and history never crosses a GUI or server session. */
public final class KeyGestures {
    public record Trigger(@NonNull String id, int mods, int @NonNull [] chord, int @NonNull [] steps, int window) {
        public boolean releasedBy(int code) {
            if (steps[steps.length - 1] == code) return true;
            for (int key : chord) if (key == code) return true;
            return false;
        }
    }

    private final @NonNull Map<Integer, List<Trigger>> endings = new HashMap<>();
    private final @NonNull Set<Integer> watched = new HashSet<>();
    private final @NonNull Set<Integer> sequenceKeys = new HashSet<>();
    private final @NonNull Set<Integer> down = new HashSet<>();
    private final int @NonNull [] history = new int[16];
    private final long @NonNull [] times = new long[16];
    private int size;
    private int window;

    public KeyGestures(@NonNull KeyProfile profile, @NonNull ToIntFunction<String> code) {
        profile.entries.forEach((id, entry) -> {
            val steps = Arrays.stream(profile.current(id).split(" ")).mapToInt(code).toArray();
            val chord = entry.chord().stream().mapToInt(code).toArray();
            for (int key : chord) watched.add(key);
            for (int key : steps) {
                watched.add(key);
                if (steps.length > 1) sequenceKeys.add(key);
            }
            window = Math.max(window, entry.window());
            endings.computeIfAbsent(steps[steps.length - 1], ignored -> new ArrayList<>())
                .add(new Trigger(id, entry.mods(), chord, steps, entry.window()));
        });
        val order = Comparator.comparingInt((Trigger rule) -> rule.steps.length)
            .thenComparingInt(rule -> rule.chord.length).thenComparingInt(Trigger::mods).reversed();
        endings.values().forEach(list -> list.sort(order));
    }

    /** UI buttons may reuse one configured action without touching the physical key history. */
    public @Nullable Trigger button(@NonNull String id) {
        for (var list : endings.values()) for (var trigger : list) if (trigger.id().equals(id)) return trigger;
        return null;
    }

    public @Nullable Trigger press(int key, int modifiers, long tick) {
        if (!watched.contains(key)) {
            size = 0;
            return null;
        }
        if (!down.add(key)) return null;
        expire(tick);
        if (!sequenceKeys.contains(key)) size = 0;
        else {
            if (size == history.length) discard(1);
            history[size] = key;
            times[size++] = tick;
        }
        val choices = endings.get(key);
        if (choices == null) return null;
        for (val rule : choices) {
            if (rule.mods != 0 && rule.mods != (modifiers & 15)) continue;
            if (!matches(rule, tick)) continue;
            if (rule.steps.length > 1) size = 0;
            return rule;
        }
        return null;
    }

    private boolean matches(@NonNull Trigger rule, long tick) {
        for (int key : rule.chord) if (!down.contains(key)) return false;
        if (rule.steps.length == 1) return true;
        int start = size - rule.steps.length;
        if (start < 0 || tick - times[start] > rule.window) return false;
        for (int i = 0; i < rule.steps.length; i++) if (history[start + i] != rule.steps[i]) return false;
        return true;
    }

    public void release(int key) { down.remove(key); }

    public void expire(long tick) {
        int count = 0;
        while (count < size && tick - times[count] > window) count++;
        if (count > 0) discard(count);
    }

    private void discard(int count) {
        size -= count;
        System.arraycopy(history, count, history, 0, size);
        System.arraycopy(times, count, times, 0, size);
    }

    public int buffered() { return size; }

    public void clear() {
        down.clear();
        size = 0;
    }
}
