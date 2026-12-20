package pers.neige.engine.effect.block;

import java.util.UUID;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.network.BlockDig;
import pers.neige.engine.common.network.BlockDig.Phase;

/** One player's latest attempt. Only the player's owning thread touches its counters. */
@RequiredArgsConstructor
final class BlockDigProgress {
    private static final int PAIR_TICKS = 3;

    // Vanilla START has no attempt number. After an unmatched cancellation, do not bind a late
    // HOLD to the next click at that point. Repeated rejects must not push the deadline back.
    record Window(@NonNull String revision, @NonNull UUID world, int x, int y, int z, int tick, boolean closed) {
        boolean matches(@NonNull String revision, @NonNull UUID world, int x, int y, int z) {
            return this.revision.equals(revision) && targets(world, x, y, z);
        }

        boolean targets(@NonNull UUID world, int x, int y, int z) {
            return this.world.equals(world) && this.x == x && this.y == y && this.z == z;
        }

        boolean expired(int now) {
            return now - tick < 0 || now - tick > PAIR_TICKS;
        }

        @NonNull Window close(int now) {
            return closed ? this : new Window(revision, world, x, y, z, now, true);
        }

        boolean blocks(@NonNull String revision, @NonNull UUID world, int x, int y, int z, int now) {
            return closed && !expired(now) && matches(revision, world, x, y, z);
        }
    }

    final @NonNull String revision;
    private final @NonNull UUID world;
    private final @NonNull BlockDig request;
    private final int received;
    private boolean started, ended, confirmed;
    private int step, sent, acknowledged, recent, idle;
    private double progress;

    boolean supersededBy(@NonNull String revision, long attempt) {
        return !this.revision.equals(revision) || attempt > request.attempt();
    }

    boolean targets(@NonNull UUID world, int x, int y, int z) {
        return this.world.equals(world) && request.x() == x && request.y() == y && request.z() == z;
    }

    boolean matches(@NonNull String revision, @NonNull UUID world, @NonNull BlockDig input) {
        return !ended && request.attempt() == input.attempt() && this.revision.equals(revision) && request.dimension().equals(input.dimension())
            && targets(world, input.x(), input.y(), input.z()) && request.instanceId().equals(input.instanceId());
    }

    boolean canStart(@NonNull String revision, @NonNull UUID world, int x, int y, int z, @NonNull UUID instance, int tick) {
        int age = tick - received;
        return !started && !ended && age >= 0 && age <= PAIR_TICKS && targets(world, x, y, z)
            && this.revision.equals(revision) && request.instanceId().equals(instance);
    }

    boolean arrivedDuring(@NonNull Window window) {
        return !window.closed() && !window.expired(received) && window.matches(revision, world, request.x(), request.y(), request.z());
    }

    @NonNull BlockDig start() {
        started = true;
        return packet(Phase.START);
    }

    boolean active() { return started && !ended; }
    int step() { return step; }
    boolean ready() { return progress == 1.0; }
    boolean confirmed() { return confirmed; }
    boolean timedOut() { return ++idle > 20 || step == Integer.MAX_VALUE; }

    @Nullable BlockDig sample(float speed, double multiplier) {
        if (!active() || ready()) return null;
        int stage = (int) (progress * 10);
        progress = Math.min(1.0, progress + speed * multiplier);
        step++;
        recent <<= 1;
        if (ready()) {
            idle = 0;
            return packet(Phase.READY);
        }
        if (step > 1 && step - sent < 4 && stage == (int) (progress * 10)) return null;
        sent = step;
        recent |= 1;
        return packet(Phase.PROGRESS);
    }

    boolean hold(int echoed) {
        // Allow multiple replies in flight. Only a new echo of a step actually sent can refresh the timeout.
        if (!active() || ready() || echoed <= acknowledged || echoed > sent || step - echoed > 20
            || (recent & (1 << (step - echoed))) == 0) return false;
        acknowledged = echoed;
        idle = 0;
        return true;
    }

    boolean confirm(int echoed) {
        if (!active() || !ready() || confirmed || echoed != step) return false;
        confirmed = true;
        return true;
    }

    @Nullable BlockDig end() {
        if (ended) return null;
        ended = true;
        return packet(Phase.END);
    }

    private @NonNull BlockDig packet(@NonNull Phase phase) {
        return new BlockDig(request.dimension(), request.x(), request.y(), request.z(), request.instanceId(),
            request.attempt(), step, phase, phase == Phase.END ? 0 : progress);
    }
}
