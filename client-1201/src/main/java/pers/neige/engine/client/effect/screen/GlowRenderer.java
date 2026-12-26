package pers.neige.engine.client.effect.screen;

import static org.lwjgl.opengl.GL32C.*;
import static pers.neige.engine.client.effect.screen.EntityGlow.*;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

/** Forge vertices already include the camera rotation. Depth samples are conventional OpenGL [0,1]. */
abstract class GlowRenderer {
    private static final String DEPTH = "float depthAt(float z) { return 1.0 - z; }\n" + GlowSources.DEPTH;
    private static final WorldShader MASK = new WorldShader("""
        #version 150
        in vec3 Position;
        in vec2 UV0;
        out vec2 uv;
        uniform mat4 clipToWorld;
        void main() {
            gl_Position = clipToWorld * vec4(Position, 1.0);
            uv = UV0;
        }
        """, "#define power params.xyz\n" + GlowSources.MASK, new String[]{"Emission", "Mask"});
    private static final WorldShader VISIBLE = new WorldShader(DEPTH + GlowSources.VISIBLE, "Emission", "EmitterDepth", "SceneDepth");
    private static final WorldShader BLUR = new WorldShader(GlowSources.BLUR, "Light");
    private static final WorldShader COMBINE = new WorldShader(DEPTH + GlowSources.COMBINE, "Light", "Wide", "Outer", "SceneDepth");
    private static final Map<ResourceLocation, Long> sizes = new HashMap<>();
    private static @Nullable GlowTargets targets;
    private static int buffer;

    static boolean matches(@NonNull ResourceLocation texture, @NonNull ResourceLocation mask) {
        return sizes.computeIfAbsent(texture, GlowRenderer::size).equals(sizes.computeIfAbsent(mask, GlowRenderer::size));
    }

