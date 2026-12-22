package pers.neige.engine.client.effect.world;

import java.util.HashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.Molang;

/** Capture the outgoing pose once, even if its own transition was interrupted. */
record BoneBlend(@NonNull Map<String, Pose> from, float weight) {
    record Pose(@NonNull Vector3f position, @NonNull Vector3f rotation, @NonNull Vector3f scale) {}

    private static final @NonNull Pose REST = new Pose(new Vector3f(), new Vector3f(), new Vector3f(1));

    static @NonNull Map<String, Pose> capture(@NonNull AnimationClip clip, float time, @Nullable BoneBlend blend) {
        return capture(clip, time, blend, null);
    }

    static @NonNull Map<String, Pose> capture(@NonNull AnimationClip clip, float time, @Nullable BoneBlend blend,
                                              Molang.@Nullable Context context) {
        val poses = new HashMap<String, Pose>();
        for (val name : clip.bones().keySet()) poses.put(name, sample(clip.bones().get(name), time, blend, name, context));
        if (blend != null) {
            for (val name : blend.from.keySet()) {
                if (!poses.containsKey(name)) poses.put(name, sample(null, time, blend, name, context));
            }
        }
        return Map.copyOf(poses);
    }

    private static @NonNull Pose sample(@Nullable AnimationClip.Channels channels, float time,
                                        @Nullable BoneBlend blend, @NonNull String name, Molang.@Nullable Context context) {
        val pose = new Pose(new Vector3f(), new Vector3f(), new Vector3f(1));
        if (channels != null) {
            channels.position().sample(time, pose.position, context, null);
            channels.rotation().sample(time, pose.rotation, context, null);
            channels.scale().sample(time, pose.scale, context, null);
        }
        if (blend != null) {
            val source = blend.source(name);
            source.position.lerp(pose.position, blend.weight, pose.position);
            blend.rotate(source.rotation, pose.rotation);
            source.scale.lerp(pose.scale, blend.weight, pose.scale);
        }
        return pose;
    }

    @NonNull Pose source(@NonNull String name) {
        return from.getOrDefault(name, REST);
    }

    void rotate(@NonNull Vector3f start, @NonNull Vector3f end) {
        end.set(angle(start.x, end.x), angle(start.y, end.y), angle(start.z, end.z));
    }

    private float angle(float start, float end) {
        return (float) (start + Math.IEEEremainder(end - start, 360) * weight);
    }
}
