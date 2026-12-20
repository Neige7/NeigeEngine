package pers.neige.engine.client.effect.navigation;

import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import pers.neige.engine.client.effect.world.BedrockModel;
import pers.neige.engine.client.effect.navigation.NavigationArrow.Shape;

final class ModelProbe extends NavigationArrow.Bounds implements VertexConsumer {
    static @Nullable Shape measure(@NonNull BedrockModel model) {
        val probe = new ModelProbe();
        model.draw(new Matrix4f(), probe, 0, null, new Quaternionf());
        return probe.shape();
    }

    public @NonNull VertexConsumer addVertex(float x, float y, float z) { include(x, y, z); return this; }
    public @NonNull VertexConsumer setColor(int r, int g, int b, int a) { return this; }
    public @NonNull VertexConsumer setColor(int color) { return this; }
    public @NonNull VertexConsumer setUv(float u, float v) { return this; }
    public @NonNull VertexConsumer setUv1(int u, int v) { return this; }
    public @NonNull VertexConsumer setUv2(int u, int v) { return this; }
    public @NonNull VertexConsumer setUv3(float u, float v) { return this; }
    public @NonNull VertexConsumer setNormal(float x, float y, float z) { return this; }
    public @NonNull VertexConsumer setLineWidth(float width) { return this; }
}
