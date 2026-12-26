package pers.neige.engine.client.effect.world;

import java.util.UUID;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** A scoped key for short scenes. Distinct from both entity substitutions and named world effects. */
record SceneBinding(String id, UUID target, boolean instance) {
    SceneBinding(String id, UUID target) { this(id, target, false); }

    static final int LIMIT = 64;

    static Object key(String id, @Nullable UUID target, boolean scoped) {
        if (!scoped) return id;
        if (target == null) throw new IllegalArgumentException("Per-target scene needs an entity");
        return new SceneBinding(id, target);
    }

    static boolean hidden(boolean showFirstPerson, boolean firstPerson, boolean cameraIsTarget) {
        return !showFirstPerson && firstPerson && cameraIsTarget;
    }

    // A scene may outlive a completed stroke, but never an interrupted wind-up.
    // Allow one tick for the pose command to follow the effect command.
    static boolean interrupted(String required, String playing, int age, int commitTick, boolean matched) {
        if (required.isEmpty() || commitTick <= 0 || required.equals(playing)) return false;
        return matched ? age < commitTick : age >= Math.min(1, commitTick - 1);
    }

    static @Nullable Matrix4f orient(@Nullable Matrix4f transform, float yaw) {
        return transform == null || yaw == 0 ? transform : new Matrix4f(transform).rotateLocalY(yaw);
    }

    String stateKey() { return id + (instance ? "#" : "@") + target; }
}
