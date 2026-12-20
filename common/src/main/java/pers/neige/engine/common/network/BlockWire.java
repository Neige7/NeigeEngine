package pers.neige.engine.common.network;

import java.util.UUID;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/** Shared geometry and strict tag access for block snapshots and mining messages. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BlockWire {
    private static final @NonNull Pattern DIMENSION = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");

    static boolean validDimension(@Nullable String dimension, int maxLength) {
        return dimension != null && dimension.length() <= maxLength && DIMENSION.matcher(dimension).matches();
    }

    static boolean validChunk(int x, int z) {
        return x >= -1_875_000 && x < 1_875_000 && z >= -1_875_000 && z < 1_875_000;
    }

    static boolean validPosition(int x, int y, int z) {
        // DimensionType reserves 32 of the 4096 values available to BlockPos's packed Y.
        return validChunk(x >> 4, z >> 4) && y >= -2032 && y < 2032;
    }

    static @NonNull NbtCompound position(int x, int y, int z, @NonNull UUID id) {
        return new NbtCompound().putInt("x", x).putInt("y", y).putInt("z", z)
            .putLong("instance-msb", id.getMostSignificantBits()).putLong("instance-lsb", id.getLeastSignificantBits());
    }

    // The convenience getters coerce numeric and text tags, which would turn malformed packets into edits.
    static @Nullable Object value(@NonNull NbtCompound data, @NonNull String field) {
        val tag = data.get(field);
        return tag == null ? null : tag.value();
    }

    // Only the session owner may add its revision. It must also check that value against the active session.
    static boolean fields(@NonNull NbtCompound data, int required) {
        val revision = value(data, "revision");
        if (revision == null) return data.values().size() == required;
        return revision instanceof String text && !text.isEmpty() && text.length() <= 36
            && data.values().size() == required + 1;
    }
}
