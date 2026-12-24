package pers.neige.engine.client.gui;

/**
 * Measures vertical range from uncut, positioned leaves. Layout containers use
 * this after flow/wrapping. Only the viewport of a nested scroller contributes
 * to the parent's range. Coordinates are framebuffer pixels, not GUI units.
 */
public final class SurfaceExtent {
    private final PixelGrid.Rect window;
    private final int offset;
    private int end = Integer.MIN_VALUE;
    public SurfaceExtent(PixelGrid.Rect window, int offset) {
        this.window = java.util.Objects.requireNonNull(window);
        if (offset < 0) throw new IllegalArgumentException("negative scroll offset");
        this.offset = offset;
    }
    public void include(PixelGrid.Rect rectangle) {
        if (rectangle.height() <= 0 || rectangle.width() <= 0) return;
        if (rectangle.right() <= window.x() || rectangle.x() >= window.right()) return;
        end = Math.max(end, rectangle.bottom());
    }
    public int range(int padding) {
        if (padding < 0) throw new IllegalArgumentException("negative trailing inset");
        if (end == Integer.MIN_VALUE || window.width() <= 0 || window.height() <= 0) return 0;
        return Math.clamp((long) end + offset + padding - window.bottom(), 0, Integer.MAX_VALUE);
    }
}
