package pers.neige.engine.client.effect.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.List;
import java.util.Optional;
import lombok.NonNull;
import lombok.val;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Fixed shaders only. Model data supplies two weights and texture coordinates. */
final class BloomShaders {
    private BloomShaders() {}

    private static final Matrix4f IDENTITY = new Matrix4f();

    private record Source(String vertex, String fragment) implements ShaderSource {
        public @NonNull String getShader(@NonNull Identifier id, @NonNull ShaderType type) {
            return type == ShaderType.VERTEX ? vertex : fragment;
        }
        public @Nullable CachedIncludeSource getInclude(@NonNull Identifier id) { return null; }
        public void close() {}
    }

    private static @NonNull CompiledRenderPipeline compile(@NonNull RenderPipeline pipeline, @NonNull String vertex,
                                                           @NonNull String fragment) {
        val shaders = new Source(vertex, fragment);
        val result = RenderSystem.getDevice().compilePipeline(pipeline, shaders, Runnable::run).join().finishCompile();
        if (result == null) throw new IllegalStateException("Unsupported bloom shader");
        return result;
    }

    /** The reduction, blur and RGB-only blend all use the same encoder and linear sampler. */
    static final class Filter {
        private final RenderPipeline pipeline;
        private final List<String> samplers;
        private final String fragment;
        private @Nullable CompiledRenderPipeline program;

        private Filter(String name, List<String> samplers, String fragment, ColorTargetState output) {
            this.samplers = samplers;
            this.fragment = fragment;
            val key = Identifier.fromNamespaceAndPath("neigeengine", "internal/" + name);
            val layout = BindGroupLayout.builder().withUniform("ViewData", UniformType.UNIFORM_BUFFER);
            samplers.forEach(s -> layout.withUniform(s, UniformType.COMBINED_IMAGE_SAMPLER));
            pipeline = RenderPipeline.builder().withLocation(key).withVertexShader(key).withFragmentShader(key)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false)
                .withColorTargetState(output).withBindGroupLayout(layout.build()).build();
        }

        void apply(CommandEncoder encoder, GpuTextureView target, Vector4f params, GpuTextureView... inputs) {
            if (program == null || program.isClosed()) program = compile(pipeline, WorldShader.VERTEX, fragment);
            val data = RenderSystem.getDynamicUniforms().writeTransform(IDENTITY, params);
            val sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            try (val pass = encoder.createRenderPass(() -> "NeigeEngine " + pipeline.getLocation(), target, Optional.empty())) {
                pass.setPipeline(program);
                pass.setUniform("ViewData", data);
                for (int i = 0; i < inputs.length; i++) pass.setUniform(samplers.get(i), inputs[i], sampler);
                pass.draw(3, 1, 0, 0);
            }
        }

