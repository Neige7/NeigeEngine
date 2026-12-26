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
    // Preserve the fraction of each channel still available to a live lower-priority track.
    record Pose(@NonNull Vector3f position, @NonNull Vector3f rotation, @NonNull Vector3f scale,
                float freePosition, float freeRotation, float freeScale, @NonNull Vector3f authoredRotation) {}

    private static final @NonNull Pose REST = new Pose(new Vector3f(), new Vector3f(), new Vector3f(1),
        1, 1, 1, new Vector3f());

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
        val position = new Vector3f();
        val rotation = new Vector3f();
        val scale = new Vector3f(1);
        if (channels != null) {
            channels.position().sample(time, position, context, null);
            channels.rotation().sample(time, rotation, context, null);
            channels.scale().sample(time, scale, context, null);
        }
        float p = channels != null && channels.position().defined() ? 0 : 1;
        float r = channels != null && channels.rotation().defined() ? 0 : 1;
        float s = channels != null && channels.scale().defined() ? 0 : 1;
        var authored = rotation;
        if (blend != null) {
            val source = blend.source(name);
            p = blend.free(source.freePosition, p);
            s = blend.free(source.freeScale, s);
            float free = blend.free(source.freeRotation, r);
            // A rotation blended against zero cannot be recovered by division across the +/-180 seam.
            if (free > 0 && free < 1 || source.freeRotation > 0 && source.freeRotation < 1) {
                authored = new Vector3f(rotation);
                blend.authored(source, authored, r == 0, free);
            }
            r = free;
            source.position.lerp(position, blend.weight, position);
            blend.rotate(source.rotation, rotation);
            source.scale.lerp(scale, blend.weight, scale);
        }
        return new Pose(position, rotation, scale, p, r, s, authored);
    }

    float free(float from, float to) {
        return from + (to - from) * weight;
    }

    void authored(Pose source, Vector3f rotation, boolean defined, float free) {
        if (!defined) rotation.set(source.authoredRotation);
        else if (source.freeRotation < 1 && free < 1) {
            rotate(source.authoredRotation, rotation, Math.min(1, weight / (1 - free)));
        }
    }

    @NonNull Pose source(@NonNull String name) {
        return from.getOrDefault(name, REST);
    }

    void rotate(@NonNull Vector3f start, @NonNull Vector3f end) {
        rotate(start, end, weight);
    }

    static void rotate(Vector3f start, Vector3f end, float weight) {
        end.set(angle(start.x, end.x, weight), angle(start.y, end.y, weight), angle(start.z, end.z, weight));
    }

    private static float angle(float start, float end, float weight) {
        return (float) (start + Math.IEEEremainder(end - start, 360) * weight);
    }
}
