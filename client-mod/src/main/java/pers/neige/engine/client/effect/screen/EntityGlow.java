package pers.neige.engine.client.effect.screen;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.List;
import java.util.function.BooleanSupplier;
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
    private static final BloomSettings.Quality QUALITY = BloomSettings.Quality.read(
        System.getProperty("neigeengine.bloom", "medium"));
    private static final int MAX_VERTICES = 262144, MAX_DRAWS = 128;
    private static @Nullable BooleanSupplier shaderPack;
    private static boolean checkedPack;
    private static volatile int modelDraws, modelVertices, masks, fallbacks, dropped, layers;
    private static volatile long targetBytes;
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
        modelDraws = modelVertices = masks = fallbacks = dropped = layers = 0;
        beginLayer();
    }

    private static void beginLayer() {
        batch.reset();
        checkedPack = false;
        accepting = QUALITY != BloomSettings.Quality.OFF && profile.strength() > 0 && error.isEmpty();
    }

    private static boolean ready() {
        if (accepting && !checkedPack) {
            if (shaderPack == null) shaderPack = detectShaderPack();
            accepting = !shaderPack.getAsBoolean();
            checkedPack = true;
        }
        return accepting;
    }

    private static @NonNull BooleanSupplier detectShaderPack() {
        try {
            var api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            var instance = api.getMethod("getInstance").invoke(null);
            var active = api.getMethod("isShaderPackInUse");
            return () -> {
                try {
                    return Boolean.TRUE.equals(active.invoke(instance));
                } catch (ReflectiveOperationException | LinkageError unavailable) {
                    return true;
                }
            };
        } catch (ClassNotFoundException absent) {
            return () -> false;
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return () -> true;
        }
    }

    public static @NonNull VertexConsumer capture(@NonNull Identifier texture, @NonNull Matrix4fc pose,
                                                  @NonNull VertexConsumer output) {
        return capture(texture,pose,output,1f);
    }

    public static @NonNull VertexConsumer capture(@NonNull Identifier texture, @NonNull Matrix4fc pose,
                                                  @NonNull VertexConsumer output, float intensity) {
        if (!profile.enabled() || !ready() || !(intensity>0 && intensity<=1)) return output;
        if (!profile.within(pose.m30(), pose.m31(), pose.m32())) { rejected++; return output; }
        return batch.collect(texture,null,output,intensity,0);
    }

    public static @NonNull VertexConsumer captureModel(@NonNull Identifier texture, @Nullable Identifier mask,
            @Nullable Identifier emission, @NonNull Matrix4fc pose, @NonNull VertexConsumer output,
            float intensity, @NonNull BloomSettings settings, int vertices) {
        if (!profile.models() || !ready() || (mask == null && emission == null)) return output;
        if (!profile.inRange(pose.m30(), pose.m31(), pose.m32())) { rejected++; return output; }
        if (modelDraws >= MAX_DRAWS || vertices > MAX_VERTICES - modelVertices || !batch.fits(vertices / 4)) {
            dropped++;
            return emission == null || !batch.fits(vertices / 4) ? output : capture(emission,pose,output,intensity);
        }
        if (mask != null) {
            var manager = Minecraft.getInstance().getTextureManager();
            var source = manager.getTexture(texture).getTexture();
            var weight = manager.getTexture(mask).getTexture();
            if (source.getWidth(0) != weight.getWidth(0) || source.getHeight(0) != weight.getHeight(0)) {
                mask = null;
                fallbacks++;
            }
        }
        if (mask == null && emission == null) return output;
        modelDraws++;
        modelVertices += vertices;
        if (mask != null) masks++;
        return batch.collect(mask == null ? emission : texture, mask, output,
            settings.total() * (mask == null ? intensity : 1), settings.farShare(QUALITY));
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
            batch.render(t.mask, matrix);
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

    public static void end() {
        accepting = false;
        batch.reset();
    }

    private static void release() {
        if (targets != null) targets.close();
        targets = null;
        width = height = 0;
        targetBytes = 0;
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

    public static @NonNull JsonObject state() {
        var data = new JsonObject();
        var cfg = profile;
        data.addProperty("enabled",cfg.enabled());
        data.addProperty("bloom-quality",QUALITY.name().toLowerCase(java.util.Locale.ROOT));
        data.addProperty("bloom-draws",modelDraws);
        data.addProperty("bloom-reserved-vertices",modelVertices);
        data.addProperty("bloom-masks",masks);
        data.addProperty("bloom-fallbacks",fallbacks);
        data.addProperty("bloom-dropped",dropped);
        data.addProperty("layers",layers);
        data.addProperty("target-bytes",targetBytes);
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
