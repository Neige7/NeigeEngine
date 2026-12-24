package pers.neige.engine.client.gui;

import java.util.BitSet;
import java.util.Objects;

/**
 * Alpha hit testing for a nearest-sampled image. Bits are row-major, low bit first.
 * Pass the full image rectangle after separately testing the viewport clip.
 */
public final class SurfaceMask {
    private final int width, height;
    private final BitSet occupied;

    public SurfaceMask(int width, int height, byte[] bits) {
        long pixels = (long) width * height;
        if (width < 1 || height < 1 || pixels > (1 << 24) || Objects.requireNonNull(bits).length != (pixels + 7) / 8)
            throw new IllegalArgumentException("invalid mask");
        this.width = width;
        this.height = height;
        this.occupied = BitSet.valueOf(bits);
        if (occupied.length() > pixels) throw new IllegalArgumentException("invalid padding");
    }

    public boolean contains(PixelGrid.Rect box, double pixelX, double pixelY) {
        if (!box.contains(pixelX, pixelY)) return false;
        int x = (int) (((Math.floor(pixelX) - box.x() + .5) * width) / box.width());
        int y = (int) (((Math.floor(pixelY) - box.y() + .5) * height) / box.height());
        return occupied.get(y * width + x);
    }
}
