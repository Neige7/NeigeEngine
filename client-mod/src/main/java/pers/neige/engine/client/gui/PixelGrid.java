package pers.neige.engine.client.gui;

import pers.neige.engine.client.gui.component.GuiBounds;

/**
 * Device-pixel geometry for non-integer artwork scale, with half-open hit boxes.
 * Round shared edges just once, never add rounded extents to a rounded origin.
 */
public record PixelGrid(int width, int height, int guiWidth, int guiHeight, int left, int top, double step) {
    public PixelGrid {
        if (width <= 0 || height <= 0 || guiWidth <= 0 || guiHeight <= 0
            || !Double.isFinite(step) || step <= 0 || step > 128) throw new IllegalArgumentException("invalid grid");
    }
    public int x(double unit) { return Math.addExact(left, round(step * unit)); }
    public int y(double unit) { return Math.addExact(top, round(step * unit)); }
    public int size(double units) { return round(units * step); }
    public double px(double x) { return x * width / guiWidth; }
    public double py(double y) { return y * height / guiHeight; }
    // The client scales vertices by the integer GUI factor, but SDL input is
    // reported against the rounded logical viewport. Keep those transforms distinct.
    private int renderFactor() {
        int n = Math.max(1, (int) Math.round(width / (double) guiWidth));
        return Math.ceilDiv(width, n) == guiWidth && Math.ceilDiv(height, n) == guiHeight ? n : 0;
    }
    public float sx() { int n = renderFactor(); return n == 0 ? (float) guiWidth / width : 1f / n; }
    public float sy() { int n = renderFactor(); return n == 0 ? (float) guiHeight / height : 1f / n; }
    public int guiX(int x) { return round(x * (double) guiWidth / width); }
    public int guiY(int y) { return round(y * (double) guiHeight / height); }
    public Rect box(double x, double y, double w, double h) {
        if (w < 0 || h < 0) throw new IllegalArgumentException("negative size");
        return new Rect(x(x), y(y), x(x + w), y(y + h));
    }
    public GuiBounds bounds(Rect box) {
        int x = guiX(box.x), y = guiY(box.y);
        return new GuiBounds(x, y, guiX(box.right) - x, guiY(box.bottom) - y);
    }
    public boolean hit(Rect box, double guiX, double guiY) {
        return box.contains(px(guiX), py(guiY));
    }
    private static int round(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("non-finite coordinate");
        return Math.toIntExact(Math.round(value));
    }
    public record Rect(int x, int y, int right, int bottom) {
        public int width() { return right - x; }
        public int height() { return bottom - y; }
        public boolean contains(double px, double py) {
            return px >= x && py >= y && px < right && py < bottom;
        }
    }
}
