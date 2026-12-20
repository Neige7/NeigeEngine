package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonObject;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import static pers.neige.engine.client.effect.AnimationClip.number;

/** Numeric Bedrock collision settings. Bodies are owned by one emitter instance. */
record ParticleCollision(double radius, double restitution, double drag, boolean expire) {
    ParticleCollision {
        if (!(radius >= 0 && radius <= 0.5 && restitution >= 0 && drag >= 0)
            || !Double.isFinite(restitution) || !Double.isFinite(drag)) {
            throw new IllegalArgumentException("Invalid particle collision parameters");
        }
    }

    static @Nullable ParticleCollision read(@Nullable JsonObject node) {
        if (node == null || !flag(node, "enabled", true)) return null;
        return new ParticleCollision(node.has("collision_radius") ? number(node.get("collision_radius")) : 0.01,
            node.has("coefficient_of_restitution") ? number(node.get("coefficient_of_restitution")) : 0,
            node.has("collision_drag") ? number(node.get("collision_drag")) : 0,
            flag(node, "expire_on_contact", false));
    }

    private static boolean flag(@NonNull JsonObject node, @NonNull String name, boolean fallback) {
        if (!node.has(name)) return fallback;
        val value = node.getAsJsonPrimitive(name);
        return value.isBoolean() ? value.getAsBoolean() : number(value) != 0;
    }

    @Nullable Vector3d rebound(double x, double y, double z, boolean hitX, boolean hitY, boolean hitZ) {
        if (expire) return null;
        val result = new Vector3d(hitX ? -x * restitution : x, hitY ? -y * restitution : y, hitZ ? -z * restitution : z);
        val speed = result.length();
        if (speed <= drag / 20) return result.zero();
        // Bound the size of the swept box even for energy-gaining bounces.
        return result.mul(Math.min(80, speed - drag / 20) / speed);
    }
}
