package pers.neige.engine.client.effect.block;

import com.google.gson.JsonObject;
import java.util.Locale;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.network.BlockDig;
import pers.neige.engine.common.network.BlockDig.Phase;

/** One real press. Only server samples advance progress, only a real held attack can acknowledge them. */
final class BlockDigAttempt {
    final @NonNull BlockDig initial;
    private @NonNull Phase phase = Phase.HOLD;
    private int step, acknowledged, silentTicks;
    private int stage = -1, maxStage = -1;
    private double progress;

    BlockDigAttempt(@NonNull BlockDig initial) {
        this.initial = initial;
    }

    boolean active() { return phase != Phase.END && phase != Phase.ABORT; }
    boolean finishing() { return phase == Phase.FINISH; }

    // The server normally sends at least one sample every four ticks.
    boolean expired() { return ++silentTicks > 40; }

    boolean accept(@NonNull BlockDig reply) {
        if (!active() || reply.attempt() != initial.attempt() || !reply.instanceId().equals(initial.instanceId())
            || reply.x() != initial.x() || reply.y() != initial.y() || reply.z() != initial.z()
            || !reply.dimension().equals(initial.dimension())) return false;
        switch (reply.phase()) {
            case START -> {
                if (phase != Phase.HOLD) return false;
            }
            case PROGRESS, READY -> {
                if (phase != Phase.START && phase != Phase.PROGRESS
                    || reply.step() <= step || reply.progress() < progress) return false;
                progress = reply.progress();
            }
            case END -> {
                if (reply.step() < step) return false;
            }
            default -> { return false; }
        }
        phase = reply.phase();
        step = reply.step();
        silentTicks = 0;
        return true;
    }

    @Nullable BlockDig held() {
        if (phase != Phase.PROGRESS && phase != Phase.READY || acknowledged == step) return null;
        acknowledged = step;
        if (phase == Phase.READY) phase = Phase.FINISH;
        return message(finishing() ? Phase.FINISH : Phase.HOLD);
    }

    @Nullable BlockDig abort() {
        if (!active()) return null;
        phase = Phase.ABORT;
        return message(Phase.ABORT);
    }

    private @NonNull BlockDig message(@NonNull Phase action) {
        return new BlockDig(initial.dimension(), initial.x(), initial.y(), initial.z(), initial.instanceId(),
            initial.attempt(), step, action, 0);
    }

    int stage(boolean visible) {
        stage = visible ? Math.min(9, (int) (progress * 10)) : -1;
        maxStage = Math.max(stage, maxStage);
        return stage;
    }

    void describe(@NonNull JsonObject state) {
        state.addProperty("phase", phase.name().toLowerCase(Locale.ROOT));
        state.addProperty("attempt", initial.attempt());
        state.addProperty("instance-id", initial.instanceId().toString());
        state.addProperty("x", initial.x());
        state.addProperty("y", initial.y());
        state.addProperty("z", initial.z());
        state.addProperty("step", step);
        state.addProperty("progress", progress);
        state.addProperty("stage", stage);
        state.addProperty("max-stage", maxStage);
    }
}
