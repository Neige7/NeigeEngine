package pers.neige.engine.client.effect.screen;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** Copy the final transformed quads while emitting the normal emissive layer.
 * Keep a single bounded staging buffer. Do not resample animations or recompute bones. */
final class GlowBatch {
    static final int VERTEX = 5 * Float.BYTES;
    private static final int LIMIT = 24 * 1024 * 1024;
    record Part(Identifier texture, @Nullable Identifier mask, int first, float intensity, float far) {}
    final List<Part> parts = new ArrayList<>();
    ByteBuffer data = ByteBuffer.allocateDirect(VERTEX * 4096).order(ByteOrder.nativeOrder());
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
        return new GlowSink(this, output);
    }

    void quad(float[] values) {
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

}
