package pers.neige.engine.client.effect.screen;

import lombok.NonNull;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** Forge keeps the existing emissive draw. RenderPearl attachments are specific to 26.3. */
public final class ModelBloom {
    private ModelBloom() {}

    public static boolean enabled() { return false; }

    public static @Nullable ModelBloom capture(@NonNull ResourceLocation source, @Nullable ResourceLocation mask,
                                               @NonNull BloomSettings settings) { return null; }

    public void vertex(@NonNull Matrix4f matrix, float x, float y, float z, float u, float v) {}
}
