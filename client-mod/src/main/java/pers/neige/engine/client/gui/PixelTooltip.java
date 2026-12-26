package pers.neige.engine.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A mouse-anchored surface for item and button descriptions at a physical pixel scale.
 * Callers supply the measured line widths and render their own glyphs.
 */
public record PixelTooltip(int x, int y, int width, int height, int scale, int lines) {
    public static PixelTooltip place(int viewportWidth, int viewportHeight, int mouseX, int mouseY,
                                     int textWidth, int count, int scale) {
        if (scale < 1 || scale > 16 || count < 1 || count > 1024 || textWidth < 1
                || viewportWidth < 1 || viewportHeight < 1 || textWidth > viewportWidth) return null;
        int h = (16 + 10 * (count - 1) + (count > 1 ? 2 : 0)) * scale;
        int w = Math.ceilDiv(textWidth, scale) * scale + 8 * scale;
        if (w < 1 || w > viewportWidth || h > viewportHeight) return null;
        int px = Math.clamp(mouseX, 0, viewportWidth);
        int py = Math.clamp(mouseY, 0, viewportHeight);
        long left = px + 8L * scale;
        if (left + w > viewportWidth) left = px - 8L * scale - w;
        int top = py - 16 * scale;
        return new PixelTooltip(Math.clamp(left, 0, viewportWidth - w),
                Math.clamp(top, 0, viewportHeight - h), w, h, scale, count);
    }

    public int textX() { return x + 4 * scale; }

    public int baselineTop(int line) {
        if (line < 0 || line >= lines) throw new IndexOutOfBoundsException(line);
        return y + (4 + line * 10 + (line > 0 ? 2 : 0)) * scale;
    }

    public void drawPanel(GuiGraphicsExtractor g, int body, int edgeTop, int edgeBottom) {
        int r = x + width, b = y + height, d = scale;
        g.fill(x + d, y, r - d, y + d, body);
        g.fill(x, y + d, r, b - d, body);
        g.fill(x + d, b - d, r - d, b, body);
        g.nextStratum();
        g.fill(x + d, y + d, r - d, y + 2 * d, edgeTop);
        g.fill(x + d, b - 2 * d, r - d, b - d, edgeBottom);
        g.fillGradient(x + d, y + 2 * d, x + 2 * d, b - 2 * d, edgeTop, edgeBottom);
        g.fillGradient(r - 2 * d, y + 2 * d, r - d, b - 2 * d, edgeTop, edgeBottom);
    }
}
