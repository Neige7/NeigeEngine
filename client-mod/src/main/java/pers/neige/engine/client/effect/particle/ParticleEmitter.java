package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonObject;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import static pers.neige.engine.client.effect.AnimationClip.number;
import static pers.neige.engine.client.effect.AnimationClip.vector;

/** A deterministic spawn schedule and a bounded table of local offsets and velocities. */
final class ParticleEmitter {
    record Seed(@NonNull Vector3f offset, @NonNull Vector3f velocity) {}
    final float rate, active, period, life, drag, rotation, spin;
    final int limit, perCycle;
    final boolean local, rotate, inherit;
    final @NonNull String shape;
    final @NonNull Seed[] seeds;
    final @NonNull Vector3f acceleration;
    final @Nullable ParticleCollision collision;

    ParticleEmitter(@NonNull JsonObject c) {
        val steady = c.getAsJsonObject("minecraft:emitter_rate_steady");
        val instant = c.getAsJsonObject("minecraft:emitter_rate_instant");
        if ((steady == null) == (instant == null)) throw new IllegalArgumentException("Expected one emitter rate");
        collision = ParticleCollision.read(c.getAsJsonObject("minecraft:particle_motion_collision"));
        rate = steady == null ? 0 : Math.min(value(steady, "spawn_rate", 1), 512f);
        if (steady != null && rate <= 0) throw new IllegalArgumentException("Invalid particle spawn rate");
        limit = Math.clamp((int) (steady == null ? value(instant, "num_particles", 1)
            : value(steady, "max_particles", 50)), 1, collision == null ? 256 : 64);
        val once = c.getAsJsonObject("minecraft:emitter_lifetime_once");
        val loop = c.getAsJsonObject("minecraft:emitter_lifetime_looping");
        if (once != null && loop != null) throw new IllegalArgumentException("Conflicting emitter lifetimes");
        active = value(loop == null ? once : loop, "active_time", 1);
        float sleep = value(loop, "sleep_time", 0);
        period = loop == null ? 0 : active + sleep;
        life = value(c.getAsJsonObject("minecraft:particle_lifetime_expression"), "max_lifetime", 1);
        if (active < 0 || active > 3600 || sleep < 0 || sleep > 3600 || life <= 0 || life > 120
            || loop != null && period < 0.05f) throw new IllegalArgumentException("Particle lifetime");
        perCycle = rate == 0 ? limit : (int) (active * rate);
        if (perCycle == 0) throw new IllegalArgumentException("No particle fits in the active interval");
        val space = c.getAsJsonObject("minecraft:emitter_local_space");
        local = flag(space, "position", space == null && collision == null);
        rotate = flag(space, "rotation", space == null && collision == null);
        inherit = flag(space, "velocity", false);
        val motion = c.getAsJsonObject("minecraft:particle_motion_dynamic");
        acceleration = vector(motion == null ? null : motion.get("linear_acceleration"), 0);
        drag = value(motion, "linear_drag_coefficient", 0);
        val spinInfo = c.getAsJsonObject("minecraft:particle_initial_spin");
        rotation = value(spinInfo, "rotation", 0);
        spin = value(spinInfo, "rotation_rate", 0);
        if (acceleration.length() > 160 || drag < 0 || drag > 100 || Math.abs(rotation) > 3600 || Math.abs(spin) > 3600) {
            throw new IllegalArgumentException("Particle motion bounds");
        }
        String selected = null;
        for (val key : c.keySet()) if (key.startsWith("minecraft:emitter_shape_")) {
            if (selected != null) throw new IllegalArgumentException("Conflicting emitter shapes");
            selected = key;
        }
        shape = selected == null ? "point" : selected.substring("minecraft:emitter_shape_".length());
        val node = selected == null ? new JsonObject() : c.getAsJsonObject(selected);
        val offset = vector(node.get("offset"), 0);
        val half = vector(node.get("half_dimensions"), 0.5f);
        float radius = value(node, "radius", 1);
        boolean surface = flag(node, "surface_only", false);
        val direction = node.get("direction");
        val fixed = direction != null && direction.isJsonArray() ? vector(direction, 0) : null;
        val mode = fixed != null || direction == null ? "outwards" : direction.getAsString();
        val initial = c.get("minecraft:particle_initial_speed");
        val velocity = initial != null && initial.isJsonArray() ? vector(initial, 0) : null;
        float speed = velocity == null && initial != null ? number(initial) : 0;
        if (radius < 0 || radius > 128 || half.x < 0 || half.y < 0 || half.z < 0
            || half.length() > 128 || offset.length() > 128 || Math.abs(speed) > 80
            || velocity != null && velocity.length() > 80 || fixed != null && (fixed.lengthSquared() == 0 || fixed.length() > 1024)
            || !mode.equals("inwards") && !mode.equals("outwards")) throw new IllegalArgumentException("Particle shape bounds");
        val plane = node.get("plane_normal");
        val normal = plane != null && plane.isJsonArray() ? vector(plane, 0) : switch (plane == null ? "y" : plane.getAsString()) {
            case "x" -> new Vector3f(1, 0, 0);
            case "y" -> new Vector3f(0, 1, 0);
            case "z" -> new Vector3f(0, 0, 1);
            default -> throw new IllegalArgumentException("Unknown disc axis");
        };
        if (normal.lengthSquared() == 0 || normal.length() > 1024) throw new IllegalArgumentException("Disc axis");
        normal.normalize();
        val u = new Vector3f(normal).cross(Math.abs(normal.y) < 0.95f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0)).normalize();
        val v = new Vector3f(normal).cross(u);
        seeds = new Seed[limit];
        for (int i = 0; i < limit; i++) {
            double y = 1 - 2 * ((i * 0.754877666 + 0.5) % 1);
            double r = Math.sqrt(1 - y*y);
            double angle = shape.equals("disc") && surface && rate == 0 ? i * (2 * Math.PI) / limit : i * 2.4;
            float s = (float) Math.sin(angle), co = (float) Math.cos(angle);
            val radial = new Vector3f((float) r * s, (float) y, (float) r * co);
            float fraction = (float) ((i * 0.618033989 + 0.5) % 1);
            val position = switch (shape) {
                case "point" -> new Vector3f();
                case "sphere" -> new Vector3f(radial).mul(radius * (surface ? 1 : (float) Math.cbrt(fraction)));
                case "disc" -> new Vector3f(u).mul(co).fma(s, v).mul(radius * (surface ? 1 : (float) Math.sqrt(fraction)));
                case "box" -> {
                    val point = new Vector3f(fraction * 2 - 1, (float) y, (float) ((i * 0.414213562 + 0.25) % 1) * 2 - 1);
                    if (surface) point.setComponent(i % 3, i % 6 < 3 ? 1 : -1);
                    yield point.mul(half);
                }
                default -> throw new IllegalArgumentException("Unsupported emitter shape");
            };
            val axis = fixed != null ? new Vector3f(fixed) : position.lengthSquared() > 0 ? new Vector3f(position) : radial;
            val initialVelocity = velocity == null ? axis.normalize().mul(mode.equals("inwards") ? -speed : speed) : velocity;
            seeds[i] = new Seed(position.add(offset), initialVelocity);
        }
    }

    int cycle(float time) { return period == 0 ? 0 : (int) (time / period); }

    int end(float time) {
        int cycle = cycle(time);
        float elapsed = Math.clamp(time - cycle * period, 0, active);
        return cycle * perCycle + (rate == 0 ? limit : (int) (rate * elapsed));
    }

    float birth(int index) {
        return index / perCycle * period + (rate == 0 ? 0 : (index % perCycle + 1) / rate);
    }

    private static float value(@Nullable JsonObject object, @NonNull String field, float fallback) {
        return object == null || !object.has(field) ? fallback : number(object.get(field));
    }

    private static boolean flag(@Nullable JsonObject object, @NonNull String key, boolean fallback) {
        if (object == null || !object.has(key)) return fallback;
        val value = object.getAsJsonPrimitive(key);
        return value.isBoolean() ? value.getAsBoolean() : number(value) != 0;
    }
}
