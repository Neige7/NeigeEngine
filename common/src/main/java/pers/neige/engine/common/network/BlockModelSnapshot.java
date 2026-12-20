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

/** Immutable, complete state for one visible chunk. An empty list clears its automatic models. */
public record BlockModelSnapshot(@NonNull String dimension, int chunkX, int chunkZ, long sequence,
                                 @NonNull List<Entry> entries) {
    public static final int MAX_ENTRIES = 128;

    /** Reject invalid data before it can be sent as a partial update. */
    public BlockModelSnapshot {
        if (!BlockWire.validDimension(dimension, Short.MAX_VALUE)
            || !validChunk(chunkX, chunkZ)
            || sequence <= 0 || entries.size() > MAX_ENTRIES) throw new IllegalArgumentException("Invalid block snapshot");
        entries = List.copyOf(entries);
        for (val entry : entries) {
            if ((entry.x >> 4) != chunkX || (entry.z >> 4) != chunkZ) {
                throw new IllegalArgumentException("Block in another chunk");
            }
        }
        if (entries.size() > 1) {
            val positions = new HashSet<Integer>(entries.size() * 4 / 3 + 1);
            val instances = new HashSet<UUID>(entries.size() * 4 / 3 + 1);
            for (val entry : entries) {
                int local = entry.y << 8 | (entry.z & 15) << 4 | (entry.x & 15);
                if (!positions.add(local) || !instances.add(entry.instanceId)) {
                    throw new IllegalArgumentException("Duplicate block position or instance");
                }
            }
        }
    }

    /** Packet bounds also apply to empty withdrawals at the outer edge of the world. */
    public static boolean validChunk(int chunkX, int chunkZ) {
        return BlockWire.validChunk(chunkX, chunkZ);
    }

    /** Absolute coordinates. The caller also checks the current world's actual build height. */
    public record Entry(int x, int y, int z, @NonNull UUID instanceId, @NonNull String model, boolean replace) {
        public Entry {
            if (!BlockWire.validPosition(x, y, z) || !validModel(model)) throw new IllegalArgumentException("Invalid block model");
        }
    }

    /** Same constraints for configuration, outgoing snapshots and incoming model references. */
    public static boolean validModel(@Nullable String model) {
        if (model == null || model.isEmpty() || model.length() > 128 || "restore".equals(model)) return false;
        for (int i = 0; i < model.length();) {
            int c = model.codePointAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isISOControl(c)
                || c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE) return false;
            i += Character.charCount(c);
        }
        return true;
    }

    /** New payload for each send. The session owner adds its revision. */
    public @NonNull NbtCompound data() {
        val list = new NbtList();
        for (val entry : entries) {
            list.addTag(NbtTag.compound(BlockWire.position(entry.x, entry.y, entry.z, entry.instanceId)
                .putString("model", entry.model).putBoolean("replace", entry.replace)));
        }
        return new NbtCompound().putString("dimension", dimension).putInt("chunk-x", chunkX).putInt("chunk-z", chunkZ)
            .putLong("sequence", sequence).putList("entries", list);
    }

    /** Returns null for an invalid snapshot. The receiver checks revision and ordering in its own session. */
    public static @Nullable BlockModelSnapshot read(@NonNull NbtCompound data, @NonNull String dimension) {
        val list = data.getList("entries");
        if (list == null || list.size() > MAX_ENTRIES || !dimension.equals(value(data, "dimension"))
            || !(value(data, "chunk-x") instanceof Integer cx) || !(value(data, "chunk-z") instanceof Integer cz)
            || !(value(data, "sequence") instanceof Long sequence)) return null;
        val entries = new ArrayList<Entry>(list.size());
        try {
            for (val tag : list.values()) {
                if (!(tag.value() instanceof NbtCompound item) || !(value(item, "x") instanceof Integer x)
                    || !(value(item, "y") instanceof Integer y) || !(value(item, "z") instanceof Integer z)
                    || !(value(item, "instance-msb") instanceof Long msb) || !(value(item, "instance-lsb") instanceof Long lsb)
                    || !(value(item, "model") instanceof String model) || !(value(item, "replace") instanceof Byte replace)
                    || (replace != 0 && replace != 1)) return null;
                entries.add(new Entry(x, y, z, new UUID(msb, lsb), model, replace == 1));
            }
            return new BlockModelSnapshot(dimension, cx, cz, sequence, entries);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