        void close() {
            if (program != null && !program.isClosed()) program.close();
            program = null;
        }
    }

    private static final String VERTEX = """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        layout(location = 0) in vec3 Position;
        layout(location = 1) in vec2 UV0;
        layout(location = 0) out vec2 uv;
        layout(location = 1) out vec3 weights;
        layout(location = 2) out vec2 distanceToCamera;
        layout(std140) uniform Projection { mat4 ProjMat; };
        layout(std140) uniform ViewData {
            mat4 modelView;
            mat4 textureMatrix;
            vec4 params;
            vec3 modelOffset;
        };
        void main() {
            gl_Position = ProjMat * modelView * vec4(Position, 1.0);
            uv = UV0;
            weights = params.xyz;
            distanceToCamera = vec2(length(Position), max(length(Position.xz), abs(Position.y)));
        }
        """;
    private static final String FRAGMENT = """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        layout(location = 0) in vec2 uv;
        layout(location = 1) in vec3 weights;
        layout(location = 2) in vec2 distanceToCamera;
        layout(location = 0) out vec4 tight;
        #ifndef SINGLE_WIDTH
        layout(location = 1) out vec4 wide;
        #endif
        uniform sampler2D Source;
        uniform sampler2D Mask;
        layout(std140) uniform Fog {
            vec4 fogColor;
            vec2 environment;
            vec2 renderDistance;
            vec2 skyClouds;
        };
        float visibility(float d, vec2 bounds) {
            return 1.0 - clamp((d - bounds.x) / max(bounds.y - bounds.x, 0.001), 0.0, 1.0);
        }
        void main() {
            vec4 color = texture(Source, uv);
            float power = color.a;
            if (weights.z > 0.0) {
                vec4 mask = texture(Mask, uv);
                power *= max(max(mask.r, mask.g), mask.b) * mask.a;
            }
            power *= min(visibility(distanceToCamera.x, environment), visibility(distanceToCamera.y, renderDistance));
            // Reserve headroom for bright presets in normalized render targets.
            vec3 light = color.rgb * (power * 0.25);
            tight = vec4(light * weights.x, 0.0);
            #ifndef SINGLE_WIDTH
            wide = vec4(light * weights.y, 0.0);
            #endif
        }
        """;

    static @NonNull CompiledRenderPipeline capture(boolean single) {
        val key = Identifier.fromNamespaceAndPath("neigeengine", "internal/bloom_capture");
        val layout = BindGroupLayout.builder()
            .withUniform("Projection", UniformType.UNIFORM_BUFFER)
            .withUniform("ViewData", UniformType.UNIFORM_BUFFER)
            .withUniform("Fog", UniformType.UNIFORM_BUFFER)
            .withUniform("Source", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("Mask", UniformType.COMBINED_IMAGE_SAMPLER).build();
        // Same reversed depth test as the model. MAX avoids accumulating duplicate coplanar faces.
        val target = new ColorTargetState(BlendFunction.MAX);
        val pipeline = RenderPipeline.builder()
            .withLocation(key).withVertexShader(key).withFragmentShader(key)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
            .withPrimitiveTopology(PrimitiveTopology.QUADS).withCull(false)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(0, target).withBindGroupLayout(layout);
        if (!single) pipeline.withColorTargetState(1, target);
        val fragment = single ? FRAGMENT.replace("#version 330", "#version 330\n#define SINGLE_WIDTH") : FRAGMENT;
        return compile(pipeline.build(), VERTEX, fragment);
    }

    // Four bilinear taps cover all sixteen source pixels. A single quarter-size fetch skips thin lines.
    static final Filter REDUCE = new Filter("bloom_reduce", List.of("Image"), WorldShader.HEADER + """
        uniform sampler2D Image;
        void main() {
            vec2 d = params.xy;
            vec3 sum = texture(Image, uv + d).rgb + texture(Image, uv - d).rgb
                     + texture(Image, uv + vec2(d.x, -d.y)).rgb + texture(Image, uv + vec2(-d.x, d.y)).rgb;
            result = vec4(sum * 0.25, 0.0);
        }
        """, ColorTargetState.DEFAULT);

    static final Filter BLUR = new Filter("bloom_blur", List.of("Image"), WorldShader.HEADER + """
        uniform sampler2D Image;
        void main() {
            vec2 stepUV = params.xy;
            vec3 sum = texture(Image, uv).rgb * 0.22702703;
            sum += (texture(Image, uv + stepUV * 1.38461538).rgb
                  + texture(Image, uv - stepUV * 1.38461538).rgb) * 0.31621622;
            sum += (texture(Image, uv + stepUV * 3.23076923).rgb
                  + texture(Image, uv - stepUV * 3.23076923).rgb) * 0.07027027;
            result = vec4(sum, 0.0);
        }
        """, ColorTargetState.DEFAULT);

    static final Filter COMBINE = new Filter("bloom_combine", List.of("Tight", "Wide", "Outer"),
        WorldShader.HEADER + """
        uniform sampler2D Tight;
        uniform sampler2D Wide;
        uniform sampler2D Outer;
        void main() {
            vec3 light = texture(Tight, uv).rgb;
            light += params.x * texture(Wide, uv).rgb + params.y * texture(Outer, uv).rgb;
            result = vec4(1.0 - exp(-4.0 * light), 0.0);
        }
        """, new ColorTargetState(Optional.of(new BlendFunction(BlendFactor.ONE_MINUS_DST_COLOR, BlendFactor.ONE)),
            GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR));
}
