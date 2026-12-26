package pers.neige.engine.client.effect.screen;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.BooleanSupplier;
import lombok.NonNull;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;
import pers.neige.engine.common.nbt.NbtCompound;

/** Opt-in bloom of authored emission textures. Render targets belong to the render thread.
 * Nothing in the scene colour buffer, menus or the HUD participates in the light mask. */
public final class EntityGlow extends GlowRenderer {
    static final GlowBatch batch = new GlowBatch();
    static final BloomSettings.Quality QUALITY = BloomSettings.Quality.read(
        System.getProperty("neigeengine.bloom", "medium"));
    private static final int MAX_VERTICES = 262144, MAX_DRAWS = 128;
    private static @Nullable BooleanSupplier shaderPack;
    private static boolean checkedPack;
    static volatile int modelDraws, modelVertices, masks, fallbacks, dropped, layers;
    static volatile long targetBytes;
    static volatile GlowProfile defaults = GlowProfile.OFF, profile = GlowProfile.OFF;
    static volatile String error = "", active = "";
    private record Trigger(String id, GlowProfile value) {}
    private static volatile java.util.Map<String,Trigger> clips = java.util.Map.of();
    private static volatile boolean reset;
    static boolean accepting;
    static int idle;
    static volatile int frames, skipped, rejected, lastVertices, width, height;
    static volatile int handFrames, handVertices;
    static volatile long worldPixels, handPixels, fullPixels;
    static volatile float projectionA, projectionB;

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

    /** Invalidate cached mask sizes even when only the client resource pack changes. */
    public static void refresh() {
        if (!error.equals("profile")) error = "";
        reset = true;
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
            Class<?> api;
            try {
                api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            } catch (ClassNotFoundException older) {
                api = Class.forName("net.coderbot.iris.api.v0.IrisApi");
            }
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
        if (mask != null && !matches(texture, mask)) {
            mask = null;
            fallbacks++;
        }
        if (mask == null && emission == null) return output;
        modelDraws++;
        modelVertices += vertices;
        if (mask != null) masks++;
        return batch.collect(mask == null ? emission : texture, mask, output,
            settings.total() * (mask == null ? intensity : 1), settings.farShare(QUALITY));
    }

    public static void beginHands() {
        beginLayer();
    }

    public static void end() {
        accepting = false;
        batch.reset();
    }

    static void release() {
        releaseTargets();
        width = height = 0;
        targetBytes = 0;
    }

    public static void close() {
        end();
        release();
        closeShaders();
    }

    public static @NonNull JsonObject state() {
        var data = new JsonObject();
        var cfg = profile;
        data.addProperty("supported",true);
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
