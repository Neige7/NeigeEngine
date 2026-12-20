package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import pers.neige.engine.common.network.GifFacing;

/** The fixed basis is immutable. A billboard uses the orientation of the frame being drawn. */
final class GifPlane {
    private final @Nullable Matrix4fc fixed;
    private final float roll;
    private volatile @Nullable Matrix4fc drawn;

    GifPlane(@NonNull GifFacing facing) {
        roll = (float) Math.toRadians(facing.roll());
        fixed = facing.fixed() ? new Matrix4f().rotationYXZ((float) Math.toRadians(-facing.yaw()),
            (float) Math.toRadians(facing.pitch()), roll) : null;
    }

    @NonNull Matrix4fc axes(@NonNull Quaternionfc camera) {
        return fixed == null ? new Matrix4f().rotation(camera).rotateZ(roll) : fixed;
    }

    void rendered(@NonNull Matrix4fc axes) { drawn = axes; }

    void describe(@NonNull JsonObject state) {
        state.addProperty("facing", fixed == null ? "camera" : "fixed");
        val axes = drawn;
        if (axes == null) return;
        state.addProperty("normal-x", axes.m20());
        state.addProperty("normal-y", axes.m21());
        state.addProperty("normal-z", axes.m22());
        state.addProperty("right-x", axes.m00());
        state.addProperty("right-y", axes.m01());
        state.addProperty("right-z", axes.m02());
    }
}
