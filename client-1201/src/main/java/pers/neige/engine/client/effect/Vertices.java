package pers.neige.engine.client.effect;

import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.NonNull;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class Vertices {
    private Vertices() {}

    public static void color(@NonNull VertexConsumer out, @NonNull Matrix4fc matrix, float x, float y, float z, int color) {
        if (matrix instanceof Matrix4f pose) out.vertex(pose, x, y, z);
        else out.vertex(matrix.m00()*x + matrix.m10()*y + matrix.m20()*z + matrix.m30(),
            matrix.m01()*x + matrix.m11()*y + matrix.m21()*z + matrix.m31(),
            matrix.m02()*x + matrix.m12()*y + matrix.m22()*z + matrix.m32());
        out.color(color).endVertex();
    }

    public static void texture(@NonNull VertexConsumer out, @NonNull Matrix4f pose, float x, float y, float z,
                               float u, float v, int color, int overlay, int light, float nx, float ny, float nz) {
        out.vertex(pose, x, y, z).color(color).uv(u, v).overlayCoords(overlay)
            .uv2(light).normal(nx, ny, nz).endVertex();
    }
}
