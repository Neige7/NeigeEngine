package pers.neige.engine.client.effect.world;

import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.common.network.LayerCommand;

/** Independent clock per bone subtree. Only snapshots cross into the renderer. */
final class AnimationLayer {
    final @NonNull LayerCommand command;
    final boolean manual;
    private final int start;
    private @NonNull AnimationClip clip;
    private @Nullable Map<String, BoneBlend.Pose> outgoing;
    private long lastEvent = -1;

    AnimationLayer(@NonNull LayerCommand command, @NonNull AnimationClip clip, int start, boolean manual,
                   @Nullable ModelPose previous) {
        this.command = command;
        this.clip = clip;
        this.start = start;
        this.manual = manual;
        if (command.blendTicks() > 0 && previous != null && previous.clip() != null) {
            outgoing = BoneBlend.capture(previous.clip(), previous.time(), previous.blend(),
                previous.query() == null ? null : previous.context());
        }
    }

    boolean expired(int age) {
        return command.durationTicks() > 0 && age - start >= command.durationTicks();
    }

    void refresh(@NonNull AnimationClip replacement) {
        clip = replacement;
        outgoing = null;
    }

    void advance(int age, @NonNull Consumer<AnimationClip.Cue> fire) {
        if (age - start >= command.blendTicks()) outgoing = null;
        if (clip.cues().isEmpty()) return;
        val end = Math.round((age - start) * 50000d * command.speed());
        clip.eventsBetween(lastEvent, end, fire);
        lastEvent = end;
    }

    @NonNull ModelPose sample(int age, float delta, @NonNull Set<String> hidden, int light, int overlay) {
        val elapsed = age - start + delta;
        val blend = outgoing != null && elapsed < command.blendTicks()
            ? new BoneBlend(outgoing, elapsed / command.blendTicks()) : null;
        return new ModelPose(clip, clip.time(elapsed * command.speed() / 20f), blend, hidden,
            command.clip(), Map.of(), light, overlay);
    }
}
