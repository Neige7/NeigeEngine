package pers.neige.engine.effect.block;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.effect.block.CustomBlockStore.Cell;
import pers.neige.engine.effect.block.CustomBlockStore.Entry;
import pers.neige.engine.effect.block.CustomBlockStore.InvalidEntryException;
import pers.neige.engine.effect.block.CustomBlockStore.Placement;

/** Only the owning region accesses each page. No Bukkit handles survive the call. */
@RequiredArgsConstructor
final class CustomBlockIndex {
    record Key(@NonNull UUID world, int x, int z) {}
    private record Position(int x, int y, int z) {}
    private static final @NonNull Comparator<Position> ORDER = Comparator.comparingInt(Position::x)
        .thenComparingInt(Position::y).thenComparingInt(Position::z);
    private final @NonNull Map<Key, Page> pages = new ConcurrentHashMap<>();
    private final @NonNull Consumer<Key> unreadableKeys;

    static final class Page {
        private boolean pending;
        private boolean unreadable;
        private @Nullable Map<Position, Placement> entries;
        private @Nullable List<Placement> ordered;

        private void update(int x, int y, int z, @Nullable Entry entry) {
            if (entries == null || unreadable) return;
            val position = new Position(x, y, z);
            if (entry == null) entries.remove(position);
            else entries.put(position, new Placement(x, y, z, entry.definitionId(), entry.instanceId()));
            ordered = null;
        }

        private void read(@NonNull Key chunk, @NonNull PersistentDataContainer data, int minY, int maxY) {
            final Set<NamespacedKey> keys;
            try {
                keys = data.getKeys();
            } catch (IllegalArgumentException invalidKey) {
                // A malformed foreign key can invalidate the entire enumeration. Do not expose it or retry per viewer.
                unreadable = true;
                entries = Map.of();
                return;
            }
            val scanned = new TreeMap<Position, Placement>(ORDER);
            for (val key : keys) {
                if (!key.getNamespace().equals("neigeengine") || !key.getKey().startsWith(CustomBlockStore.PREFIX)) continue;
                val parts = key.getKey().substring(CustomBlockStore.PREFIX.length()).split("/", 4);
                if (parts.length != 3) continue;
                try {
                    int x = Integer.parseInt(parts[0]);
                    int y = Integer.parseInt(parts[1]);
                    int z = Integer.parseInt(parts[2]);
                    // Round-trip rejects local coordinates outside 0..15, aliases and signed zero.
                    if (y < minY || y >= maxY || !key.equals(CustomBlockStore.key(x, y, z))) continue;
                    val entry = new Cell(data, key).read();
                    if (entry == null) continue;
                    x |= chunk.x() << 4;
                    z |= chunk.z() << 4;
                    scanned.put(new Position(x, y, z), new Placement(x, y, z, entry.definitionId(), entry.instanceId()));
                } catch (NumberFormatException | InvalidEntryException ignored) {
                    // Never remove or display malformed markers. The protection path still checks the PDC.
                }
            }
            entries = scanned;
        }
    }

    @NonNull List<Placement> snapshot(@NonNull Key chunk, @NonNull PersistentDataContainer data, int minY, int maxY) {
        if (data.isEmpty()) return List.of();
        val page = pages.computeIfAbsent(chunk, ignored -> new Page());
        if (page.entries == null) {
            page.read(chunk, data, minY, maxY);
            if (page.unreadable) unreadableKeys.accept(chunk);
        }
        if (page.ordered == null) page.ordered = List.copyOf(page.entries.values());
        return page.ordered;
    }

    /** A non-null return reserves the sole next-tick notification for this loaded chunk. */
    @Nullable Page changed(@NonNull Key chunk, int x, int y, int z, @Nullable Entry entry) {
        val page = pages.computeIfAbsent(chunk, ignored -> new Page());
        page.update(x, y, z, entry);
        if (page.pending) return null;
        page.pending = true;
        return page;
    }

    boolean drain(@NonNull Key chunk, @NonNull Page expected) {
        if (pages.get(chunk) != expected || !expected.pending) return false;
        expected.pending = false;
        if (expected.entries == null) pages.remove(chunk, expected);
        return true;
    }

    void unload(@NonNull Key chunk) {
        pages.remove(chunk);
    }

    void unloadWorld(@NonNull UUID world) {
        pages.keySet().removeIf(key -> key.world().equals(world));
    }
}
