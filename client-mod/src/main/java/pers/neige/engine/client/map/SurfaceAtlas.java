package pers.neige.engine.client.map;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import lombok.NonNull;
import lombok.val;

/** Only columns actually sampled by the near grid enter this history. */
final class SurfaceAtlas {
    static final int MAX_TILES = 256;
    private final @NonNull LinkedHashMap<Long, int[]> tiles = new LinkedHashMap<>();
    int columns;
    boolean dirty;

    private static long tile(int x, int z) {
        return ((long) (x >> 4) << 32) | ((z >> 4) & 0xffffffffL);
    }

    private static int offset(int x, int z) {
        return ((z & 15) << 4) | (x & 15);
    }

    int color(int x, int z) {
        val pixels = tiles.get(tile(x, z));
        return pixels == null ? 0 : pixels[offset(x, z)];
    }

    boolean record(int x, int z, int color) {
        long key = tile(x, z);
        int[] pixels = tiles.get(key);
        if (pixels == null) {
            if (color == 0) return false;
            if (tiles.size() >= MAX_TILES) {
                for (int old : tiles.pollFirstEntry().getValue()) if (old != 0) columns--;
            }
            pixels = new int[256];
            tiles.put(key, pixels);
        } else {
            tiles.putLast(key, pixels);
        }
        int index = offset(x, z);
        if (pixels[index] == color) return false;
        if (pixels[index] != 0) columns--;
        if (color != 0) columns++;
        pixels[index] = color;
        dirty = true;
        return true;
    }

    @NonNull SurfaceAtlas snapshot() {
        val copy = new SurfaceAtlas();
        tiles.forEach((key, pixels) -> copy.tiles.put(key, pixels.clone()));
        copy.columns = columns;
        return copy;
    }

    void write(@NonNull DataOutputStream output) throws IOException {
        output.writeInt(tiles.size());
        for (val tile : tiles.entrySet()) {
            output.writeLong(tile.getKey());
            for (int pixel : tile.getValue()) output.writeInt(pixel);
        }
    }

    static @NonNull SurfaceAtlas read(@NonNull DataInputStream input) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > MAX_TILES) throw new IOException("Invalid tile count");
        val atlas = new SurfaceAtlas();
        for (int i = 0; i < count; i++) {
            long key = input.readLong();
            val pixels = new int[256];
            if (atlas.tiles.put(key, pixels) != null) throw new IOException("Duplicate tile");
            for (int j = 0; j < pixels.length; j++) if ((pixels[j] = input.readInt()) != 0) atlas.columns++;
        }
        return atlas;
    }
}
