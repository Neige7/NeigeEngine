package pers.neige.engine.client.effect.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Render-thread only. Collect during world geometry preparation and resolve against final opaque depth. */
public final class ModelBloom {
    private static final BloomSettings.Quality QUALITY = BloomSettings.Quality.read(
        System.getProperty("neigeengine.bloom", "medium"));
    private static final boolean SINGLE = QUALITY == BloomSettings.Quality.LOW;
    private static final boolean OUTER = QUALITY == BloomSettings.Quality.HIGH;
    private static final int MAX_VERTICES = 262144, MAX_DRAWS = 128;
    private static final List<ModelBloom> draws = new ArrayList<>();
    private static @Nullable LevelRenderState level;
    private static @Nullable StagedVertexBuffer buffer;
    private static @Nullable CompiledRenderPipeline pipeline;
    private static @Nullable BooleanSupplier shaderPack;
    private static @Nullable Matrix4f view;
    private static int vertices, idle;
    private static boolean failed;
    private static final List<GpuTextureView> targets = new ArrayList<>();

    private final @NonNull Identifier source;
    private final @Nullable Identifier mask;
    private final @NonNull BloomSettings settings;
    private final StagedVertexBuffer.Draw draw;
    private final VertexConsumer out;

    private ModelBloom(@NonNull Identifier source, @Nullable Identifier mask, @NonNull BloomSettings settings) {
        this.source = source;
        this.mask = mask;
        this.settings = settings;
        draw = buffer.appendDraw(DefaultVertexFormat.POSITION_TEX, PrimitiveTopology.QUADS);
        out = buffer.getVertexBuilder(draw);
    }

    public static boolean enabled() {
        return QUALITY != BloomSettings.Quality.OFF && !failed;
    }

    public static void begin(@NonNull SubmitCustomGeometryEvent event) {
        if (!draws.isEmpty()) close();
        level = event.getLevelRenderState();
    }

    public static @Nullable ModelBloom capture(@NonNull Identifier source, @Nullable Identifier mask,
                                               @NonNull BloomSettings settings) {
        if (!enabled() || level == null || draws.size() >= MAX_DRAWS || vertices >= MAX_VERTICES) return null;
        try {
            if (draws.isEmpty()) {
                if (shaderPack == null) shaderPack = detectShaderPack();
                if (shaderPack.getAsBoolean()) {
                    level = null;
                    return null;
                }
                if (buffer == null) buffer = new StagedVertexBuffer(() -> "NeigeEngine bloom", 65536);
                view = RenderSystem.getModelViewMatrixCopy();
            }
            val writer = new ModelBloom(source, mask, settings);
            draws.add(writer);
            return writer;
        } catch (RuntimeException error) {
            disable(error);
            return null;
        }
    }

    public void vertex(@NonNull Matrix4f matrix, float x, float y, float z, float u, float v) {
        if (vertices >= MAX_VERTICES || failed) return;
        try {
            out.addVertex(matrix, x, y, z).setUv(u, v);
            vertices++;
        } catch (RuntimeException error) {
            disable(error);
        }
    }

    public static void finish(@NonNull RenderLevelStageEvent.AfterLevel event) {
        if (level != event.getLevelRenderState()) return;
        level = null;
        if (draws.isEmpty()) return;
        try {
            buffer.upload();
            val main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            val color = main.getColorTextureView();
            val depth = main.getDepthTextureView();
            if (vertices > 0 && color != null && depth != null && ScreenPreset.supportsTarget(
                    color.getWidth(0), color.getHeight(0), color.texture().getFormat() == GpuFormat.RGBA8_UNORM)) {
                render(color, depth);
                idle = 0;
            }
            buffer.endFrame();
            clear();
        } catch (RuntimeException error) {
            disable(error);
        }
    }

    private record Batch(StagedVertexBuffer.ExecuteInfo info, GpuBuffer indices, AbstractTexture source,
                         AbstractTexture mask, GpuBufferSlice uniforms) {}

