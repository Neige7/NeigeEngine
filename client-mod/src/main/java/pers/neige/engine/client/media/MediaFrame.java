package pers.neige.engine.client.media;

import lombok.NonNull;

/** A decoded ARGB frame ready for upload to a client texture. */
public record MediaFrame(int width, int height, @NonNull int[] argb, long durationNanos) {
    public MediaFrame {
        if (width < 1 || height < 1) throw new IllegalArgumentException("Media frame dimensions must be positive");
        if (argb == null || argb.length < width * height) {
            throw new IllegalArgumentException("Media frame pixel buffer is too small");
        }
        durationNanos = Math.max(1_000_000L, durationNanos);
    }
}
