package pers.neige.engine.manager;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;
import lombok.NonNull;
import lombok.val;
import org.bukkit.plugin.IllegalPluginAccessException;

/** Different player regions can write concurrently. Only plugin shutdown needs exclusive access. */
final class GuiSessionWrites {
    private final @NonNull ReentrantReadWriteLock lifecycle = new ReentrantReadWriteLock();
    private final @NonNull Set<CompletableFuture<Boolean>> pending = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    <T> @NonNull CompletableFuture<Boolean> submit(@NonNull Supplier<T> lookup, boolean owned,
            @NonNull BiPredicate<Runnable, Runnable> schedule, @NonNull Predicate<T> write) {
        if (closed) return CompletableFuture.completedFuture(false);
        val source = lookup.get();
        if (source == null) return CompletableFuture.completedFuture(false);
        val result = new CompletableFuture<Boolean>();
        Runnable commit = () -> {
            try {
                boolean written;
                lifecycle.readLock().lock();
                try {
                    if (!owned && !pending.remove(result)) return;
                    written = !closed && !result.isDone() && lookup.get() == source && write.test(source);
                } finally {
                    lifecycle.readLock().unlock();
                }
                // Caller continuations may initiate shutdown. Never invoke them under the lock.
                result.complete(written);
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        };
        if (owned) {
            commit.run();
            return result;
        }
        pending.add(result);
        Runnable reject = () -> {
            if (pending.remove(result)) result.complete(false);
        };
        try {
            // Disable may have drained the queue between the initial check and registration.
            if (closed || !schedule.test(commit, reject)) reject.run();
        } catch (IllegalPluginAccessException | RejectedExecutionException rejected) {
            reject.run();
        } catch (Throwable failure) {
            if (pending.remove(result)) result.completeExceptionally(failure);
        }
        return result;
    }

    void close() {
        lifecycle.writeLock().lock();
        try {
            closed = true;
        } finally {
            lifecycle.writeLock().unlock();
        }
        for (val result : pending) {
            if (pending.remove(result)) result.complete(false);
        }
    }
}