    private static void render(@NonNull GpuTextureView color, @NonNull GpuTextureView depth) {
        int width = color.getWidth(0), height = color.getHeight(0);
        if (pipeline == null || pipeline.isClosed()) pipeline = BloomShaders.capture(SINGLE);
        resize(width, height);
        val textures = Minecraft.getInstance().getTextureManager();
        val batches = new ArrayList<Batch>(draws.size());
        for (val writer : draws) if (!writer.draw.isEmpty()) buffer.requestIndexCount(writer.draw);
        // Resolve all uploads and index-buffer growth before opening a render pass.
        for (val writer : draws) {
            if (writer.draw.isEmpty()) continue;
            val info = buffer.getExecuteInfo(writer.draw);
            val source = textures.getTexture(writer.source);
            val mask = writer.mask == null ? source : textures.getTexture(writer.mask);
            if (mask.getTexture().getWidth(0) != source.getTexture().getWidth(0)
                || mask.getTexture().getHeight(0) != source.getTexture().getHeight(0)) continue;
            val light = writer.settings;
            val params = new Vector4f(SINGLE ? light.near() + light.far() : light.near(),
                SINGLE ? 0 : light.far(), writer.mask == null ? 0 : 1, 0);
            batches.add(new Batch(info, info.indexBuffer(), source, mask,
                RenderSystem.getDynamicUniforms().writeTransform(view, params)));
        }
        if (batches.isEmpty()) return;
        val descriptor = RenderPassDescriptor.builder(() -> "NeigeEngine bloom sources")
            .withColorAttachment(targets.getFirst(), Optional.of(new Vector4f()));
        if (!SINGLE) descriptor.withColorAttachment(targets.get(1), Optional.of(new Vector4f()));
        val attachments = descriptor.withDepthAttachment(depth).build();
        val encoder = RenderSystem.getDevice().createCommandEncoder();
        try (val pass = encoder.createRenderPass(attachments)) {
            pass.setPipeline(pipeline);
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform("Fog", RenderSystem.getShaderFog());
            for (val batch : batches) {
                val info = batch.info;
                pass.setVertexBuffer(0, info.vertexBuffer().slice());
                pass.setIndexBuffer(batch.indices, info.indexType());
                pass.setUniform("ViewData", batch.uniforms);
                pass.setUniform("Source", batch.source.getTextureView(), batch.source.getSampler());
                pass.setUniform("Mask", batch.mask.getTextureView(), batch.mask.getSampler());
                pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
            }
        }
        float step = 1.15f * Math.max(.65f, height / 1080f);
        val near = blur(encoder, targets.getFirst(), SINGLE ? 1 : 2, step);
        var far = near;
        if (!SINGLE) {
            val reduced = targets.get(5);
            BloomShaders.REDUCE.apply(encoder, reduced, new Vector4f(1f / width, 1f / height, 0, 0), targets.get(1));
            far = blur(encoder, reduced, 4, step * 1.45f);
        }
        val outer = OUTER ? blur(encoder, far, 6, step) : far;
        BloomShaders.COMBINE.apply(encoder, color, new Vector4f(SINGLE ? 0 : OUTER ? .7f : 1,
            OUTER ? .3f : 0, 0, 0), near, far, outer);
    }

    private static @NonNull GpuTextureView blur(CommandEncoder encoder, GpuTextureView input, int index, float step) {
        val horizontal = targets.get(index);
        val vertical = targets.get(index + 1);
        BloomShaders.BLUR.apply(encoder, horizontal, new Vector4f(step / horizontal.getWidth(0), 0, 0, 0), input);
        BloomShaders.BLUR.apply(encoder, vertical, new Vector4f(0, step / vertical.getHeight(0), 0, 0), horizontal);
        return vertical;
    }

    private static void resize(int width, int height) {
        if (!targets.isEmpty() && targets.getFirst().getWidth(0) == width && targets.getFirst().getHeight(0) == height) return;
        releaseTargets();
        // Full-size source(s), then a horizontal/vertical pair for each smaller scale.
        int last = OUTER ? 8 : SINGLE ? 2 : 4;
        for (int scale = 1; scale <= last; scale *= 2) {
            int count = SINGLE && scale == 1 ? 1 : 2;
            for (int i = 0; i < count; i++) targets.add(WorldShader.allocate("NeigeEngine bloom " + scale + "/" + i,
                Math.ceilDiv(width, scale), Math.ceilDiv(height, scale), GpuTexture.USAGE_RENDER_ATTACHMENT));
        }
    }

    private static @NonNull BooleanSupplier detectShaderPack() {
        try {
            val api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            val instance = api.getMethod("getInstance").invoke(null);
            val active = api.getMethod("isShaderPackInUse");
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

    private static void disable(@NonNull RuntimeException error) {
        failed = true;
        org.slf4j.LoggerFactory.getLogger("NeigeEngine").warn("Model bloom disabled", error);
        close();
    }

    private static void clear() {
        draws.clear();
        vertices = 0;
        view = null;
    }

    private static void releaseTargets() {
        targets.forEach(WorldShader::release);
        targets.clear();
    }

    public static void afterFrame() {
        level = null;
        if (!draws.isEmpty() || buffer != null && ++idle >= 120) close();
    }

    public static void close() {
        clear();
        level = null;
        idle = 0;
        releaseTargets();
        if (buffer != null) buffer.close();
        buffer = null;
        if (pipeline != null && !pipeline.isClosed()) pipeline.close();
        pipeline = null;
        BloomShaders.REDUCE.close();
        BloomShaders.BLUR.close();
        BloomShaders.COMBINE.close();
    }
}
