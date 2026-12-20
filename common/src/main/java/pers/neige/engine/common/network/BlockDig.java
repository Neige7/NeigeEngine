package pers.neige.engine.common.network;

import java.util.UUID;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;
import static pers.neige.engine.common.network.BlockWire.value;

/**
 * One mining message. The client assigns a new positive attempt before each vanilla start.
 * The server owns the step and progress. Only an initial HOLD can introduce an attempt.
 * Both peers must also check their current revision, target, attempt and expected step.
 */
public record BlockDig(@NonNull String dimension, int x, int y, int z, @NonNull UUID instanceId,
                       long attempt, int step, @NonNull Phase phase, double progress) {
    public enum Phase {
        START, PROGRESS, READY, END,
        HOLD, FINISH, ABORT;

        private boolean fromClient() {
            return this == HOLD || this == FINISH || this == ABORT;
        }

        private boolean accepts(int step, double progress) {
            return switch (this) {
                case START -> step == 0 && progress == 0;
                case PROGRESS -> step > 0 && progress >= 0 && progress < 1;
                case READY -> step > 0 && progress == 1;
                case FINISH -> step > 0 && progress == 0;
                case HOLD, ABORT, END -> step >= 0 && progress == 0;
            };
        }
    }

    public BlockDig {
        if (attempt <= 0 || !phase.accepts(step, progress) || !BlockWire.validPosition(x, y, z)
            || !BlockSpeedSnapshot.validDimension(dimension)) throw new IllegalArgumentException("Invalid block dig");
    }

    public @NonNull NbtCompound data() {
        return BlockWire.position(x, y, z, instanceId).putString("dimension", dimension).putLong("attempt", attempt)
            .putInt("step", step).putString("phase", phase.name()).putDouble("progress", progress);
    }

    /** Accepts only intent, continued holds, completion requests and aborts from the client. */
    public static @Nullable BlockDig readClient(@NonNull NbtCompound data, @NonNull String dimension) {
        return read(data, dimension, true);
    }

    /** Accepts only server-issued mining states. */
    public static @Nullable BlockDig readServer(@NonNull NbtCompound data, @NonNull String dimension) {
        return read(data, dimension, false);
    }

    private static @Nullable BlockDig read(@NonNull NbtCompound data, @NonNull String dimension, boolean client) {
        if (!BlockWire.fields(data, 10) || !dimension.equals(value(data, "dimension"))
            || !(value(data, "x") instanceof Integer x) || !(value(data, "y") instanceof Integer y)
            || !(value(data, "z") instanceof Integer z) || !(value(data, "instance-msb") instanceof Long msb)
            || !(value(data, "instance-lsb") instanceof Long lsb) || !(value(data, "attempt") instanceof Long attempt)
            || !(value(data, "step") instanceof Integer step) || !(value(data, "phase") instanceof String name) || name.length() > 8
            || !(value(data, "progress") instanceof Double progress)) return null;
        try {
            Phase phase = Phase.valueOf(name);
            if (phase.fromClient() != client) return null;
            return new BlockDig(dimension, x, y, z, new UUID(msb, lsb), attempt, step, phase, progress);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
