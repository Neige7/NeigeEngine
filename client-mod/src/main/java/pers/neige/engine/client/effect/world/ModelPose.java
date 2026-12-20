package pers.neige.engine.client.effect.world;

import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.AnimationClip;

/** A snapshot shared by mesh drawing, held items and passenger locators. */
record ModelPose(@Nullable AnimationClip clip, float time, @Nullable BoneBlend blend,
                 @NonNull Set<String> hidden, @NonNull String name, @NonNull Map<String, ModelPose> layers,
                 int light, int overlay) {
    @NonNull ModelPose at(@NonNull String bone, @NonNull ModelPose inherited) {
        return layers.isEmpty() ? inherited : layers.getOrDefault(bone, inherited);
    }
}
