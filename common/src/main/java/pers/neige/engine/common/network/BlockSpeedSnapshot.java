package pers.neige.engine.common.network;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtList;
import pers.neige.engine.common.nbt.NbtTag;
import static pers.neige.engine.common.network.BlockWire.value;

/** Complete mining targets in one visible chunk. No model IDs, permissions or speed multipliers are disclosed. */
public record BlockSpeedSnapshot(@NonNull String dimension, int chunkX, int chunkZ, long sequence,
                                 @NonNull List<Entry> entries) {
    public static final int MAX_ENTRIES = 128;

    public BlockSpeedSnapshot {
        if (!validDimension(dimension) || !BlockWire.validChunk(chunkX, chunkZ)
            || sequence <= 0 || entries.size() > MAX_ENTRIES) throw new IllegalArgumentException("Invalid speed snapshot");
        entries = List.copyOf(entries);
        for (val entry : entries) {
            if ((entry.x >> 4) != chunkX || (entry.z >> 4) != chunkZ) {
                throw new IllegalArgumentException("Mining target in another chunk");
            }
        }
        if (entries.size() > 1) {
            val positions = new HashSet<Integer>(entries.size() * 4 / 3 + 1);
            val instances = new HashSet<UUID>(entries.size() * 4 / 3 + 1);
            for (val entry : entries) {
                int local = entry.y << 8 | (entry.z & 15) << 4 | (entry.x & 15);
                if (!positions.add(local) || !instances.add(entry.instanceId)) {
                    throw new IllegalArgumentException("Duplicate mining target or instance");
                }
            }
        }
    }

    /** Keep room for the envelope and revision when echoing this ASCII dimension in a 32,767-byte client packet. */
    public static boolean validDimension(@Nullable String dimension) {
        return BlockWire.validDimension(dimension, 32_000);
    }

    public record Entry(int x, int y, int z, @NonNull UUID instanceId) {
        public Entry {
            if (!BlockWire.validPosition(x, y, z)) throw new IllegalArgumentException("Invalid mining target");
        }
    }

    public @NonNull NbtCompound data() {
        val list = new NbtList();
        for (val entry : entries) {
            list.addTag(NbtTag.compound(BlockWire.position(entry.x, entry.y, entry.z, entry.instanceId)));
        }
        return new NbtCompound().putString("dimension", dimension).putInt("chunk-x", chunkX).putInt("chunk-z", chunkZ)
            .putLong("sequence", sequence).putList("entries", list);
    }

    /** Reject the entire snapshot on any invalid entry. The receiver verifies revision and ordering. */
    public static @Nullable BlockSpeedSnapshot read(@NonNull NbtCompound data, @NonNull String dimension) {
        val list = data.getList("entries");
        if (list == null || list.size() > MAX_ENTRIES || !BlockWire.fields(data, 5)
            || !dimension.equals(value(data, "dimension"))
            || !(value(data, "chunk-x") instanceof Integer cx) || !(value(data, "chunk-z") instanceof Integer cz)
            || !(value(data, "sequence") instanceof Long sequence)) return null;
        val entries = new ArrayList<Entry>(list.size());
        try {
            for (val tag : list.values()) {
                if (!(tag.value() instanceof NbtCompound item) || item.values().size() != 5
                    || !(value(item, "x") instanceof Integer x) || !(value(item, "y") instanceof Integer y)
                    || !(value(item, "z") instanceof Integer z) || !(value(item, "instance-msb") instanceof Long msb)
                    || !(value(item, "instance-lsb") instanceof Long lsb)) return null;
                entries.add(new Entry(x, y, z, new UUID(msb, lsb)));
            }
            return new BlockSpeedSnapshot(dimension, cx, cz, sequence, entries);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
