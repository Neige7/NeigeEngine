package pers.neige.engine.client.effect.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import lombok.NonNull;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Copy the final transformed quads while emitting the normal emissive layer.
 * Keep a single bounded staging buffer. Do not resample animations or recompute bones. */
final class GlowBatch {
    private static final int VERTEX = 5 * Float.BYTES;
    private static final int LIMIT = 24 * 1024 * 1024;
    private record Part(Identifier texture, @Nullable Identifier mask, int first, float intensity, float far) {}
    private final List<Part> parts = new ArrayList<>();
    private ByteBuffer data = ByteBuffer.allocateDirect(VERTEX * 4096).order(ByteOrder.nativeOrder());
    long overflows;
    boolean wide;
    private float minX, minY, minZ, maxX, maxY, maxZ;

    void reset() {
        parts.clear();
        wide = false;
        data.clear();
        minX = minY = minZ = Float.POSITIVE_INFINITY;
        maxX = maxY = maxZ = Float.NEGATIVE_INFINITY;
    }

    int vertices() { return data.position() / VERTEX; }
    GlowArea area(Matrix4f matrix, int w, int h) {
        return GlowArea.project(matrix,w,h,minX,minY,minZ,maxX,maxY,maxZ);
    }

    boolean fits(int quads) {
        return quads <= (LIMIT - data.position()) / (6 * VERTEX);
    }

    @NonNull VertexConsumer collect(@NonNull Identifier texture, @Nullable Identifier mask,
                                    @NonNull VertexConsumer output, float intensity, float far) {
        int last = parts.size() - 1;
        var part = last < 0 ? null : parts.get(last);
        if (part == null || !part.texture.equals(texture) || !java.util.Objects.equals(part.mask,mask)
                || part.intensity != intensity || part.far != far)
            parts.add(new Part(texture, mask, vertices(), intensity, far));
        wide |= far > 0;
        return new Sink(output);
    }

    private void quad(float[] values) {
        if (data.remaining() < 6 * VERTEX) {
            if (data.capacity() >= LIMIT) { overflows++; return; }
            var larger = ByteBuffer.allocateDirect(Math.min(LIMIT, data.capacity() * 2)).order(ByteOrder.nativeOrder());
            data.flip();
            larger.put(data);
            data = larger;
        }
        for (int i = 0; i < 20; i += 5) {
            minX = Math.min(minX, values[i]); maxX = Math.max(maxX, values[i]);
            minY = Math.min(minY, values[i+1]); maxY = Math.max(maxY, values[i+1]);
            minZ = Math.min(minZ, values[i+2]); maxZ = Math.max(maxZ, values[i+2]);
        }
        for (int i = 0; i < 15; i++) data.putFloat(values[i]);
        for (int i = 0; i < 5; i++) data.putFloat(values[i]);
        for (int i = 10; i < 20; i++) data.putFloat(values[i]);
    }

    void render(@NonNull com.mojang.blaze3d.pipeline.RenderTarget mask, @NonNull Matrix4f project) {
        var format = mask.getColorTextureView().texture().getFormat();
        var pipeline = (format == com.mojang.renderpearl.api.GpuFormat.RGBA16_FLOAT
            ? GlowShaders.HDR_MASK : GlowShaders.MASK).program();
        var uniforms = parts.stream().map(p -> RenderSystem.getDynamicUniforms().writeTransform(project,
            new Vector4f(p.intensity, p.far, p.mask == null ? 0 : 1, 0))).toList();
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        int count = vertices();
        var buffer = encoder.transientMemory().uploadGpu(data.duplicate().flip(), 4L, GpuBuffer.USAGE_VERTEX);
        var textures = Minecraft.getInstance().getTextureManager();
        try (var pass = encoder.createRenderPass(() -> "NeigeEngine emission depth",
                mask.getColorTextureView(), Optional.of(new Vector4f()), mask.getDepthTextureView(), OptionalDouble.of(0))) {
            pass.setPipeline(pipeline);
            pass.setVertexBuffer(0, buffer);
            for (int i = 0; i < parts.size(); i++) {
                var part = parts.get(i);
                int end = i + 1 == parts.size() ? count : parts.get(i + 1).first;
                if (end <= part.first) continue;
                var texture = textures.getTexture(part.texture);
                var weight = part.mask == null ? texture : textures.getTexture(part.mask);
                pass.setUniform("ViewData", uniforms.get(i));
                pass.setUniform("Emission", texture.getTextureView(), texture.getSampler());
                pass.setUniform("Mask", weight.getTextureView(), weight.getSampler());
                pass.draw(end - part.first, 1, part.first, 0);
            }
        }
    }

    private final class Sink implements VertexConsumer {
        private final VertexConsumer output;
        private final float[] quad = new float[20];
        private int at;

        Sink(VertexConsumer output) { this.output = output; }
        @Override public VertexConsumer addVertex(float x, float y, float z) {
            output.addVertex(x,y,z);
            quad[at] = x; quad[at+1] = y; quad[at+2] = z;
            return this;
        }
        @Override public VertexConsumer setUv(float u, float v) {
            output.setUv(u,v);
            quad[at+3] = u; quad[at+4] = v;
            if ((at += 5) == 20) { at = 0; quad(quad); }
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
}
