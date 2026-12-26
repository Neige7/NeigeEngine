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
        uniform sampler2D Emission;
        uniform sampler2D Mask;
        void main() {
            vec4 pixel = texture(Emission, uv);
            vec3 light = pixel.rgb * pixel.a * power.x;
            if (power.z > 0.0) {
                vec4 mask = texture(Mask, uv);
                light *= max(max(mask.r, mask.g), mask.b) * mask.a;
            }
            if (pixel.a < 0.001 || max(max(light.r, light.g), light.b) < 0.00001) discard;
            // Total radiance in HDR, fraction for the wide kernel in alpha.
            result = vec4(light, power.y);
        }
        """;
    static final WorldShader MASK = new WorldShader("emission", List.of("Emission", "Mask"),
        MASK_VERTEX, MASK_FRAGMENT, ColorTargetState.DEFAULT, true);
    static final WorldShader HDR_MASK = new WorldShader("emission_hdr", List.of("Emission", "Mask"),
        MASK_VERTEX, MASK_FRAGMENT, HDR, true);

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
        vec4 visible(vec2 pos) {
            float z = texture(EmitterDepth, pos).r;
            float scene = distanceAt(texture(SceneDepth, pos).r);
            float light = distanceAt(z);
            float threshold = clamp(0.002 * light, 0.002, 0.04);
            if (z <= 0.0 || light > scene + threshold) return vec4(0.0);
            vec4 pixel = texture(Emission, pos);
            float share = params.w > 0.0 ? pixel.a : 1.0 - pixel.a;
            return share > 0.0 ? vec4(pixel.rgb * share, z) : vec4(0.0);
        }
        void main() {
            if (params.w == 0.0) {
                result = visible(uv);
                return;
            }
            // Split by emitter before filtering. A legacy light must never enter the wide layer.
            vec2 size = vec2(textureSize(Emission, 0));
            vec2 d = max(vec2(0.5), 0.25 * fwidth(uv) * size);
            vec4 a = visible((floor(uv * size - d) + 0.5) / size);
            vec4 b = visible((floor(uv * size + d) + 0.5) / size);
            vec4 c = visible((floor(uv * size + vec2(-d.x,d.y)) + 0.5) / size);
            vec4 e = visible((floor(uv * size + vec2(d.x,-d.y)) + 0.5) / size);
            result = vec4((a.rgb + b.rgb + c.rgb + e.rgb) * 0.25, max(max(a.a,b.a),max(c.a,e.a)));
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

    static final WorldShader COMBINE = new WorldShader("emission_composite", List.of("Light", "Wide", "Outer", "SceneDepth"),
        WorldShader.VERTEX, WorldShader.HEADER + DEPTH + """
        uniform sampler2D Light;
        uniform sampler2D Wide;
        uniform sampler2D Outer;
        vec3 halo(vec4 light, float scene) {
            float source = distanceAt(light.a);
            float delta = source - scene;
            float bias = clamp(0.003 * source, 0.002, 0.06);
            float visibility = 1.0 - smoothstep(bias, bias + 0.02, delta);
            return light.rgb * visibility;
        }
        void main() {
            float scene = distanceAt(texture(SceneDepth, uv).r);
            vec3 color = halo(texture(Light, uv), scene);
            if (params.w > 0.0) {
                vec3 wide = halo(texture(Wide, uv), scene);
                if (params.w > 1.0) wide = mix(wide, halo(texture(Outer, uv), scene), 0.3);
                color += wide;
            }
            result = vec4(color * params.z, 0.0);
        }
        """, new ColorTargetState(BlendFunction.ADDITIVE), false);

    static void close() {
        MASK.close();
        HDR_MASK.close();
        VISIBLE.close();
        BLUR.close();
        COMBINE.close();
    }
}
