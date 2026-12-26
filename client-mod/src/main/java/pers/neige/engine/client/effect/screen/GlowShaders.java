package pers.neige.engine.client.effect.screen;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import java.util.List;
import java.util.Optional;

/** Private render-pearl programs. Alpha carries reversed scene depth between blur passes.
 *  Model colours come exclusively from the authored emission layer. */
final class GlowShaders {
    private GlowShaders() {}

    private static final ColorTargetState HDR = new ColorTargetState(Optional.empty(), GpuFormat.RGBA16_FLOAT, 15);

    private static final String MASK_VERTEX = """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        layout(location=0) in vec3 Position;
        layout(location=1) in vec2 UV0;
        layout(location=0) out vec2 uv;
        layout(location=1) flat out vec3 power;
        layout(std140) uniform ViewData {
            mat4 project;
            mat4 textureMatrix;
            vec4 params;
            vec3 modelOffset;
        };
        void main() {
            gl_Position = project * vec4(Position, 1.0);
            uv = UV0;
            power = params.xyz;
        }
        """;
    private static final String MASK_FRAGMENT = """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        layout(location=0) in vec2 uv;
        layout(location=1) flat in vec3 power;
        layout(location=0) out vec4 result;
        """ + GlowSources.MASK;
    static final WorldShader MASK = new WorldShader("emission", List.of("Emission", "Mask"),
        MASK_VERTEX, MASK_FRAGMENT, ColorTargetState.DEFAULT, true);
    static final WorldShader HDR_MASK = new WorldShader("emission_hdr", List.of("Emission", "Mask"),
        MASK_VERTEX, MASK_FRAGMENT, HDR, true);

    private static final String DEPTH = "float depthAt(float z) { return z; }\n" + GlowSources.DEPTH;
    static final WorldShader VISIBLE = new WorldShader("emission_visible",
        List.of("Emission", "EmitterDepth", "SceneDepth"), WorldShader.VERTEX, WorldShader.HEADER + DEPTH + GlowSources.VISIBLE, HDR, false);

    static final WorldShader BLUR = new WorldShader("emission_blur", List.of("Light"),
        WorldShader.VERTEX, WorldShader.HEADER + GlowSources.BLUR, HDR, false);

    static final WorldShader COMBINE = new WorldShader("emission_composite", List.of("Light", "Wide", "Outer", "SceneDepth"),
        WorldShader.VERTEX, WorldShader.HEADER + DEPTH + GlowSources.COMBINE,
        new ColorTargetState(BlendFunction.ADDITIVE), false);

    static void close() {
        MASK.close();
        HDR_MASK.close();
        VISIBLE.close();
        BLUR.close();
        COMBINE.close();
    }
}
