package pers.neige.engine.client.effect.screen;

import org.joml.Matrix4fc;
import org.joml.Vector4f;

/** A conservative scissor in render-target coordinates, with exclusive upper edges. */
record GlowArea(int x, int y, int right, int top) {
    int width() { return right - x; }
    int height() { return top - y; }
    long pixels() { return (long) width() * height(); }

    GlowArea spread(int w, int h, int dx, int dy) {
        return new GlowArea(Math.max(x-dx,0), Math.max(y-dy,0), Math.min(right+dx,w), Math.min(top+dy,h));
    }

    static GlowArea project(Matrix4fc matrix, int width, int height, float x0, float y0, float z0,
                            float x1, float y1, float z1) {
        float left=width, low=height, right=0, high=0;
        var vertex = new Vector4f();
        for (int i=0; i<8; i++) {
            vertex.set((i&1)==0 ? x0:x1, (i&2)==0 ? y0:y1, (i&4)==0 ? z0:z1, 1).mul(matrix);
            if (!vertex.isFinite() || vertex.w <= 0.0001f) return new GlowArea(0,0,width,height);
            float px = (vertex.x / vertex.w + 1) * width * 0.5f;
            float py = (vertex.y / vertex.w + 1) * height * 0.5f;
            left=Math.min(left,px); right=Math.max(right,px);
            low=Math.min(low,py); high=Math.max(high,py);
        }
        // Padded in the *downsampled* buffer to include both bilinear neighbours at odd dimensions.
        return new GlowArea((int)Math.max(0,left),(int)Math.max(0,low),
            (int)Math.ceil(Math.min(right,width)),(int)Math.ceil(Math.min(high,height))).spread(width,height,2,2);
    }
}
