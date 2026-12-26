package pers.neige.engine.client.effect.screen;

/** Both backends store near = 1 and far = 0 in the blur targets. */
final class GlowSources {
    private GlowSources() {}

    static final String MASK = """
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
    static final String DEPTH = """
        uniform sampler2D SceneDepth;
        float distanceAt(float z) {
            return params.y / max(z + params.x, 0.00000001);
        }
        """;
    static final String VISIBLE = """
        uniform sampler2D Emission;
        uniform sampler2D EmitterDepth;
        vec4 visible(vec2 pos) {
            float z = depthAt(texture(EmitterDepth, pos).r);
            float scene = distanceAt(depthAt(texture(SceneDepth, pos).r));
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
        """;
    static final String BLUR = """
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
        """;
    static final String COMBINE = """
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
            float scene = distanceAt(depthAt(texture(SceneDepth, uv).r));
            vec3 color = halo(texture(Light, uv), scene);
            if (params.w > 0.0) {
                vec3 wide = halo(texture(Wide, uv), scene);
                if (params.w > 1.0) wide = mix(wide, halo(texture(Outer, uv), scene), 0.3);
                color += wide;
            }
            result = vec4(color * params.z, 0.0);
        }
        """;
}
