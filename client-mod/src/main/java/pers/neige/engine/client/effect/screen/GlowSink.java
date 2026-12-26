package pers.neige.engine.client.effect.screen;

import com.mojang.blaze3d.vertex.VertexConsumer;

final class GlowSink implements VertexConsumer {
    private final GlowBatch batch;
    private final VertexConsumer output;
    private final float[] quad = new float[20];
    private int at;

    GlowSink(GlowBatch batch, VertexConsumer output) { this.batch = batch; this.output = output; }
    @Override public VertexConsumer addVertex(float x, float y, float z) {
        output.addVertex(x,y,z);
        quad[at] = x; quad[at+1] = y; quad[at+2] = z;
        return this;
    }
    @Override public VertexConsumer setUv(float u, float v) {
        output.setUv(u,v);
        quad[at+3] = u; quad[at+4] = v;
        if ((at += 5) == 20) { at = 0; batch.quad(quad); }
        return this;
    }
    @Override public VertexConsumer setColor(int c) { output.setColor(c); return this; }
    @Override public VertexConsumer setColor(int r,int g,int b,int a) { output.setColor(r,g,b,a); return this; }
    @Override public VertexConsumer setUv1(int u,int v) { output.setUv1(u,v); return this; }
    @Override public VertexConsumer setUv2(int u,int v) { output.setUv2(u,v); return this; }
    @Override public VertexConsumer setUv3(float u,float v) { output.setUv3(u,v); return this; }
    @Override public VertexConsumer setNormal(float x,float y,float z) { output.setNormal(x,y,z); return this; }
    @Override public VertexConsumer setLineWidth(float w) { output.setLineWidth(w); return this; }
}
