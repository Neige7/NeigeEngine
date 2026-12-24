package pers.neige.engine.client.effect.world;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Quaternionf;

/**
 * Keep the authored carry socket away from the hands, then fit the grip to
 * the primary palm and aim +Y down the handle toward the other palm.
 * Reach and blend distances are expressed in the parent model's pixels.
 */
final class GripFit {
    private GripFit() {}
    private static float ease(float value) {
        float x = Math.clamp(value, 0f, 1f);
        return x * x * (3f - 2f * x);
    }
    static Matrix4f apply(Matrix4f mount, Matrix4f primary, Matrix4f support, float reach) {
        var origin = mount.getTranslation(new Vector3f());
        var grip = primary.getTranslation(new Vector3f());
        var axis = support.getTranslation(new Vector3f()).sub(grip);
        var scale = mount.getScale(new Vector3f());
        float pixel = primary.getScale(new Vector3f()).y;
        if (!mount.isFinite() || !grip.isFinite() || !axis.isFinite()
                || !(pixel > 1e-6f) || !(Math.min(scale.x, Math.min(scale.y, scale.z)) > 1e-6f)) return mount;
        float d = origin.distance(grip) / pixel;
        float palm = ease((6.5f - d) / 3f);
        if (palm <= 0) return mount;
        var result = new Matrix4f(mount).setTranslation(origin.lerp(grip, palm));
        float gap = axis.length() / pixel;
        float weight = palm * ease((reach + 2 - gap) / 2f) * ease((gap - 1f) / 1.5f);
        if (weight <= 0) return result;
        axis.normalize();
        var rotation = mount.getUnnormalizedRotation(new Quaternionf()).normalize();
        var previous = rotation.transform(new Vector3f(0, 1, 0));
        // Parallel transport preserves the twist in the authored locator.
        if (previous.dot(axis) < -0.9999f) return result;
        var target = new Quaternionf().rotationTo(previous, axis).mul(rotation);
        rotation.slerp(target, weight);
        return new Matrix4f().translationRotateScale(origin, rotation, scale);
    }
}
