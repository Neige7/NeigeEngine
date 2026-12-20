package pers.neige.engine.common.network;

import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtTag;

/** A null clip resets the existing block model to its preset. No model is created by this command. */
public record BlockAnimationCommand(int x, int y, int z, @Nullable String clip) {
    public static @Nullable BlockAnimationCommand of(int x, int y, int z, @Nullable String clip) {
        if (x < -30_000_000 || z < -30_000_000 || x >= 30_000_000 || z >= 30_000_000) return null;
        if (clip != null && (clip.isEmpty() || clip.length() > 128
            || clip.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c)
                || Character.isISOControl(c)))) return null;
        return new BlockAnimationCommand(x, y, z, clip);
    }

    public static @Nullable BlockAnimationCommand parse(@NonNull String content) {
        if (content.length() > 512) return null;
        val parts = content.trim().split("\\s+", 6);
        val reset = parts.length == 4 && "reset".equals(parts[0]);
        if (!reset && (parts.length != 5 || !"play".equals(parts[0]))) return null;
        try {
            return of(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                reset ? null : parts[4]);
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    public @NonNull String clipOrDefault(@NonNull NbtCompound preset) {
        return clip == null ? preset.getString("clip", "") : clip;
    }

    public @NonNull NbtCompound data(@NonNull String dimension) {
        return new NbtCompound().putString("dimension", dimension).putInt("x", x).putInt("y", y).putInt("z", z)
            .putString("clip", clip == null ? "" : clip);
    }

    public static @Nullable BlockAnimationCommand read(@NonNull NbtCompound data, @NonNull String dimension) {
        if (!typed(data, "dimension", NbtTag.Type.STRING) || !dimension.equals(data.getString("dimension", null))
            || !typed(data, "x", NbtTag.Type.INT) || !typed(data, "y", NbtTag.Type.INT)
            || !typed(data, "z", NbtTag.Type.INT) || !typed(data, "clip", NbtTag.Type.STRING)) return null;
        val clip = data.getString("clip", "");
        return of(data.getInt("x", 0), data.getInt("y", 0), data.getInt("z", 0), clip.isEmpty() ? null : clip);
    }

    private static boolean typed(@NonNull NbtCompound data, @NonNull String name, @NonNull NbtTag.Type type) {
        val tag = data.get(name);
        return tag != null && tag.type() == type;
    }
}
