package pers.neige.engine.client.action;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;

/** Lifetime of one event dispatch, shared across copies and asynchronous continuations. */
public final class ActionScope {
    private record Wait(long due, @NonNull CompletableFuture<ActionResult> future) {}
    private final @NonNull ConcurrentLinkedQueue<Wait> waits = new ConcurrentLinkedQueue<>();
    private volatile long tick;
    @Getter private volatile boolean cancelled;
    @Getter private volatile @NonNull String failure = "";

    void fail(@NonNull Throwable error) {
        failure = error.getClass().getSimpleName();
    }

    @NonNull CompletableFuture<ActionResult> delay(long ticks) {
        if (ticks > 72000) return CompletableFuture.failedFuture(new IllegalArgumentException("Event delay"));
        if (cancelled || ticks == 0) return CompletableFuture.completedFuture(cancelled ? ActionResult.STOP : ActionResult.SUCCESS);
        val wait = new Wait(tick + ticks, new CompletableFuture<>());
        waits.add(wait);
        // An async action can enqueue concurrently with unsubscribe.
        if (cancelled && waits.remove(wait)) wait.future.complete(ActionResult.STOP);
        return wait.future;
    }

    public void tick() {
        tick++;
        for (val wait : waits) {
            if (tick >= wait.due && waits.remove(wait)) wait.future.complete(ActionResult.SUCCESS);
        }
    }

    public void cancel() {
        cancelled = true;
        Wait wait;
        while ((wait = waits.poll()) != null) wait.future.complete(ActionResult.STOP);
    }
}
