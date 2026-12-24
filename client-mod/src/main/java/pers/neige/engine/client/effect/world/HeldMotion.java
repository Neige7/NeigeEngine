package pers.neige.engine.client.effect.world;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Opt-in held model tracks. Capture the selected clip and phase before submitting geometry.
 * The same ModelView can be drawn for two owners, an inventory and a dropped item in one frame.
 */
public final class HeldMotion {
    private HeldMotion() {}

    private static final Map<Key, State> ACTIVE = new HashMap<>();
    private static Object level;

    private record Key(int id, String channel) {}
    private static final class State {
        UUID owner;
        Clip motion, carry;
        long marked;
    }
    private record Clip(String name, long start) {}
    record Frame(ModelView model, float seconds) {}

    public static void clear() {
        ACTIVE.clear();
        level = null;
    }

    private static void sync(Minecraft mc) {
        if (level != mc.level) {
            ACTIVE.clear();
            level = mc.level;
        }
    }

    /** Use on the game thread. A temporary motion takes precedence over a carry loop. */
    public static void update(int id, String channel, String name, boolean carry, boolean playing) {
        var mc = Minecraft.getInstance();
        sync(mc);
        if (level == null || id < 0 || channel.isEmpty() || channel.length() > 64
                || name.isEmpty() || name.length() > 96) return;
        var key = new Key(id, channel);
        var entity = mc.level.getEntity(id);
        var state = ACTIVE.get(key);
        if (state != null && entity != null && state.owner != null && !entity.getUUID().equals(state.owner)) {
            ACTIVE.remove(key);
            state = null;
        }
        if (state == null) {
            if (!playing || ACTIVE.size() >= 512) return;
            state = new State();
            ACTIVE.put(key, state);
        }
        if (entity != null) state.owner = entity.getUUID();
        long now = System.nanoTime();
        Clip old = carry ? state.carry : state.motion;
        if (!playing && (old == null || !name.equals(old.name()))) return;
        Clip next = playing ? new Clip(name, now) : null;
        if (carry) state.carry = next;
        else state.motion = next;
        state.marked = now;
        if (state.motion == null && state.carry == null) ACTIVE.remove(key);
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        sync(mc);
        if (level == null || ACTIVE.isEmpty()) return;
        long now = System.nanoTime();
        ACTIVE.entrySet().removeIf(entry -> {
            var entity = mc.level.getEntity(entry.getKey().id());
            var state = entry.getValue();
            if (entity == null || entity.isRemoved()) return state.owner != null || now - state.marked > 2_000_000_000L;
            if (state.owner == null) state.owner = entity.getUUID();
            return !state.owner.equals(entity.getUUID());
        });
    }

    static @Nullable Frame sample(@Nullable Entity actor, ModelView model) {
        if (actor == null || model.track.isEmpty() || ACTIVE.isEmpty() || actor.level() != level) return null;
        var state = ACTIVE.get(new Key(actor.getId(), model.track));
        if (state == null || (state.owner != null && !actor.getUUID().equals(state.owner))) return null;
        Clip active = state.motion != null ? state.motion : state.carry;
        if (active == null) return null;
        var selected = model.withClip(active.name());
        if (selected == null) return null;
        return new Frame(selected, Math.max(0f, (System.nanoTime() - active.start()) / 1_000_000_000f));
    }
}
