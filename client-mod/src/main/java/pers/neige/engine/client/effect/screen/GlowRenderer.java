package pers.neige.engine.client.effect.screen;

import static pers.neige.engine.client.effect.screen.EntityGlow.*;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.List;
import lombok.NonNull;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.util.Optional;
import java.util.OptionalDouble;

/** RenderPearl submission. The two platforms share the collection and post-processing rules. */
abstract class GlowRenderer {
    private static @Nullable Targets targets;
    private static final Matrix4f IDENTITY = new Matrix4f();

    static boolean matches(Identifier texture, Identifier mask) {
        var manager = Minecraft.getInstance().getTextureManager();
        var source = manager.getTexture(texture).getTexture();
        var weight = manager.getTexture(mask).getTexture();
        return source.getWidth(0) == weight.getWidth(0) && source.getHeight(0) == weight.getHeight(0);
    }

    static void releaseTargets() {
        if (targets != null) targets.close();
        targets = null;
    }

    static void closeShaders() { GlowShaders.close(); }

    public static void afterLevel(@NonNull RenderLevelStageEvent.AfterLevel event) {
        accepting = false;
        var camera = event.getLevelRenderState().cameraRenderState;
        lastVertices = batch.vertices();
        if (lastVertices == 0) {
            skipped++;
            if (targets != null && ++idle >= 120) release();
            return;
        }
        var matrix = new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix);
        draw(matrix, camera.projectionMatrix, Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView(), false);
    }

    // Hand vertices include the inverse camera rotation and view bob. Vanilla uses a
    // separate projection and can attach an alternate depth target to the main colour.
    public static void afterHands(@NonNull CameraRenderState camera, @NonNull Projection projection,
                                  @NonNull GpuTextureView depth) {
        accepting = false;
        handVertices = batch.vertices();
        if (handVertices == 0) return;
        var lens = projection.getMatrix(new Matrix4f());
        draw(new Matrix4f(lens).mul(camera.viewRotationMatrix), lens, depth, true);
    }

    private static void draw(Matrix4f matrix, Matrix4fc projection, @Nullable GpuTextureView depth, boolean hands) {
        var cfg = profile;
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        var color = main.getColorTextureView();
        if (color == null || depth == null || !ScreenPreset.supportsTarget(
                color.getWidth(0), color.getHeight(0), color.texture().getFormat() == GpuFormat.RGBA8_UNORM)) {
            skipped++;
            return;
        }
        int w = color.getWidth(0), h = color.getHeight(0), scale = cfg.divisor(w,h);
        try {
            idle = 0;
            boolean hdr = !hands && modelDraws > 0;
            // Promote once for model bloom. A subsequent hand pass must not resize the shared mask.
            if (targets != null && (!targets.matches(w,h,scale) || hdr && !targets.hdr)) release();
            if (targets == null) targets = new Targets(w,h,scale,hdr);
            var t = targets;
            render(t.mask, matrix);
            // 26.3 uses reversed depth with zero at the far plane.
            projectionA = projection.m22();
            projectionB = projection.m32();
            int count = !batch.wide ? 1 : QUALITY == BloomSettings.Quality.HIGH ? 3 : 2;
            var input = List.of(t.mask.getColorTextureView(),t.mask.getDepthTextureView(),depth);
            long pixels = 0, full = 0;
            for (int i = 0; i < count; i++) {
                var layer = t.layer(i);
                pixels += layer.blur(matrix,input,cfg, batch.wide ? (i == 0 ? -1 : 1) : 0);
                full += (long)layer.w * layer.h * (1+2*cfg.iterations());
            }
            var near = t.layer(0).ping;
            var wide = count >= 2 ? t.layer(1).ping : near;
            var outer = count == 3 ? t.layer(2).ping : wide;
            // The coarsest layer has the widest filter footprint. Include the bilinear upsample margin.
            int margin = cfg.margin() * (scale << (count-1));
            var area = batch.area(matrix,w,h).spread(w,h,margin,margin);
            GlowShaders.COMBINE.drawInto(color,List.of(near,wide,outer,depth),IDENTITY,
                new Vector4f(projectionA,projectionB,cfg.strength(),count-1),area,false);
            fullPixels = full;
            if (hands) { handFrames++; handPixels = pixels; }
            else { frames++; worldPixels = pixels; layers = count; }
        } catch (RuntimeException failure) {
            error = failure.getClass().getSimpleName();
            java.util.logging.Logger.getLogger("NeigeEngine").log(java.util.logging.Level.WARNING,
                "Entity glow disabled until resource reload",failure);
            release();
        }
    }

    private static GpuTextureView buffer(String name, int w, int h) {
        var device = RenderSystem.getDevice();
        var tex = device.createTexture(name,GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING,
            GpuFormat.RGBA16_FLOAT,w,h,1,1);
        try { return device.createTextureView(tex); }
        catch (RuntimeException failed) { tex.close(); throw failed; }
    }

    private static final class Layer implements AutoCloseable {
        final int w, h;
        final GpuTextureView ping, pong;

        Layer(int w, int h) {
            this.w = w;
            this.h = h;
            ping = buffer("NeigeEngine emission horizontal",w,h);
            try { pong = buffer("NeigeEngine emission vertical",w,h); }
            catch (RuntimeException failed) { WorldShader.release(ping); throw failed; }
            targetBytes += 16L * w * h;
        }

        long blur(@NonNull Matrix4f matrix, @NonNull List<GpuTextureView> input, @NonNull GlowProfile cfg, int split) {
            var area = batch.area(matrix,w,h);
            long pixels = area.pixels();
            GlowShaders.VISIBLE.drawInto(ping,input,IDENTITY,new Vector4f(projectionA,projectionB,0,split),area,true);
            var from = List.of(ping);
            var back = List.of(pong);
            for (int i = 0; i < cfg.iterations(); i++) {
                float radius = cfg.radiusAt(i);
                int reach = cfg.reach(i);
                // Clear on first use and expand the scissor by the filter margin on every pass.
                area = area.spread(w,h,reach,0);
                pixels += area.pixels();
                GlowShaders.BLUR.drawInto(pong,from,IDENTITY,new Vector4f(radius,0,0,0),area,i==0);
                area = area.spread(w,h,0,reach);
                pixels += area.pixels();
                GlowShaders.BLUR.drawInto(ping,back,IDENTITY,new Vector4f(0,radius,0,0),area,false);
            }
            return pixels;
        }

        @Override public void close() {
            WorldShader.release(pong);
            WorldShader.release(ping);
        }
    }

    private static final class Targets implements AutoCloseable {
        final int w, h, divisor;
        final boolean hdr;
        final TextureTarget mask;
        final Layer[] buffers = new Layer[3];
        Targets(int w, int h, int scale, boolean hdr) {
            this.w=w; this.h=h; divisor=scale;
            this.hdr=hdr;
            width = Math.ceilDiv(w,scale);
            height = Math.ceilDiv(h,scale);
            mask = new TextureTarget("NeigeEngine emission",w,h,
                hdr ? GpuFormat.RGBA16_FLOAT : GpuFormat.RGBA8_UNORM,GpuFormat.D32_FLOAT);
            targetBytes = (hdr ? 12L : 8L) * w * h;
        }
        @NonNull Layer layer(int index) {
            if (buffers[index] == null) {
                int scale = divisor << index;
                buffers[index] = new Layer(Math.ceilDiv(w,scale),Math.ceilDiv(h,scale));
            }
            return buffers[index];
        }
        boolean matches(int x, int y, int scale) { return w==x && h==y && divisor==scale; }
        @Override public void close() {
            for (var layer : buffers) if (layer != null) layer.close();
            mask.destroyBuffers();
        }
    }

    private static void render(@NonNull com.mojang.blaze3d.pipeline.RenderTarget mask, @NonNull Matrix4f project) {
        var format = mask.getColorTextureView().texture().getFormat();
        var pipeline = (format == com.mojang.renderpearl.api.GpuFormat.RGBA16_FLOAT
            ? GlowShaders.HDR_MASK : GlowShaders.MASK).program();
        var parts = batch.parts;
        var uniforms = parts.stream().map(p -> RenderSystem.getDynamicUniforms().writeTransform(project,
            new Vector4f(p.intensity(), p.far(), p.mask() == null ? 0 : 1, 0))).toList();
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        int count = batch.vertices();
        var buffer = encoder.transientMemory().uploadGpu(batch.data.duplicate().flip(), 4L, GpuBuffer.USAGE_VERTEX);
        var textures = Minecraft.getInstance().getTextureManager();
        try (var pass = encoder.createRenderPass(() -> "NeigeEngine emission depth",
                mask.getColorTextureView(), Optional.of(new Vector4f()), mask.getDepthTextureView(), OptionalDouble.of(0))) {
            pass.setPipeline(pipeline);
            pass.setVertexBuffer(0, buffer);
            for (int i = 0; i < parts.size(); i++) {
                var part = parts.get(i);
                int end = i + 1 == parts.size() ? count : parts.get(i + 1).first();
                if (end <= part.first()) continue;
                var texture = textures.getTexture(part.texture());
                var weight = part.mask() == null ? texture : textures.getTexture(part.mask());
                pass.setUniform("ViewData", uniforms.get(i));
                pass.setUniform("Emission", texture.getTextureView(), texture.getSampler());
                pass.setUniform("Mask", weight.getTextureView(), weight.getSampler());
                pass.draw(end - part.first(), 1, part.first(), 0);
            }
        }
    }
}
