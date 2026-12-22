package pers.neige.engine.client.effect.world;

import java.util.Arrays;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.Molang;
import pers.neige.engine.client.effect.world.blockbench.Skin;

/** Model-space rotations deliberately exclude camera, view and entity orientation. */
final class ModelTransforms {
    private static final float RAD = (float) (Math.PI / 180);
    private final @NonNull Vector3f scratch = new Vector3f();
    private final @NonNull Quaternionf local = new Quaternionf();
    private final @NonNull Quaternionf[] ancestors = new Quaternionf[65];
    private Matrix4f @NonNull [] palette = new Matrix4f[0];
    private Quaternionf @NonNull [] rotations = new Quaternionf[0];
    private ModelPose @NonNull [] layers = new ModelPose[0];
    private final Skin.@NonNull Buffer buffer = new Skin.Buffer();

    ModelTransforms() {
        Arrays.setAll(ancestors, i -> new Quaternionf());
    }

    void joint(@NonNull Matrix4f matrix, @NonNull String name, @NonNull Vector3f pivot, @NonNull Vector3f rest,
               @NonNull ModelPose pose, Molang.@Nullable Context context, int depth, boolean global) {
        transform(matrix, name, pivot, rest, pose, context, ancestors[depth], global ? ancestors[depth + 1] : null, false);
    }

    private void transform(@NonNull Matrix4f matrix, @NonNull String name, @NonNull Vector3f pivot, @NonNull Vector3f rest,
                           @NonNull ModelPose pose, Molang.@Nullable Context context, @NonNull Quaternionf parent,
                           @Nullable Quaternionf orientation, boolean relative) {
        val channels = pose.clip() == null ? null : pose.clip().bones().get(name);
        val blend = pose.blend();
        val source = blend == null ? null : blend.source(name);
        if (channels != null || source != null) {
            if (channels == null) scratch.zero();
            else channels.position().sample(pose.time(), scratch, context, null);
            if (source != null) source.position().lerp(scratch, blend.weight(), scratch);
            matrix.translate(scratch);
            if (channels == null) scratch.zero();
            else channels.rotation().sample(pose.time(), scratch, context, rest);
            if (source != null) blend.rotate(source.rotation(), scratch);
        } else scratch.zero();
        scratch.add(rest).mul(RAD);
        matrix.translate(pivot);
        if (orientation == null) matrix.rotateZYX(scratch.z, scratch.y, scratch.x);
        else {
            local.rotationZYX(scratch.z, scratch.y, scratch.x);
            if (channels != null && channels.rotation().global()) {
                orientation.set(local);
                parent.invert(local).mul(orientation);
            } else parent.mul(local, orientation);
            matrix.rotate(local);
        }
        if (channels != null || source != null) {
            if (channels == null) scratch.set(1);
            else channels.scale().sample(pose.time(), scratch, context, null);
            if (source != null) source.scale().lerp(scratch, blend.weight(), scratch);
            matrix.scale(scratch);
        }
        if (!relative) matrix.translate(-pivot.x, -pivot.y, -pivot.z);
    }

    float @NonNull [] skin(@NonNull Skin skin, float @NonNull [] faces, @NonNull ModelPose pose,
                           @NonNull ModelPose sample, Molang.@Nullable Context context, int depth) {
        int count = skin.bones.size();
        if (palette.length < count) {
            palette = new Matrix4f[count];
            rotations = new Quaternionf[count];
            layers = new ModelPose[count];
            Arrays.setAll(palette, i -> new Matrix4f());
            Arrays.setAll(rotations, i -> new Quaternionf());
        }
        for (int i = 0; i < count; i++) {
            val bone = skin.bones.get(i);
            int parent = bone.parent();
            if (parent < 0) palette[i].identity();
            else palette[i].set(palette[parent]);
            val active = pose.at(bone.name(), parent < 0 ? sample : layers[parent]);
            layers[i] = active;
            transform(palette[i], bone.name(), bone.origin(), bone.rotation(), active, context,
                parent < 0 ? ancestors[depth] : rotations[parent], rotations[i], true);
        }
        for (int i = 0; i < count; i++) {
            palette[i].mul(skin.bones.get(i).inverse());
            layers[i] = null;
        }
        return skin.deform(faces, palette, buffer);
    }
}
