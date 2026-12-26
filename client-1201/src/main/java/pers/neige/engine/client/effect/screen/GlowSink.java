package pers.neige.engine.client.effect.screen;

import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class GlowSink implements VertexConsumer {
    private final @NonNull GlowBatch batch;
    private final @NonNull VertexConsumer output;
    private final float[] quad = new float[20];
    private int at;

    @Override public VertexConsumer vertex(double x, double y, double z) {
        output.vertex(x, y, z);
        quad[at] = (float)x;
        quad[at + 1] = (float)y;
        quad[at + 2] = (float)z;
        return this;
    }
    @Override public VertexConsumer uv(float u, float v) {
        output.uv(u, v);
        quad[at + 3] = u;
        quad[at + 4] = v;
        return this;
    }
    @Override public void endVertex() {
        output.endVertex();
        if ((at += 5) == 20) {
            at = 0;
            batch.quad(quad);
        }
    }
    @Override public VertexConsumer color(int r, int g, int b, int a) { output.color(r,g,b,a); return this; }
    @Override public VertexConsumer overlayCoords(int u, int v) { output.overlayCoords(u,v); return this; }
    @Override public VertexConsumer uv2(int u, int v) { output.uv2(u,v); return this; }
    @Override public VertexConsumer normal(float x, float y, float z) { output.normal(x,y,z); return this; }
    @Override public void defaultColor(int r, int g, int b, int a) { output.defaultColor(r,g,b,a); }
    @Override public void unsetDefaultColor() { output.unsetDefaultColor(); }
}
