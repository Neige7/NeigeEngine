package pers.neige.engine.common.network;

import lombok.NonNull;
import pers.neige.engine.common.nbt.NbtCompound;

/** North-west image corner in world coordinates. Pixel rows increase towards positive Z. */
public record MapImage(@NonNull String texture, double blocksPerPixel, double x, double z) {
    public static final int LIMIT = 30_000_000;

    public MapImage {
        if (texture.length() > 256 || !texture.matches("[a-z0-9_.-]+:[a-z0-9_./-]+\\.png")
            || texture.contains("..") || texture.contains(":/") || texture.contains("//")
            || !(blocksPerPixel >= 1.0 / 64 && blocksPerPixel <= 256)
            || !(Math.abs(x) <= LIMIT && Math.abs(z) <= LIMIT)) {
            throw new IllegalArgumentException("Invalid map image");
        }
    }

    public @NonNull MapImage at(double x, double z) {
        return new MapImage(texture, blocksPerPixel, x, z);
    }

    public @NonNull NbtCompound data() {
        return new NbtCompound().putString("texture", texture).putDouble("blocks-per-pixel", blocksPerPixel)
            .putDouble("offset-x", x).putDouble("offset-z", z);
    }

    public static @NonNull MapImage read(@NonNull NbtCompound data) {
        return new MapImage(data.getString("texture", ""), data.getDouble("blocks-per-pixel", Double.NaN),
            data.getDouble("offset-x", Double.NaN), data.getDouble("offset-z", Double.NaN));
    }
}
