package pers.neige.engine.client.effect.screen;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import pers.neige.engine.common.nbt.NbtCompound;

/** Opt-in bloom of authored emission textures. Render targets belong to the render thread.
 * Nothing in the scene colour buffer, menus or the HUD participates in the light mask. */
public final class EntityGlow {
    private static final GlowBatch batch = new GlowBatch();
    private static volatile GlowProfile defaults = GlowProfile.OFF, profile = GlowProfile.OFF;
    private static volatile String error = "", active = "";
    private record Trigger(String id, GlowProfile value) {}
    private static volatile java.util.Map<String,Trigger> clips = java.util.Map.of();
    private static volatile boolean reset;
    private static boolean accepting;
    private static @Nullable Targets targets;
    private static int idle;
    private static volatile int frames, skipped, rejected, lastVertices, width, height;
    private static volatile int handFrames, handVertices;
    private static volatile long worldPixels, handPixels, fullPixels;
    private static volatile float projectionA, projectionB;
    private static final Matrix4f IDENTITY = new Matrix4f();

    private EntityGlow() {}

    public static void configure(@Nullable NbtCompound catalog) {
        defaults = profile = GlowProfile.OFF;
        clips = java.util.Map.of();
        active = "";
        error = "";
        reset = true;
        var preset = catalog == null ? null : catalog.getCompound("entity-glow");
        if (preset == null || !"entity-glow".equals(preset.getString("type",""))) return;
        try {
            defaults = profile = GlowProfile.OFF.change(preset.getString("settings",""));
            var next = new java.util.HashMap<String,Trigger>();
            for (var key : catalog.values().keySet()) {
                var definition = catalog.getCompound(key);
                if (definition == null || !definition.contains("on-local-clips")
                        || !"entity-glow".equals(definition.getString("type",""))) continue;
                var trigger = new Trigger(key, defaults.change(definition.getString("settings","")));
                for (var name : definition.getString("on-local-clips","").split(",", -1)) {
                    if (name.isBlank() || name.length() > 128 || next.size() >= 512 || next.put(name,trigger)!=null)
                        throw new IllegalArgumentException("Invalid glow clip");
                }
            }
            clips = java.util.Map.copyOf(next);
        } catch (IllegalArgumentException invalid) { error = "profile"; defaults = profile = GlowProfile.OFF; }
    }

    public static void animation(int entityId, @NonNull String clip) {
        var trigger = clips.get(clip);
        if (trigger == null) return;
        var player = Minecraft.getInstance().player;
        if (player != null && player.getId() == entityId) {
            profile = trigger.value;
            active = trigger.id;
        }
    }

    public static boolean command(@NonNull String name, @NonNull String command) {
        try {
            profile = command.equals("default") ? defaults : profile.change(command);
            active = command.equals("default") ? "" : name;
            return true;
        } catch (IllegalArgumentException invalid) { return false; }
    }

    public static void stop(@NonNull String name) {
        if (name.equals("*") || name.equals(active)) { profile = defaults; active = ""; }
    }

    public static void begin() {
        if (reset) {
            reset = false;
            close();
        }
        lastVertices = handVertices = 0;
        beginLayer();
    }

    private static void beginLayer() {
        batch.reset();
        accepting = profile.enabled() && profile.strength() > 0 && error.isEmpty();
    }

    public static @NonNull VertexConsumer capture(@NonNull Identifier texture, @NonNull Matrix4fc pose,
                                                  @NonNull VertexConsumer output) {
        return capture(texture,pose,output,1f);
    }

    public static @NonNull VertexConsumer capture(@NonNull Identifier texture, @NonNull Matrix4fc pose,
                                                  @NonNull VertexConsumer output, float intensity) {
        if (!accepting || !(intensity>0 && intensity<=1)) return output;
        if (!profile.within(pose.m30(), pose.m31(), pose.m32())) { rejected++; return output; }
        return batch.collect(texture,output,intensity);
    }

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

