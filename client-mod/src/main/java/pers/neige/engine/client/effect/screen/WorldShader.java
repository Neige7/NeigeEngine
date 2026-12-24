package pers.neige.engine.client.effect.screen;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.List;
import java.util.Optional;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** All programs are constants in the Mod. No pack, network or preset can furnish source. */
final class WorldShader {
    static final @NonNull String VERTEX = """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        layout(location = 0) out vec2 uv;
        void main() {
            uv = vec2(gl_VertexIndex == 1 ? 2.0 : 0.0, gl_VertexIndex == 2 ? 2.0 : 0.0);
            gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
        }
        """;
    static final @NonNull String HEADER = """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        layout(location = 0) in vec2 uv;
        layout(location = 0) out vec4 result;
        // Match DynamicGpuData.Transform.write in 26.3, including the intervening texture matrix.
        layout(std140) uniform ViewData {
            mat4 clipToWorld;
            mat4 textureMatrix;
            vec4 params;
            vec3 modelOffset;
        };
        """;
    static final @NonNull WorldShader SKY = new WorldShader("sky",
        List.of("East", "West", "Up", "Down", "South", "North"), HEADER + ShaderSources.SKY);
    static final @NonNull WorldShader POST = new WorldShader("post", List.of("Scene"), HEADER + ShaderSources.POST);

    private final @NonNull RenderPipeline pipeline;
    private @Nullable CompiledRenderPipeline compiled;
    private final @NonNull List<String> samplers;
    private final @NonNull String fragment;
    private final @NonNull String vertex;

    private WorldShader(@NonNull String name, @NonNull List<String> samplers, @NonNull String fragment) {
        this(name, samplers, VERTEX, fragment, ColorTargetState.DEFAULT, false);
    }

    WorldShader(@NonNull String name, @NonNull List<String> samplers, @NonNull String vertex, @NonNull String fragment,
                @NonNull ColorTargetState output, boolean geometry) {
        this.vertex = vertex;
        this.samplers = samplers;
        this.fragment = fragment;
        val key = Identifier.fromNamespaceAndPath("neigeengine", "internal/" + name);
        val layout = BindGroupLayout.builder().withUniform("ViewData", UniformType.UNIFORM_BUFFER);
        samplers.forEach(sampler -> layout.withUniform(sampler, UniformType.COMBINED_IMAGE_SAMPLER));
        val builder = RenderPipeline.builder()
            .withLocation(key).withVertexShader(key).withFragmentShader(key)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false)
            .withColorTargetState(output).withBindGroupLayout(layout.build());
        if (geometry) builder.withVertexBinding(0, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX)
            .withDepthStencilState(com.mojang.renderpearl.api.pipeline.DepthStencilState.DEFAULT);
        pipeline = builder.build();
    }

    static @NonNull GpuTextureView allocate(@NonNull String label, int width, int height) {
        val device = RenderSystem.getDevice();
        val texture = device.createTexture(label, GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
            GpuFormat.RGBA8_UNORM, width, height, 1, 1);
        try {
            return device.createTextureView(texture);
        } catch (RuntimeException error) {
            texture.close();
            throw error;
        }
    }

    static void release(@NonNull GpuTextureView view) {
        val texture = view.texture();
        view.close();
        texture.close();
    }

    void close() {
        if (compiled != null && !compiled.isClosed()) compiled.close();
        compiled = null;
    }

    @NonNull CompiledRenderPipeline program() {
        val device = RenderSystem.getDevice();
        if (compiled == null || compiled.isClosed()) {
            val source = new ShaderSource() {
                public @NonNull String getShader(@NonNull Identifier id, @NonNull ShaderType kind) {
                    return kind == ShaderType.VERTEX ? vertex : fragment;
                }
                public @Nullable CachedIncludeSource getInclude(@NonNull Identifier id) { return null; }
                public void close() {}
            };
            compiled = device.compilePipeline(pipeline, source, Runnable::run).join().finishCompile();
            if (compiled == null) throw new IllegalStateException("Unsupported shader");
        }
        return compiled;
    }

    void draw(@NonNull List<GpuTextureView> textures, @NonNull Matrix4f transform, @NonNull Vector4f params) {
        drawInto(Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView(), textures, transform, params);
    }

    void drawInto(@NonNull GpuTextureView target, @NonNull List<GpuTextureView> textures, @NonNull Matrix4f transform,
                  @NonNull Vector4f params) {
        drawInto(target, textures, transform, params, null, false);
    }

    void drawInto(@NonNull GpuTextureView target, @NonNull List<GpuTextureView> textures, @NonNull Matrix4f transform,
                  @NonNull Vector4f params, @Nullable GlowArea bounds, boolean clear) {
        val device = RenderSystem.getDevice();
        val shader = program();
        val uniforms = RenderSystem.getDynamicUniforms().writeTransform(transform, params);
        try (val pass = device.createCommandEncoder().createRenderPass(() -> "NeigeEngine " + pipeline.getLocation(),
            target, clear ? Optional.of(new Vector4f()) : Optional.empty())) {
            pass.setPipeline(shader);
            if (bounds != null) pass.enableScissor(bounds.x(),bounds.y(),bounds.width(),bounds.height());
            pass.setUniform("ViewData", uniforms);
            for (int i = 0; i < samplers.size(); i++) {
                val input = textures.get(i);
                val mode = input.texture().getFormat().hasDepthAspect() ? FilterMode.NEAREST : FilterMode.LINEAR;
                pass.setUniform(samplers.get(i), input, RenderSystem.getSamplerCache().getClampToEdge(mode));
            }
            pass.draw(3, 1, 0, 0);
        }
    }
}
