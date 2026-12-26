package pers.neige.engine.client.effect.screen;

import static org.lwjgl.opengl.GL32C.*;

import java.nio.ByteBuffer;
import lombok.NonNull;

/** A colour-only destination allows sampling vanilla depth without framebuffer feedback. */
final class GlowTargets implements AutoCloseable {
    final int w, h, scale, scene;
    final boolean hdr;
    private final int framebuffer = glGenFramebuffers();
    final int mask, depth;
    private final Layer[] layers = new Layer[3];

    record Layer(int w, int h, int ping, int pong) {}

    GlowTargets(int w, int h, int scale, boolean hdr, int scene) {
        this.w = w;
        this.h = h;
        this.scale = scale;
        this.hdr = hdr;
        this.scene = scene;
        mask = texture(w, h, hdr ? GL_RGBA16F : GL_RGBA8, GL_NEAREST);
        depth = texture(w, h, GL_DEPTH_COMPONENT32F, GL_NEAREST);
        EntityGlow.targetBytes = (hdr ? 12L : 8L) * w * h;
    }

    private static int texture(int w, int h, int format, int filter) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D, 0, format, w, h, 0, format == GL_DEPTH_COMPONENT32F ? GL_DEPTH_COMPONENT : GL_RGBA,
            GL_FLOAT, (ByteBuffer)null);
        return id;
    }

    @NonNull Layer layer(int index) {
        if (layers[index] == null) {
            int step = scale << index;
            int x = (w + step - 1) / step, y = (h + step - 1) / step;
            layers[index] = new Layer(x, y, texture(x, y, GL_RGBA16F, GL_LINEAR), texture(x, y, GL_RGBA16F, GL_LINEAR));
            EntityGlow.targetBytes += 16L * x * y;
        }
        return layers[index];
    }

    void bind(int color, int width, int height) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, color == mask ? depth : 0, 0);
        if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Incomplete emission framebuffer");
        glViewport(0, 0, width, height);
        glDisable(GL_SCISSOR_TEST);
        if (color == scene) return;
        glClearBufferfv(GL_COLOR, 0, CLEAR);
        if (color == mask) glClearBufferfv(GL_DEPTH, 0, FAR);
    }

    private static final float[] CLEAR = {0, 0, 0, 0}, FAR = {1, 0, 0, 0};

    @Override public void close() {
        glDeleteFramebuffers(framebuffer);
        glDeleteTextures(mask);
        glDeleteTextures(depth);
        for (var layer : layers) if (layer != null) {
            glDeleteTextures(layer.ping);
            glDeleteTextures(layer.pong);
        }
    }
}
