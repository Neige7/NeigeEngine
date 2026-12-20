package pers.neige.engine.client.platform;

import java.io.IOException;
import java.nio.ByteBuffer;
import lombok.NonNull;
import lombok.val;

/** Check IHDR dimensions before asking the native decoder to allocate image memory. */
public record PngInfo(int width, int height) {
    public static @NonNull PngInfo fromBytes(byte @NonNull [] bytes) throws IOException {
        val data = ByteBuffer.wrap(bytes);
        if (bytes.length < 33 || data.getLong() != 0x89504e470d0a1a0aL || data.getInt() != 13
            || data.getInt() != 0x49484452) throw new IOException("Invalid PNG header");
        int width = data.getInt(), height = data.getInt();
        if (width < 1 || height < 1) throw new IOException("Invalid PNG dimensions");
        return new PngInfo(width, height);
    }
}
