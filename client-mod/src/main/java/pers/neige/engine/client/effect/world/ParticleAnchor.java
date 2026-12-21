package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** World-space spawn pose of an unbound emitter. Never sample the moving locator again. */
record ParticleAnchor(double x, double y, double z, @Nullable Matrix4f orientation) {
    static @NonNull ParticleAnchor capture(double x, double y, double z, @Nullable Matrix4f locator) {
        if (locator == null) return new ParticleAnchor(x, y, z, null);
        return new ParticleAnchor(x + locator.m30(), y + locator.m31(), z + locator.m32(),
            new Matrix4f(locator).setTranslation(0, 0, 0));
    }
}
