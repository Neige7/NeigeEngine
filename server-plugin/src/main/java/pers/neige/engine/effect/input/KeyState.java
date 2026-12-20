package pers.neige.engine.effect.input;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;

/** Accessed only on the owning player's thread. */
public final class KeyState {
    private final @NonNull Map<String, Long> presses = new HashMap<>();
    private final @NonNull Set<String> held = new HashSet<>();

    static int modifiers(@NonNull Iterable<String> names) {
        int mask = 0;
        for (val name : names) {
            int bit = switch (name.toLowerCase(java.util.Locale.ROOT)) {
                case "shift" -> 1;
                case "control" -> 2;
                case "alt" -> 4;
                case "super" -> 8;
                default -> throw new IllegalArgumentException("Unknown modifier");
            };
            if ((mask & bit) != 0) throw new IllegalArgumentException("Duplicate modifier");
            mask |= bit;
        }
        return mask;
    }

    public boolean accept(@NonNull String id, boolean down, long now, long cooldown) {
        if (!down) return held.remove(id);
        val last = presses.get(id);
        if (held.contains(id) || last != null && now - last < cooldown) return false;
        presses.put(id, now);
        held.add(id);
        return true;
    }
}
