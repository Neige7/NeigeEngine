package pers.neige.engine.client.effect.block;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.network.BlockModelSnapshot;
import pers.neige.engine.common.network.BlockModelSnapshot.Entry;

/** Client-thread registrations. The owner is the actual loaded chunk, never just its coordinates. */
public final class BlockModelIndex<C> {
    public static final int MAX_INSTANCES = 128;
    public static final int MAX_CANDIDATES = 4096;
    private static final int MAX_SEQUENCES = 8192;

    private record Key(@NonNull String dimension, int x, int z) {}
    private record Group<C>(@NonNull C owner, @NonNull List<Entry> entries) {}

    public record Match<C>(@NonNull C owner, @NonNull Entry entry, long distance) implements Comparable<Match<C>> {
        public boolean sameDisplay(@NonNull Match<C> other) {
            return owner == other.owner && entry.equals(other.entry);
        }

        @Override public int compareTo(@NonNull Match<C> other) {
            int result = Long.compare(distance, other.distance);
            if (result == 0) result = Integer.compare(entry.x(), other.entry.x());
            if (result == 0) result = Integer.compare(entry.y(), other.entry.y());
            return result == 0 ? Integer.compare(entry.z(), other.entry.z()) : result;
        }
    }

    private final @NonNull Map<Key, Group<C>> groups = new HashMap<>();
    private final @NonNull LinkedHashMap<Key, Long> sequences = new LinkedHashMap<>();
    private final @NonNull Set<Entry> failed = new HashSet<>();
    private long discardedSequence;
    private int size, previousSlots, lastX, lastY, lastZ, retry, movementDelay, ownerTicks;
    private boolean dirty;

    /** A mob can reclaim automatic block slots. Blocks never compete for mob or manual slots. */
    public static int available(boolean living, int occupied, int automaticMobs, int automaticBlocks) {
        return MAX_INSTANCES - occupied + automaticBlocks + (living ? automaticMobs : 0);
    }

    public boolean accept(@NonNull BlockModelSnapshot packet, @Nullable C owner) {
        val key = new Key(packet.dimension(), packet.chunkX(), packet.chunkZ());
        if (packet.sequence() <= sequences.getOrDefault(key, discardedSequence)) return false;
        sequences.putLast(key, packet.sequence());
        // Retain empty and unloaded versions without pinning a chunk or evicting a live version.
        while (sequences.size() > MAX_SEQUENCES) {
            val old = sequences.pollFirstEntry();
            if (groups.containsKey(old.getKey())) sequences.putLast(old.getKey(), old.getValue());
            // The server allocates globally increasing sequences. Known chunks can still arrive out of order.
            else discardedSequence = Math.max(discardedSequence, old.getValue());
        }
        val previous = groups.get(key);
        if (previous != null && previous.owner == owner && previous.entries.equals(packet.entries())) return true;
        discard(groups.remove(key));
        if (owner == null || packet.entries().isEmpty()) return true;
        // Overflow is a complete withdrawal of this chunk. Never publish half of a snapshot.
        if (size + packet.entries().size() > MAX_CANDIDATES) return false;
        groups.put(key, new Group<>(owner, packet.entries()));
        size += packet.entries().size();
        dirty = true;
        return true;
    }

    public void unload(@NonNull String dimension, int x, int z, @NonNull C owner) {
        val key = new Key(dimension, x, z);
        val group = groups.get(key);
        if (group != null && group.owner == owner) discard(groups.remove(key));
    }

    // The client cache may replace its storage on a view-distance change without a chunk unload event.
    public void checkOwners(@NonNull Predicate<C> loaded) {
        if (groups.isEmpty() || ++ownerTicks < 20) return;
        ownerTicks = 0;
        groups.values().removeIf(group -> {
            if (loaded.test(group.owner)) return false;
            discard(group);
            return true;
        });
    }

    private void discard(@Nullable Group<C> previous) {
        if (previous == null) return;
        size -= previous.entries.size();
        if (!failed.isEmpty()) previous.entries.forEach(failed::remove);
        dirty = true;
    }

    public void stop() {
        groups.clear();
        failed.clear();
        size = retry = previousSlots = movementDelay = ownerTicks = 0;
        dirty = false;
    }

    public void resetSequences() { sequences.clear(); discardedSequence = 0; }

    public void refresh() { failed.clear(); dirty = true; }
    public void reject(@NonNull Entry entry) { failed.add(entry); dirty = true; }
    public void changed() { dirty = true; }
    public boolean active() { return dirty || size > 0; }

    // A predicted break may temporarily show air even when the server rejects it.
    public void awaitStone() { retry = 4; }

    /** Null means the current winners stay in place. An empty list explicitly withdraws all of them. */
    public @Nullable List<Match<C>> select(int slots, int x, int y, int z, @NonNull BiPredicate<C, Entry> eligible) {
        slots = Math.clamp(slots, 0, MAX_INSTANCES);
        if (movementDelay > 0) movementDelay--;
        boolean moved = movementDelay == 0 && slots > 0 && size > slots && (lastX != x || lastY != y || lastZ != z);
        if (!dirty && slots == previousSlots && !moved && (retry == 0 || --retry > 0)) return null;
        lastX = x;
        lastY = y;
        lastZ = z;
        previousSlots = slots;
        movementDelay = 4;
        retry = 0;
        dirty = false;
        if (slots == 0 || size == 0) return List.of();
        val winners = new TreeSet<Match<C>>();
        for (val group : groups.values()) {
            for (val entry : group.entries) {
                long dx = entry.x() - x, dy = entry.y() - y, dz = entry.z() - z;
                long distance = dx * dx + dy * dy + dz * dz;
                if (winners.size() == slots && distance > winners.last().distance) continue;
                if (failed.contains(entry) || !eligible.test(group.owner, entry)) continue;
                winners.add(new Match<>(group.owner, entry, distance));
                if (winners.size() > slots) winners.pollLast();
            }
        }
        return List.copyOf(winners);
    }
}
