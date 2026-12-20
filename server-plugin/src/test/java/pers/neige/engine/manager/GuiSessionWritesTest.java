package pers.neige.engine.manager;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import lombok.NonNull;
import lombok.val;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GuiSessionWritesTest {
    private final @NonNull GuiSessionWrites writes = new GuiSessionWrites();
    private final @NonNull ArrayDeque<Runnable> tasks = new ArrayDeque<>();
    private final @NonNull ArrayDeque<Runnable> retired = new ArrayDeque<>();
    private final @NonNull AtomicInteger count = new AtomicInteger();

    private boolean schedule(@NonNull Runnable run, @NonNull Runnable reject) {
        tasks.add(run);
        retired.add(reject);
        return true;
    }

    private boolean write(@NonNull Object source) {
        count.incrementAndGet();
        return true;
    }

    @Test
    void ownerWritesImmediatelyAndMissingSourceNeverSchedules() {
        val current = new AtomicReference<>(new Object());
        assertTrue(writes.submit(current::get, true, this::schedule, this::write).getNow(false));
        current.set(null);
        assertFalse(writes.submit(current::get, false, this::schedule, this::write).getNow(true));
        assertTrue(tasks.isEmpty());
        assertEquals(1, count.get());
    }

    @Test
    void scheduledWorkRechecksIdentityAndReportsTheActualWrite() {
        record Screen(@NonNull String id) {}
        val current = new AtomicReference<>(new Screen("shop"));
        val stale = writes.submit(current::get, false, this::schedule, this::write);
        current.set(new Screen("shop"));
        val valid = writes.submit(current::get, false, this::schedule, this::write);
        val offline = writes.submit(current::get, false, this::schedule, source -> false);
        assertFalse(valid.isDone());
        assertEquals(0, count.get());
        tasks.forEach(Runnable::run);
        assertFalse(stale.getNow(true));
        assertTrue(valid.getNow(false));
        assertFalse(offline.getNow(true));
        assertEquals(1, count.get());
    }

    @Test
    void rejectionRetirementAndLateCallbacksCannotWrite() {
        assertFalse(writes.submit(() -> this, false, (run, reject) -> false, this::write).getNow(true));
        assertFalse(writes.submit(() -> this, false, (run, reject) -> {
            throw new RejectedExecutionException();
        }, this::write).getNow(true));
        assertFalse(writes.submit(() -> this, false, (run, reject) -> {
            throw new IllegalPluginAccessException();
        }, this::write).getNow(true));
        val result = writes.submit(() -> this, false, this::schedule, this::write);
        retired.remove().run();
        tasks.remove().run();
        assertFalse(result.getNow(true));
        assertEquals(0, count.get());
    }

    @Test
    void shutdownDuringRegistrationAndAfterSchedulingCompletesEveryWaiterOnce() {
        val queued = writes.submit(() -> this, false, this::schedule, this::write);
        val completions = new AtomicInteger();
        queued.thenRun(completions::incrementAndGet);
        val registering = writes.submit(() -> {
            writes.close();
            return this;
        }, false, this::schedule, this::write);
        assertFalse(registering.getNow(true));
        assertFalse(queued.getNow(true));
        assertFalse(writes.submit(() -> this, true, this::schedule, this::write).getNow(true));
        assertEquals(1, tasks.size());
        tasks.remove().run();
        retired.remove().run();
        writes.close();
        assertEquals(1, completions.get());
        assertEquals(0, count.get());
    }

    @Test
    void completionCanSynchronouslyDisableAndDrainOtherRegionTasks() {
        val first = writes.submit(() -> this, false, this::schedule, this::write);
        val other = writes.submit(() -> this, false, this::schedule, this::write);
        val shutdown = first.thenRun(writes::close);
        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> tasks.remove().run());
        assertTrue(first.getNow(false));
        assertTrue(shutdown.isDone());
        assertFalse(other.getNow(true));
        tasks.remove().run();
        assertEquals(1, count.get());
    }

    @Test
    void unexpectedWriteErrorsCompleteTheResultExceptionallyOnEitherThread() {
        for (val owned : new boolean[] {true, false}) {
            val error = new IllegalStateException("write failed");
            val result = writes.submit(() -> this, owned, this::schedule, source -> { throw error; });
            if (!owned) tasks.remove().run();
            assertSame(error, assertThrows(CompletionException.class, () -> result.getNow(false)).getCause());
        }
    }
}
