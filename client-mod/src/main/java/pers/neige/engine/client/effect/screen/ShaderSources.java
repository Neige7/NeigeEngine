package pers.neige.engine.client.effect.screen;

import lombok.NonNull;

/** Built-in shader bodies shared by the two rendering backends. */
final class ShaderSources {
    private ShaderSources() {}
    static final @NonNull String SKY = """
        uniform sampler2D East;
        uniform sampler2D West;
        uniform sampler2D Up;
        uniform sampler2D Down;
        uniform sampler2D South;
        uniform sampler2D North;
        void main() {
            vec3 d = (clipToWorld * vec4(uv * 2.0 - 1.0, 0.5, 1.0)).xyz;
            vec3 a = abs(d);
            vec3 p = d * (0.5 / max(max(a.x,a.y),a.z));
            vec3 c;
            if (a.y >= max(a.x,a.z)) {
                c = d.y > 0.0 ? texture(Up, vec2(p.x, p.z) + 0.5).rgb
                              : texture(Down, vec2(p.x, -p.z) + 0.5).rgb;
            } else if (a.x >= a.z) {
                c = d.x > 0.0 ? texture(East, vec2(p.z, -p.y) + 0.5).rgb
                              : texture(West, vec2(-p.z, -p.y) + 0.5).rgb;
            } else {
                c = d.z > 0.0 ? texture(South, vec2(-p.x, -p.y) + 0.5).rgb
                              : texture(North, vec2(p.x, -p.y) + 0.5).rgb;
            }
            result = vec4(c, 1.0);
        }
        """;
    static final @NonNull String POST = """
        uniform sampler2D Scene;
        void main() {
            vec4 src = texture(Scene, uv);
            float luma = dot(src.rgb, vec3(0.2126, 0.7152, 0.0722));
            vec3 c;
            int mode = int(params.x);
            if (mode == 0) {
                c = vec3(luma);
            } else if (mode == 1) {
                c = vec3(1.16, 0.94, 0.69) * luma;
            } else if (mode == 2) {
                c = vec3(1.0) - src.rgb;
            } else if (mode == 3) {
                vec2 offset = 2.0 / vec2(textureSize(Scene, 0));
                c = (texture(Scene, uv - offset).rgb + texture(Scene, uv + offset).rgb + 2.0 * src.rgb) * 0.25;
                c = mix(c, vec3(0.49, 0.83, 1.0), 0.15 + 0.72 * smoothstep(0.2, 0.7, length(uv - 0.5)));
            } else if (mode == 4) {
                vec2 grid = vec2(textureSize(Scene, 0)) / 9.0;
                c = texture(Scene, (floor(uv * grid) + 0.5) / grid).rgb;
            } else {
                vec2 r = uv - 0.5;
                c = texture(Scene, uv + r * 0.042 * sin(length(r) * 45.0 - params.z * 5.0)).rgb;
            }
            float weight = params.y;
            if (params.w >= 0.0 && uv.x > params.w) weight = 0.0;
            if (params.w < -1.0 && abs(2.0 * uv.y - 1.0) > -params.w - 1.0) weight = 0.0;
            result = vec4(mix(src.rgb, c, weight), src.a);
        }
        """;
}
