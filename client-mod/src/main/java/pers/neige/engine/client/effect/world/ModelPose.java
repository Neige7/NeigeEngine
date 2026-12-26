package pers.neige.engine.client.effect.world;

import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.Molang;

/** A snapshot shared by mesh drawing, held items and passenger locators. */
record ModelPose(@Nullable AnimationClip clip, float time, @Nullable BoneBlend blend,
                 @NonNull Set<String> hidden, @NonNull String name, @NonNull Map<String, ModelPose> layers,
                 int light, int overlay, float elapsed, @Nullable Molang.Query query, @Nullable Molang.Variables variables,
                 @NonNull List<PlayerMotion.Sample> motion, PlayerDynamics.@Nullable Frame dynamics) {
    ModelPose(@Nullable AnimationClip clip, float time, @Nullable BoneBlend blend, @NonNull Set<String> hidden,
              @NonNull String name, @NonNull Map<String, ModelPose> layers, int light, int overlay,
              float elapsed, @Nullable Molang.Query query, @Nullable Molang.Variables variables) {
        this(clip, time, blend, hidden, name, layers, light, overlay, elapsed, query, variables, List.of(), null);
    }

    ModelPose withMotion(@NonNull List<PlayerMotion.Sample> samples) {
        return withMotion(samples, dynamics);
    }

    ModelPose withMotion(@NonNull List<PlayerMotion.Sample> samples, PlayerDynamics.@Nullable Frame frame) {
        return samples.isEmpty() && frame == null ? this : new ModelPose(clip, time, blend, hidden, name, layers,
            light, overlay, elapsed, query, variables, samples, frame);
    }

    ModelPose(@Nullable AnimationClip clip, float time, @Nullable BoneBlend blend, @NonNull Set<String> hidden,
              @NonNull String name, @NonNull Map<String, ModelPose> layers, int light, int overlay) {
        this(clip, time, blend, hidden, name, layers, light, overlay, time, null, null);
    }

    Molang.@NonNull Context context() {
        return new Molang.Context(query == null ? Molang.Query.clock(elapsed) : query,
            variables == null ? new Molang.Variables() : variables);
    }
    @NonNull ModelPose at(@NonNull String bone, @NonNull ModelPose inherited) {
        return layers.isEmpty() ? inherited : layers.getOrDefault(bone, inherited);
    }
}
