package pers.neige.engine.client.effect;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import pers.neige.engine.common.nbt.NbtCompound;

/** A reusable, resource-pack-backed visual. Geometry is emitted in local space. */
public interface EffectAsset {
    /**
     * Loads reusable geometry for a world effect type. The client caches successful loads by preset ID.
     * Stopping playback leaves the cache intact. Resource refresh and session reset can load a preset again.
     * Keep per-playback state outside the asset. Use the three-argument registration for release notifications.
     * A live asset may be shared by presets of the same registration. Never share it with another registration
     * or return it again after release. Clean up any resources acquired by a load that throws.
     */
    @FunctionalInterface
    interface Factory {
        /**
         * @param preset public server preset, shared with the engine. Treat it as read-only and validate custom fields.
         * @return a non-null asset ready to draw without reading files or accessing the live world
         * @throws IOException if the asset cannot be loaded
         */
        @NonNull EffectAsset load(@NonNull NbtCompound preset) throws IOException;
    }

    @NonNull Identifier texture();

    default @NonNull RenderType renderType() { return RenderTypes.entityCutout(texture(), false); }

    default @Nullable AnimationClip clip(@NonNull String name) { return null; }

    int draw(@NonNull Matrix4f pose, @NonNull VertexConsumer output, float time, @Nullable AnimationClip clip,
             @NonNull org.joml.Quaternionfc orientation);

    static @NonNull JsonObject read(@NonNull String id) throws IOException {
        try (val reader = Minecraft.getInstance().getResourceManager().openAsReader(Identifier.parse(id))) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    static void vertex(@NonNull Matrix4f pose, @NonNull VertexConsumer out, float x, float y, float z,
                       float u, float v, int color, float nx, float ny, float nz) {
        Vertices.texture(out, pose, x, y, z, u, v, color, OverlayTexture.NO_OVERLAY, 0xF000F0, nx, ny, nz);
    }
}
