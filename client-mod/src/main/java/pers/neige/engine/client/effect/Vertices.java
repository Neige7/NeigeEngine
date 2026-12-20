package pers.neige.engine.client.effect;

import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.NonNull;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class Vertices {
    private Vertices() {}

    public static void color(@NonNull VertexConsumer out, @NonNull Matrix4fc matrix, float x, float y, float z, int color) {
        out.addVertex(matrix, x, y, z).setColor(color);
    }

    public static void texture(@NonNull VertexConsumer out, @NonNull Matrix4f pose, float x, float y, float z,
                               float u, float v, int color, int overlay, int light, float nx, float ny, float nz) {
        out.addVertex(pose, x, y, z).setColor(color).setUv(u, v)
            .setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
    }
}
