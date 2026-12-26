package pers.neige.engine.client.effect.screen;

import static org.lwjgl.opengl.GL32C.*;

import java.nio.ByteBuffer;
import lombok.NonNull;
import lombok.val;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/** One full-screen triangle on the current draw target. Restore all touched vanilla GL state. */
final class WorldShader implements AutoCloseable {
    static final @NonNull WorldShader SKY = new WorldShader(ShaderSources.SKY, "East", "West", "Up", "Down", "South", "North");
    static final @NonNull WorldShader POST = new WorldShader(ShaderSources.POST, "Scene");
    static final @NonNull WorldShader BLUR = new WorldShader("""
        uniform sampler2D Scene;
        void main() {
            vec2 stepUV = 1.6 / vec2(textureSize(Scene, 0));
            vec4 sum = vec4(0.0);
            for (int x = -2; x <= 2; ++x)
                for (int y = -2; y <= 2; ++y)
                    sum += texture(Scene, uv + vec2(x,y) * stepUV) * float((3 - abs(x)) * (3 - abs(y)));
            result = sum / 81.0;
        }
        """, "Scene");

    private static final String VERTEX = """
        #version 150
        out vec2 uv;
        void main() {
            uv = vec2(gl_VertexID == 1 ? 2.0 : 0.0, gl_VertexID == 2 ? 2.0 : 0.0);
            gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
        }
        """;
    private static final String HEADER = """
        #version 150
        in vec2 uv;
        out vec4 result;
        uniform mat4 clipToWorld;
        uniform vec4 params;
        """;
    private final @NonNull String fragment;
    private final @NonNull String vertex;
    private final @NonNull String[] samplers;
    private int program, vao, matrix, params;

    WorldShader(@NonNull String fragment, @NonNull String... samplers) {
        this(VERTEX, fragment, samplers);
    }

    WorldShader(@NonNull String vertex, @NonNull String fragment, @NonNull String[] samplers) {
        this.vertex = vertex;
        this.fragment = fragment;
        this.samplers = samplers;
    }

    private void attach(int type, @NonNull String source) {
        int shader = glCreateShader(type);
        try {
            glShaderSource(shader, source);
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) throw new IllegalStateException(glGetShaderInfoLog(shader));
            glAttachShader(program, shader);
        } finally {
            glDeleteShader(shader);
        }
    }

    private void init() {
        program = glCreateProgram();
        try {
            attach(GL_VERTEX_SHADER, vertex);
            attach(GL_FRAGMENT_SHADER, HEADER + fragment);
            if (vertex != VERTEX) {
                glBindAttribLocation(program, 0, "Position");
                glBindAttribLocation(program, 1, "UV0");
            }
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) throw new IllegalStateException(glGetProgramInfoLog(program));
            glUseProgram(program);
            matrix = glGetUniformLocation(program, "clipToWorld");
            params = glGetUniformLocation(program, "params");
            for (int i = 0; i < samplers.length; i++) glUniform1i(glGetUniformLocation(program, samplers[i]), i);
            vao = glGenVertexArrays();
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    // Batched passes save and restore state once around the entire chain.
    void use() {
        if (program == 0) init();
        glUseProgram(program);
        glBindVertexArray(vao);
    }

    void projection(@NonNull Matrix4f value, @NonNull MemoryStack stack) {
        glUniformMatrix4fv(matrix, false, value.get(stack.mallocFloat(16)));
    }

    void parameters(float x, float y, float z, float w) {
        glUniform4f(params, x, y, z, w);
    }

    void draw(int @NonNull [] textures, @NonNull Matrix4f inverse, @NonNull Vector4f values) {
        int previous = glGetInteger(GL_CURRENT_PROGRAM);
        int array = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int active = glGetInteger(GL_ACTIVE_TEXTURE);
        boolean blend = glIsEnabled(GL_BLEND), depth = glIsEnabled(GL_DEPTH_TEST), cull = glIsEnabled(GL_CULL_FACE);
        try (val stack = MemoryStack.stackPush()) {
            val saved = stack.mallocInt(samplers.length);
            int changed = 0;
            try {
                use();
                if (blend) glDisable(GL_BLEND);
                if (depth) glDisable(GL_DEPTH_TEST);
                if (cull) glDisable(GL_CULL_FACE);
                for (int i = 0; i < samplers.length; i++) {
                    glActiveTexture(GL_TEXTURE0 + i);
                    saved.put(i, glGetInteger(GL_TEXTURE_BINDING_2D));
                    glBindTexture(GL_TEXTURE_2D, textures[i]);
                    changed++;
                }
                if (matrix >= 0) glUniformMatrix4fv(matrix, false, inverse.get(stack.mallocFloat(16)));
                if (params >= 0) glUniform4f(params, values.x, values.y, values.z, values.w);
                glDrawArrays(GL_TRIANGLES, 0, 3);
            } finally {
                for (int i = 0; i < changed; i++) {
                    glActiveTexture(GL_TEXTURE0 + i);
                    glBindTexture(GL_TEXTURE_2D, saved.get(i));
                }
                glActiveTexture(active);
                if (depth) glEnable(GL_DEPTH_TEST);
                if (blend) glEnable(GL_BLEND);
                if (cull) glEnable(GL_CULL_FACE);
                glBindVertexArray(array);
                glUseProgram(previous);
            }
        }
    }

    static int snapshot(int framebuffer, int texture, int width, int height) {
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, framebuffer);
            if (texture == 0) {
                texture = glGenTextures();
                glBindTexture(GL_TEXTURE_2D, texture);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
            } else glBindTexture(GL_TEXTURE_2D, texture);
            glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            return texture;
        } finally {
            glBindTexture(GL_TEXTURE_2D, previous);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
        }
    }

    @Override public void close() {
        if (vao != 0) glDeleteVertexArrays(vao);
        if (program != 0) glDeleteProgram(program);
        vao = program = 0;
    }
}
