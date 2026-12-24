package pers.neige.engine.client.gui;

import java.util.Objects;
import java.util.function.Consumer;
import pers.neige.engine.client.gui.PixelGrid.Rect;

/** Draw atlas regions at their original scale, including partially visible edge tiles. */
public final class SurfaceAtlas {
    private SurfaceAtlas() {}

    public static PixelClip region(Rect box, Rect viewport, int width, int height,
                                   int left, int top, int right, int bottom) {
        if (left < 0 || top < 0 || right > width || bottom > height || left >= right || top >= bottom)
            throw new IllegalArgumentException("region outside atlas");
        PixelClip t = PixelClip.crop(box, viewport);
        if (t == null) return null;
        return new PixelClip(t.area(),
                (left + t.u0() * (right - left)) / width, (left + t.u1() * (right - left)) / width,
                (top + t.v0() * (bottom - top)) / height, (top + t.v1() * (bottom - top)) / height);
    }

    /** Fixed corners. Repeat the middle on each axis and trim the last partial copy. */
    public static void repeat(Rect box, Rect viewport, int width, int height, int borderX, int borderY,
                              int unit, Consumer<PixelClip> draw) {
        Objects.requireNonNull(draw);
        if (unit < 1 || unit > 64 || width < 1 || height < 1 || width > 32768 || height > 32768
                || borderX < 0 || borderX > (width - 1) / 2 || borderY < 0 || borderY > (height - 1) / 2)
            throw new IllegalArgumentException("invalid tile");
        Rect visible = PixelClip.intersect(box, viewport);
        if (visible.width() == 0 || visible.height() == 0) return;
        int bx = borderX * unit, by = borderY * unit;
        int x1 = Math.min(box.x() + bx, box.x() + (box.width()+1)/2);
        int x2 = Math.max(box.right() - bx, x1);
        int y1 = Math.min(box.y() + by, box.y() + (box.height()+1)/2);
        int y2 = Math.max(box.bottom() - by, y1);
        int[] xs = {box.x(), x1, x2, box.right()}, ys = {box.y(), y1, y2, box.bottom()};
        int[] us = {0, borderX, width-borderX, width}, vs = {0, borderY, height-borderY, height};
        int pieces = 0;
        for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
            int dx = (us[col+1]-us[col]) * unit, dy = (vs[row+1]-vs[row]) * unit;
            if (dx <= 0 || dy <= 0) continue;
            Rect clip = PixelClip.intersect(new Rect(xs[col], ys[row], xs[col+1], ys[row+1]), visible);
            if (clip.width() <= 0 || clip.height() <= 0) continue;
            int x0 = col == 2 ? box.right()-dx : xs[col], y0 = row == 2 ? box.bottom()-dy : ys[row];
            x0 += Math.floorDiv(clip.x()-x0,dx)*dx;
            y0 += Math.floorDiv(clip.y()-y0,dy)*dy;
            long tiles = ((long)clip.right()-x0+dx-1)/dx * (((long)clip.bottom()-y0+dy-1)/dy);
            if (tiles > 16384-pieces) throw new IllegalArgumentException("too many tiles");
            pieces += (int)tiles;
            for (int y = y0; y < clip.bottom(); y += dy) for (int x = x0; x < clip.right(); x += dx) {
                PixelClip t = region(new Rect(x,y,x+dx,y+dy),clip,width,height,us[col],vs[row],us[col+1],vs[row+1]);
                if (t != null) draw.accept(t);
            }
        }
    }
}