    private static long size(@NonNull ResourceLocation texture) {
        int id = Minecraft.getInstance().getTextureManager().getTexture(texture).getId();
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            glBindTexture(GL_TEXTURE_2D, id);
            return (long)glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH) << 32
                | glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_HEIGHT);
        } finally {
            glBindTexture(GL_TEXTURE_2D, previous);
        }
    }

    public static void afterLevel(@NonNull RenderLevelStageEvent event) {
        accepting = false;
        lastVertices = batch.vertices();
        if (lastVertices == 0) {
            skipped++;
            if (targets != null && ++idle >= 120) release();
            return;
        }
        draw(event.getProjectionMatrix(), false);
    }

    public static void afterHands() {
        accepting = false;
        handVertices = batch.vertices();
        if (handVertices != 0) draw(RenderSystem.getProjectionMatrix(), true);
    }

    private static void draw(@NonNull Matrix4f projection, boolean hands) {
        val main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width, h = main.height, scene = main.getColorTextureId(), depth = main.getDepthTextureId();
        if (depth <= 0 || !ScreenPreset.supportsTarget(w, h, scene > 0)) {
            skipped++;
            return;
        }
        val cfg = profile;
        int scale = cfg.divisor(w, h);
        boolean hdr = !hands && modelDraws > 0;
        try (val stack = MemoryStack.stackPush(); val state = new GlowPass(stack)) {
            idle = 0;
            if (targets != null && (targets.w != w || targets.h != h || targets.scene != scene
                    || targets.scale != scale || hdr && !targets.hdr)) release();
            if (targets == null) targets = new GlowTargets(w, h, scale, hdr, scene);
            val t = targets;
            t.bind(t.mask, w, h);
            render(projection, stack);
            glDisable(GL_DEPTH_TEST);
            glDepthMask(false);
            // 1 - windowZ = -m32 / (2 * distance) + (1 + m22) / 2.
            projectionA = -(1 + projection.m22()) * .5f;
            projectionB = -projection.m32() * .5f;
            int count = !batch.wide ? 1 : QUALITY == BloomSettings.Quality.HIGH ? 3 : 2;
            long pixels = 0, full = 0;
            for (int i = 0; i < count; i++) {
                val layer = t.layer(i);
                pixels += blur(t, layer, projection, depth, cfg, batch.wide ? (i == 0 ? -1 : 1) : 0);
                full += (long)layer.w() * layer.h() * (1 + 2 * cfg.iterations());
            }
            width = t.layer(0).w();
            height = t.layer(0).h();
            int margin = cfg.margin() * (scale << (count - 1));
            t.bind(scene, w, h);
            glEnable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);
            glBlendFunc(GL_ONE, GL_ONE);
            COMBINE.use();
            COMBINE.parameters(projectionA, projectionB, cfg.strength(), count - 1);
            for (int i = 0; i < 3; ++i) bind(i, t.layer(Math.min(i, count - 1)).ping());
            bind(3, depth);
            triangle(batch.area(projection, w, h).spread(w, h, margin, margin));
            fullPixels = full;
            if (hands) { handFrames++; handPixels = pixels; }
            else { frames++; worldPixels = pixels; layers = count; }
        } catch (RuntimeException failure) {
            error = failure.getClass().getSimpleName();
            java.util.logging.Logger.getLogger("NeigeEngine").log(java.util.logging.Level.WARNING,
                "Entity glow disabled until resource reload", failure);
            release();
        }
    }

    private static void render(@NonNull Matrix4f matrix, @NonNull MemoryStack stack) {
        MASK.use();
        MASK.projection(matrix, stack);
        if (buffer == 0) buffer = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, buffer);
        glBufferData(GL_ARRAY_BUFFER, batch.data.duplicate().flip(), GL_STREAM_DRAW);
        glEnableVertexAttribArray(0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, GlowBatch.VERTEX, 0L);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, GlowBatch.VERTEX, 12L);
        val textures = Minecraft.getInstance().getTextureManager();
        for (int i = 0; i < batch.parts.size(); i++) {
            val part = batch.parts.get(i);
            int end = i + 1 < batch.parts.size() ? batch.parts.get(i + 1).first() : batch.vertices();
            if (end <= part.first()) continue;
            int texture = textures.getTexture(part.texture()).getId();
            int weight = part.mask() == null ? texture : textures.getTexture(part.mask()).getId();
            bind(0, texture);
            bind(1, weight);
            MASK.parameters(part.intensity(), part.far(), part.mask() == null ? 0 : 1, 0);
            glDrawArrays(GL_TRIANGLES, part.first(), end - part.first());
        }
    }

    private static long blur(@NonNull GlowTargets t, GlowTargets.@NonNull Layer layer, @NonNull Matrix4f projection,
                             int depth, @NonNull GlowProfile cfg, int split) {
        int w = layer.w(), h = layer.h();
        var area = batch.area(projection, w, h);
        long pixels = area.pixels();
        t.bind(layer.ping(), w, h);
        VISIBLE.use();
        VISIBLE.parameters(projectionA, projectionB, 0, split);
        bind(0, t.mask);
        bind(1, t.depth);
        bind(2, depth);
        triangle(area);
        BLUR.use();
        for (int i = 0; i < cfg.iterations(); ++i) {
            float radius = cfg.radiusAt(i);
            int reach = cfg.reach(i);
            t.bind(layer.pong(), w, h);
            bind(0, layer.ping());
            BLUR.parameters(radius, 0, 0, 0);
            area = area.spread(w, h, reach, 0);
            pixels += area.pixels();
            triangle(area);
            t.bind(layer.ping(), w, h);
            bind(0, layer.pong());
            BLUR.parameters(0, radius, 0, 0);
            area = area.spread(w, h, 0, reach);
            pixels += area.pixels();
            triangle(area);
        }
        return pixels;
    }

    private static void bind(int slot, int texture) {
        glActiveTexture(GL_TEXTURE0 + slot);
        glBindTexture(GL_TEXTURE_2D, texture);
    }

    private static void triangle(@NonNull GlowArea area) {
        glEnable(GL_SCISSOR_TEST);
        glScissor(area.x(), area.y(), area.width(), area.height());
        glDrawArrays(GL_TRIANGLES, 0, 3);
    }

    static void releaseTargets() {
        if (targets != null) targets.close();
        targets = null;
    }

    static void closeShaders() {
        sizes.clear();
        if (buffer != 0) glDeleteBuffers(buffer);
        buffer = 0;
        MASK.close();
        VISIBLE.close();
        BLUR.close();
        COMBINE.close();
    }
}
