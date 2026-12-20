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

    public @NonNull VertexConsumer vertex(double x, double y, double z) { include((float)x, (float)y, (float)z); return this; }
    public @NonNull VertexConsumer color(int r, int g, int b, int a) { return this; }
    public @NonNull VertexConsumer uv(float u, float v) { return this; }
    public @NonNull VertexConsumer overlayCoords(int u, int v) { return this; }
    public @NonNull VertexConsumer uv2(int u, int v) { return this; }
    public @NonNull VertexConsumer normal(float x, float y, float z) { return this; }
    public void defaultColor(int r, int g, int b, int a) {}
    public void unsetDefaultColor() {}
    public void endVertex() {}
}
