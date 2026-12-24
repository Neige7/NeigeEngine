package pers.neige.engine.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import pers.neige.engine.client.gui.PixelGrid.Rect;

/** Clips textured quads in physical pixels before scaling to a GUI coordinate system.
 * In particular, an odd edge must not be truncated to an even logical scissor. */
public record PixelClip(Rect area, float u0, float u1, float v0, float v1) {
    public static Rect intersect(Rect a, Rect b) {
        if (a == null) return b;
        if (b == null) return a;
        int x = Math.max(a.x(), b.x());
        int y = Math.max(a.y(), b.y());
        return new Rect(x, y, Math.max(x, Math.min(a.right(), b.right())),
                Math.max(y, Math.min(a.bottom(), b.bottom())));
    }
    public static PixelClip crop(Rect box, Rect viewport) {
        if (box == null || box.width() <= 0 || box.height() <= 0) return null;
        Rect r = intersect(box, viewport);
        if (r.width() <= 0 || r.height() <= 0) return null;
        return new PixelClip(r, (r.x() - box.x()) / (float) box.width(),
                (r.right() - box.x()) / (float) box.width(),
                (r.y() - box.y()) / (float) box.height(),
                (r.bottom() - box.y()) / (float) box.height());
    }
    /** Preserve the sampling phase when a fractional edge was snapped to a device pixel.
     * Mapping an image to its rounded width can otherwise move entire texel columns. */
    public static PixelClip sample(Rect box, Rect viewport, double x, double y, double width, double height) {
        if (box == null || !(width > 0) || !(height > 0) || !Double.isFinite(x) || !Double.isFinite(y)
                || !Double.isFinite(width) || !Double.isFinite(height)) return null;
        Rect r = intersect(box, viewport);
        if (r.width() <= 0 || r.height() <= 0) return null;
        return new PixelClip(r, (float) ((r.x() - x) / width), (float) ((r.right() - x) / width),
                (float) ((r.y() - y) / height), (float) ((r.bottom() - y) / height));
    }
    // When (i+1/2)*src/dst is integral, interpolation precision can flip a whole
    // row/column between frames. Break only real ties, towards floor(texelCenter).
    private static float phase(int src, int dst) {
        if (src <= 0 || dst <= 0) return 0;
        int a = src, b = dst;
        while (b != 0) { int r = a % b; a = b; b = r; }
        if (((src / a) & 1) != 0) return 0;
        // Stay well inside the distance to any non-tie, even for cropped quads.
        return (float) Math.min(1.0e-6, 0.25 * a / ((double) src * dst));
    }

    public static PixelClip nearest(Rect box, Rect viewport, int sourceWidth, int sourceHeight) {
        PixelClip p = crop(box, viewport);
        if (p == null || sourceWidth < 1 || sourceHeight < 1) return null;
        float u = phase(sourceWidth, box.width()), v = phase(sourceHeight, box.height());
        if (u == 0 && v == 0) return p;
        return new PixelClip(p.area, p.u0 + u, p.u1 + u, p.v0 + v, p.v1 + v);
    }

    public void draw(GuiGraphicsExtractor g, Identifier sprite) {
        g.blit(sprite, area.x(), area.y(), area.right(), area.bottom(), u0, u1, v0, v1);
    }

    public void draw(GuiGraphicsExtractor g, Identifier sprite, int opacity) {
        if (opacity <= 0) return;
        if (opacity >= 255) { draw(g, sprite); return; }
        // Express clipped UV extents on a fixed sub-texel grid. Neither physical edge is rounded again.
        int units = 1 << 22;
        int sw = Math.max(1, Math.round((u1 - u0) * units));
        int sh = Math.max(1, Math.round((v1 - v0) * units));
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite,
            area.x(), area.y(), u0 * units, v0 * units, area.width(), area.height(),
            sw, sh, units, units, (opacity << 24) | 0x00ffffff);
    }

    public static void blit(GuiGraphicsExtractor g, Identifier sprite, Rect box, Rect viewport) {
        PixelClip v = crop(box, viewport);
        if (v == null) return;
        Rect r = v.area;
        g.blit(sprite, r.x(), r.y(), r.right(), r.bottom(), v.u0, v.u1, v.v0, v.v1);
    }
}
