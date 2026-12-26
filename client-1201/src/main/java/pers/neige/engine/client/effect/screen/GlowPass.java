package pers.neige.engine.client.effect.screen;

import static org.lwjgl.opengl.GL32C.*;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import lombok.NonNull;
import org.lwjgl.system.MemoryStack;

/** Keep the game's GL cache valid even if shader compilation or target allocation fails. */
final class GlowPass implements AutoCloseable {
    private final int program = glGetInteger(GL_CURRENT_PROGRAM);
    private final int vao = glGetInteger(GL_VERTEX_ARRAY_BINDING), buffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
    private final int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING), active = glGetInteger(GL_ACTIVE_TEXTURE);
    private final int depthFunc = glGetInteger(GL_DEPTH_FUNC);
    private final boolean write = glGetBoolean(GL_DEPTH_WRITEMASK);
    private final boolean blend = glIsEnabled(GL_BLEND), depth = glIsEnabled(GL_DEPTH_TEST);
    private final boolean cull = glIsEnabled(GL_CULL_FACE), scissor = glIsEnabled(GL_SCISSOR_TEST);
    private final int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
    private final int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
    private final int rgb = glGetInteger(GL_BLEND_EQUATION_RGB), alpha = glGetInteger(GL_BLEND_EQUATION_ALPHA);
    private final @NonNull IntBuffer viewport, box, textures;
    private final @NonNull ByteBuffer colors;

    GlowPass(@NonNull MemoryStack stack) {
        viewport = stack.mallocInt(4);
        box = stack.mallocInt(4);
        colors = stack.malloc(4);
        textures = stack.mallocInt(4);
        glGetIntegerv(GL_VIEWPORT, viewport);
        glGetIntegerv(GL_SCISSOR_BOX, box);
        glGetBooleanv(GL_COLOR_WRITEMASK, colors);
        for (int i = 3; i >= 0; --i) {
            glActiveTexture(GL_TEXTURE0 + i);
            textures.put(i, glGetInteger(GL_TEXTURE_BINDING_2D));
        }
        glColorMask(true, true, true, true);
        glDisable(GL_BLEND);
        glDisable(GL_CULL_FACE);
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LEQUAL);
        glDepthMask(true);
    }

    private static void enable(int flag, boolean enabled) {
        if (enabled) glEnable(flag);
        else glDisable(flag);
    }

    @Override public void close() {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
        glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
        glScissor(box.get(0), box.get(1), box.get(2), box.get(3));
        glColorMask(colors.get(0) != 0, colors.get(1) != 0, colors.get(2) != 0, colors.get(3) != 0);
        glBlendEquationSeparate(rgb, alpha);
        glBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
        glDepthFunc(depthFunc);
        glDepthMask(write);
        enable(GL_SCISSOR_TEST, scissor);
        enable(GL_DEPTH_TEST, depth);
        enable(GL_CULL_FACE, cull);
        enable(GL_BLEND, blend);
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, buffer);
        glUseProgram(program);
        for (int i = 0; i < 4; ++i) {
            glActiveTexture(GL_TEXTURE0 + i);
            glBindTexture(GL_TEXTURE_2D, textures.get(i));
        }
        glActiveTexture(active);
    }
}
