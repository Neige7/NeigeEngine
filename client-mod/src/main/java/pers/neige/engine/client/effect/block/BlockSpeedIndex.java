package pers.neige.engine.client.effect.block;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.network.BlockSpeedSnapshot;

/** One speed list per actual client chunk. Visual model slots never affect mining. */
final class BlockSpeedIndex<C> {
    private record Key(@NonNull String dimension, int x, int z) {}
    private record Group<C>(@NonNull C owner, @NonNull BlockSpeedSnapshot snapshot) {}

    private final @NonNull Map<Key, Group<C>> live = new HashMap<>();
    private final @NonNull LinkedHashMap<Key, Long> withdrawn = new LinkedHashMap<>();
    private long discarded;
    private int count, ticks;

    int size() { return count; }

    boolean accept(@NonNull BlockSpeedSnapshot packet, @Nullable C owner) {
        val key = new Key(packet.dimension(), packet.chunkX(), packet.chunkZ());
        val old = live.get(key);
        if (packet.sequence() <= (old == null ? withdrawn.getOrDefault(key, discarded) : old.snapshot.sequence())) {
            return false;
        }
        if (old != null) count -= old.snapshot.entries().size();
        if (owner == null || packet.entries().isEmpty()) {
            live.remove(key);
            remember(key, packet.sequence());
        } else {
            withdrawn.remove(key);
            live.put(key, new Group<>(owner, packet));
            count += packet.entries().size();
        }
        return true;
    }

    private void remember(@NonNull Key key, long sequence) {
        withdrawn.putLast(key, sequence);
        // The server uses one increasing counter, but deliveries for known chunks can cross.
        if (withdrawn.size() > 8192) discarded = Math.max(discarded, withdrawn.pollFirstEntry().getValue());
    }

    @Nullable UUID find(@NonNull String dimension, int x, int y, int z, @NonNull C owner) {
        val group = live.get(new Key(dimension, x >> 4, z >> 4));
        if (group == null || group.owner != owner) return null;
        for (val entry : group.snapshot.entries()) {
            if (x == entry.x() && y == entry.y() && z == entry.z()) return entry.instanceId();
        }
        return null;
    }

    void unload(@NonNull String dimension, int x, int z, @NonNull C owner) {
        val key = new Key(dimension, x, z);
        val group = live.get(key);
        if (group == null || group.owner != owner) return;
        live.remove(key);
        remove(key, group);
    }

    // A client view-distance resize can discard chunks without posting an unload event.
    void checkOwners(@NonNull Predicate<C> loaded) {
        if (live.isEmpty() || ++ticks < 20) return;
        ticks = 0;
        live.entrySet().removeIf(entry -> {
            if (loaded.test(entry.getValue().owner)) return false;
            remove(entry.getKey(), entry.getValue());
            return true;
        });
    }

    private void remove(@NonNull Key key, @NonNull Group<C> group) {
        remember(key, group.snapshot.sequence());
        count -= group.snapshot.entries().size();
    }

    void clear(boolean newRevision) {
        if (newRevision) {
            withdrawn.clear();
            discarded = 0;
        } else live.forEach(this::remove);
        live.clear();
        ticks = count = 0;
    }
}
