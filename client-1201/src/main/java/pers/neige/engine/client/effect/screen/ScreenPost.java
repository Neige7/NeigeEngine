package pers.neige.engine.client.effect.screen;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import pers.neige.engine.common.network.ScreenShader;

final class ScreenPost {
    final @Nullable ScreenShader shader;
    private final @NonNull WorldShader program;
    private final int[] texture = new int[1];
    private final @NonNull Matrix4f identity = new Matrix4f();
    @NonNull String fallback = "";
    int frames, pixels;
    private int width, height;

    ScreenPost(@Nullable ScreenShader shader) {
        this.shader = shader;
        program = shader == null ? WorldShader.BLUR : WorldShader.POST;
    }

    void draw(@NonNull Vector4f params) {
        if ("post-shader-unavailable".equals(fallback)) return;
        val target = Minecraft.getInstance().getMainRenderTarget();
        if (!ScreenPreset.supportsTarget(target.width, target.height, target.getColorTextureId() > 0)) {
            release();
            fallback = "unsupported-target";
            return;
        }
        if (width != target.width || height != target.height) release();
        width = target.width;
        height = target.height;
        try {
            texture[0] = WorldShader.snapshot(target.frameBufferId, texture[0], width, height);
            pixels = width * height;
            program.draw(texture, identity, params);
            frames++;
            fallback = "";
        } catch (RuntimeException failure) {
            fallback = "post-shader-unavailable";
            release();
        }
    }

    private void release() {
        if (texture[0] != 0) GL11.glDeleteTextures(texture[0]);
        texture[0] = pixels = 0;
    }

    void close() {
        program.close();
        release();
    }
}
