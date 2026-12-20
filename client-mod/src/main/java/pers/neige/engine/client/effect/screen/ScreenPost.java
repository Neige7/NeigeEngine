package pers.neige.engine.client.effect.screen;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import pers.neige.engine.common.network.ScreenShader;

/** The scene is copied once. The shader writes back before HUD submission and never touches depth. */
final class ScreenPost {
    final @NonNull ScreenShader shader;
    volatile @NonNull String fallback = "";
    volatile int frames, pixels;
    private @Nullable GpuTextureView source;
    private boolean closed;

    ScreenPost(@NonNull ScreenShader shader) {
        this.shader = shader;
    }

    void draw(@NonNull Vector4f params) {
        if (closed || fallback.equals("post-shader-unavailable")) return;
        val target = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
        if (target == null || !ScreenPreset.supportsTarget(target.getWidth(0), target.getHeight(0),
                target.getFormat() == GpuFormat.RGBA8_UNORM)) {
            release();
            fallback = "unsupported-target";
            return;
        }
        int width = target.getWidth(0), height = target.getHeight(0);
        if (source != null && (width != source.getWidth(0) || height != source.getHeight(0))) release();
        fallback = "";
        try {
            if (source == null) {
                source = WorldShader.allocate("NeigeEngine scene", width, height);
                pixels = width * height;
            }
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(target, source.texture(), 0,
                0, 0, 0, 0, width, height);
            WorldShader.POST.draw(List.of(source), new Matrix4f(), params);
            frames++;
        } catch (RuntimeException failure) {
            fallback = "post-shader-unavailable";
            release();
        }
    }

    void close() {
        closed = true;
        WorldShader.POST.close();
        release();
    }

    private void release() {
        if (source != null) WorldShader.release(source);
        source = null;
        pixels = 0;
    }
}