    public static void beginHands() {
        beginLayer();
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
        if (color == null || depth == null || !cfg.enabled() || !ScreenPreset.supportsTarget(
                color.getWidth(0), color.getHeight(0), color.texture().getFormat() == GpuFormat.RGBA8_UNORM)) {
            skipped++;
            return;
        }
        int w = color.getWidth(0), h = color.getHeight(0), scale = cfg.divisor(w,h);
        try {
            idle = 0;
            if (targets != null && !targets.matches(w,h,scale)) release();
            if (targets == null) targets = new Targets(w,h,scale);
            var t = targets;
            batch.render(t.mask, matrix);
            var area = batch.area(matrix,width,height);
            long pixels = area.pixels();
            // 26.3 uses reversed depth with zero at the far plane.
            projectionA = projection.m22();
            projectionB = projection.m32();
            var distances = new Vector4f(projectionA,projectionB,cfg.strength(),0);
            GlowShaders.VISIBLE.drawInto(t.ping,List.of(t.mask.getColorTextureView(),t.mask.getDepthTextureView(),depth),
                IDENTITY,distances,area,true);
            var from = List.of(t.ping);
            var back = List.of(t.pong);
            for (int i = 0; i < cfg.iterations(); i++) {
                float radius = cfg.radiusAt(i);
                int reach = (int)Math.ceil(radius * 1.231f) + 1;
                // Clear both destinations on first use per layer. Subsequent draws
                // overwrite a strictly nonshrinking region, including the filter margin.
                area = area.spread(width,height,reach,0);
                pixels += area.pixels();
                // The renderer retains the previous uniform object for deduplication.
                // Each pass needs a distinct snapshot, even when it reuses a framebuffer.
                GlowShaders.BLUR.drawInto(t.pong,from,IDENTITY,new Vector4f(radius,0,0,0),area,i==0);
                area = area.spread(width,height,0,reach);
                pixels += area.pixels();
                GlowShaders.BLUR.drawInto(t.ping,back,IDENTITY,new Vector4f(0,radius,0,0),area,false);
            }
            GlowShaders.COMBINE.drawInto(color,List.of(t.ping,depth),IDENTITY,distances);
            fullPixels = (long)width * height * (1+2*cfg.iterations());
            if (hands) { handFrames++; handPixels = pixels; }
            else { frames++; worldPixels = pixels; }
        } catch (RuntimeException failure) {
            error = failure.getClass().getSimpleName();
            java.util.logging.Logger.getLogger("NeigeEngine").log(java.util.logging.Level.WARNING,
                "Entity glow disabled until resource reload",failure);
            release();
        }
    }

    public static void end() {
        accepting = false;
        batch.reset();
    }

    private static void release() {
        if (targets != null) targets.close();
        targets = null;
        width = height = 0;
    }

    public static void close() {
        end();
        release();
        GlowShaders.close();
    }

    private static GpuTextureView buffer(String name, int w, int h) {
        var device = RenderSystem.getDevice();
        var tex = device.createTexture(name,GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING,
            GpuFormat.RGBA16_FLOAT,w,h,1,1);
        try { return device.createTextureView(tex); }
        catch (RuntimeException failed) { tex.close(); throw failed; }
    }

    private static final class Targets implements AutoCloseable {
        final int w, h, divisor;
        final TextureTarget mask;
        final GpuTextureView ping, pong;
        Targets(int w, int h, int scale) {
            this.w=w; this.h=h; divisor=scale;
            width = Math.ceilDiv(w,scale);
            height = Math.ceilDiv(h,scale);
            mask = new TextureTarget("NeigeEngine emission",w,h,GpuFormat.RGBA8_UNORM,GpuFormat.D32_FLOAT);
            try {
                ping = buffer("NeigeEngine emission horizontal",width,height);
                try { pong = buffer("NeigeEngine emission vertical",width,height); }
                catch (RuntimeException failed) { WorldShader.release(ping); throw failed; }
            } catch (RuntimeException failed) { mask.destroyBuffers(); throw failed; }
        }
        boolean matches(int x, int y, int scale) { return w==x && h==y && divisor==scale; }
        @Override public void close() {
            WorldShader.release(pong);
            WorldShader.release(ping);
            mask.destroyBuffers();
        }
    }

    public static @NonNull JsonObject state() {
        var data = new JsonObject();
        var cfg = profile;
        data.addProperty("enabled",cfg.enabled());
        data.addProperty("triggers",clips.size());
        data.addProperty("active",active);
        data.addProperty("strength",cfg.strength());
        data.addProperty("radius",cfg.radius());
        data.addProperty("range",cfg.range());
        data.addProperty("quality",cfg.quality());
        data.addProperty("passes",cfg.passes());
        data.addProperty("iterations",cfg.iterations());
        data.addProperty("width",width);
        data.addProperty("height",height);
        data.addProperty("frames",frames);
        data.addProperty("skipped",skipped);
        data.addProperty("rejected",rejected);
        data.addProperty("vertices",lastVertices);
        data.addProperty("hand-frames",handFrames);
        data.addProperty("hand-vertices",handVertices);
        data.addProperty("hand-pixels", handPixels);
        data.addProperty("world-pixels", worldPixels);
        data.addProperty("full-pixels", fullPixels);
        data.addProperty("overflows",batch.overflows);
        data.addProperty("projection-a",projectionA);
        data.addProperty("projection-b",projectionB);
        data.addProperty("error",error);
        return data;
    }
}
