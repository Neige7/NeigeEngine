package pers.neige.engine.client.effect.screen;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.NonNull;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;
import pers.neige.engine.common.nbt.NbtCompound;

/** Forge has no RenderPearl pass. Keep the original full-bright vertex stream. */
public final class EntityGlow {
    private EntityGlow() {}
    public static void configure(@Nullable NbtCompound catalog) {}
    public static void animation(int entityId, @NonNull String clip) {}
    public static boolean command(@NonNull String name, @NonNull String command) { return false; }
    public static void stop(@NonNull String name) {}
    public static @NonNull VertexConsumer captureModel(@NonNull ResourceLocation texture, @Nullable ResourceLocation mask,
            @Nullable ResourceLocation emission, @NonNull Matrix4fc pose, @NonNull VertexConsumer output,
            float intensity, @NonNull BloomSettings settings, int vertices) {
        return output;
    }
    public static @NonNull VertexConsumer capture(@NonNull ResourceLocation texture, @NonNull Matrix4fc pose,
                                                  @NonNull VertexConsumer output, float intensity) {
        return output;
    }
    public static @NonNull JsonObject state() {
        var data = new JsonObject();
        data.addProperty("supported", false);
        return data;
    }
}
