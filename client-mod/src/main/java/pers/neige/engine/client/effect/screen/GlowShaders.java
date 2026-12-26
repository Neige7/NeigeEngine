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

    static final WorldShader MASK = new WorldShader("emission", List.of("Emission"), """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        layout(location=0) in vec3 Position;
        layout(location=1) in vec2 UV0;
        layout(location=0) out vec2 uv;
        layout(location=1) flat out float power;
        layout(std140) uniform ViewData {
            mat4 project;
            mat4 textureMatrix;
            vec4 params;
            vec3 modelOffset;
        };
        void main() {
            gl_Position = project * vec4(Position, 1.0);
            uv = UV0;
            power = params.x;
        }
        """, """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        layout(location=0) in vec2 uv;
        layout(location=1) flat in float power;
        layout(location=0) out vec4 result;
        uniform sampler2D Emission;
        void main() {
            vec4 pixel = texture(Emission, uv);
            vec3 light = pixel.rgb * pixel.a * power;
            if (pixel.a < 0.001 || max(max(light.r, light.g), light.b) < 0.00001) discard;
            result = vec4(light, 1.0);
        }
        """, ColorTargetState.DEFAULT, true);

    // Depth = B / distance - A. Recover A and B from the projection used to draw this frame.
    private static final String DEPTH = """
        uniform sampler2D SceneDepth;
        float distanceAt(float z) {
            return params.y / max(z + params.x, 0.00000001);
        }
        """;
    static final WorldShader VISIBLE = new WorldShader("emission_visible",
        List.of("Emission", "EmitterDepth", "SceneDepth"), WorldShader.VERTEX, WorldShader.HEADER + DEPTH + """
        uniform sampler2D Emission;
        uniform sampler2D EmitterDepth;
        void main() {
            float z = texture(EmitterDepth, uv).r;
            float scene = distanceAt(texture(SceneDepth, uv).r);
            float light = distanceAt(z);
            float threshold = clamp(0.002 * light, 0.002, 0.04);
            result = z > 0.0 && light <= scene + threshold
                ? vec4(texture(Emission, uv).rgb, z) : vec4(0.0);
        }
        """, HDR, false);

    static final WorldShader BLUR = new WorldShader("emission_blur", List.of("Light"),
        WorldShader.VERTEX, WorldShader.HEADER + """
        uniform sampler2D Light;
        void main() {
            vec2 axis = params.xy / vec2(textureSize(Light, 0));
            vec4 a = texture(Light, uv);
            vec4 b = texture(Light, uv - axis * 0.384615);
            vec4 c = texture(Light, uv + axis * 0.384615);
            vec4 d = texture(Light, uv - axis * 1.230769);
            vec4 e = texture(Light, uv + axis * 1.230769);
            vec3 color = 0.227027 * a.rgb + 0.316216 * (b.rgb + c.rgb) + 0.070270 * (d.rgb + e.rgb);
            float nearest = max(a.a, max(max(b.a, c.a), max(d.a, e.a)));
            result = max(max(color.r, color.g), color.b) > 0.00001 ? vec4(color, nearest) : vec4(0.0);
        }
        """, HDR, false);

    static final WorldShader COMBINE = new WorldShader("emission_composite", List.of("Light", "SceneDepth"),
        WorldShader.VERTEX, WorldShader.HEADER + DEPTH + """
        uniform sampler2D Light;
        void main() {
            vec4 light = texture(Light, uv);
            float source = distanceAt(light.a);
            float delta = source - distanceAt(texture(SceneDepth, uv).r);
            float bias = clamp(0.003 * source, 0.002, 0.06);
            float visibility = 1.0 - smoothstep(bias, bias + 0.02, delta);
            result = vec4(light.rgb * params.z * visibility, 0.0);
        }
        """, new ColorTargetState(BlendFunction.ADDITIVE), false);

    static void close() {
        MASK.close();
        VISIBLE.close();
        BLUR.close();
        COMBINE.close();
    }
}
