package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonObject;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** Parametric motion replaces integration. Positions are relative to the emitter, before locator rotation. */
record ParticlePath(ParticleMath.@NonNull Vector position, ParticleMath.@Nullable Vector direction,
                    ParticleMath.@Nullable Scalar rotation) {
    static @Nullable ParticlePath read(@NonNull JsonObject components) {
        val node = components.getAsJsonObject("minecraft:particle_motion_parametric");
        if (node == null) return null;
        if (components.has("minecraft:particle_motion_dynamic") || components.has("minecraft:particle_motion_collision")) {
            throw new IllegalArgumentException("Conflicting particle motion");
        }
        if (!node.has("relative_position")) throw new IllegalArgumentException("Missing relative_position");
        return new ParticlePath(ParticleMath.Vector.read(node.get("relative_position")),
            node.has("direction") ? ParticleMath.Vector.read(node.get("direction")) : null,
            node.has("rotation") ? ParticleMath.read(node.get("rotation")) : null);
    }

    private void point(float age, float elapsed, float life, int id, @NonNull Vector3f out) {
        position.at(age, elapsed, life, id, out);
        out.set(Math.clamp(out.x, -128, 128), Math.clamp(out.y, -128, 128), Math.clamp(out.z, -128, 128));
    }

    void sample(float age, float elapsed, ParticleEmitter.@NonNull Seed seed, @NonNull Vector3f offset,
                @NonNull Vector3f velocity, boolean derive) {
        float life = seed.life();
        int id = seed.id();
        point(age, elapsed, life, id, offset);
        if (direction != null) {
            direction.at(age, elapsed, life, id, velocity);
        } else if (derive) {
            // Only a directional billboard without an explicit direction needs the tangent.
            float step = Math.min(0.001f, life * 0.5f);
            if (age + step > life) step = -step;
            point(age + step, elapsed + step, life, id, velocity);
            velocity.sub(offset).div(step);
        } else velocity.zero();
        if (!velocity.isFinite() || !Float.isFinite(velocity.lengthSquared())) velocity.zero();
    }
}
