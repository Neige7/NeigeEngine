package pers.neige.engine.user;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GuiVariableBatchTest {
    private final @NonNull ArrayDeque<Runnable> tasks = new ArrayDeque<>();
    private final @NonNull List<Map<String, String>> sent = new ArrayList<>();
    private final @NonNull Map<String, String> values = new HashMap<>();
    private @NonNull GuiVariableBatch batch = new GuiVariableBatch(values, Map.of());

    private void open(@NonNull Map<String, String> initial) {
        values.putAll(initial);
        batch = new GuiVariableBatch(values, initial);
    }

    private void set(int tick, @NonNull String key, @NonNull String value) {
        batch.set(tick, key, value, tasks::add, () -> sent.add(Map.copyOf(values)));
    }

    @Test
    void repeatedEqualWritesNeedNoAutomaticUpdate() {
        open(Map.of("status", "ready"));
        for (int i = 0; i < 100; i++) set(1, "status", "ready");
        tasks.forEach(Runnable::run);
        assertTrue(sent.isEmpty(), "unchanged variable state was sent");
    }

    @Test
    void revertingAllKeysSkipsOnlyThatTick() {
        open(Map.of("left", "one", "right", "two"));
        set(1, "left", "temporary");
        assertEquals("temporary", values.get("left"));
        set(1, "right", "temporary");
        set(1, "left", "one");
        set(1, "right", "two");
        set(2, "left", "temporary");
        set(2, "right", "changed");
        set(2, "left", "one");
        tasks.forEach(Runnable::run);
        assertEquals(List.of(Map.of("left", "one", "right", "changed")), sent);
    }

    @Test
    void anExplicitFlushPublishesEvenEqualValuesAndSeparatesLaterWrites() {
        open(Map.of("status", "ready"));
        set(1, "status", "ready");
        batch.flush();
        set(1, "status", "pending");
        batch.flush();
        set(1, "status", "ready");
        tasks.forEach(Runnable::run);
        assertEquals(List.of(Map.of("status", "ready"), Map.of("status", "pending"), Map.of("status", "ready")), sent);
    }

    @Test
    void stateWithOtherRefreshEffectsDoesNotSkipUnchangedWrites() {
        values.put("status", "ready");
        batch = new GuiVariableBatch(values, null);
        set(1, "status", "ready");
        tasks.remove().run();
        set(2, "status", "temporary");
        set(2, "status", "ready");
        tasks.remove().run();
        assertEquals(List.of(Map.of("status", "ready"), Map.of("status", "ready")), sent);
    }

    @Test
    void failedSendPropagatesAndTheNextEqualWriteRetries() {
        val failure = new IllegalStateException("send failed");
        batch.set(1, "status", "ready", tasks::add, () -> { throw failure; });
        assertSame(failure, assertThrows(IllegalStateException.class, tasks.remove()::run));
        set(2, "status", "ready");
        tasks.remove().run();
        set(3, "status", "ready");
        tasks.remove().run();
        assertEquals(List.of(Map.of("status", "ready")), sent);
    }

    @Test
    void retryingAnOpenBetweenWritesRequiresPublishingTheFinalValue() {
        open(Map.of("status", "ready"));
        set(1, "status", "temporary");
        batch.invalidate();
        set(1, "status", "ready");
        tasks.remove().run();
        set(2, "status", "ready");
        tasks.remove().run();
        assertEquals(List.of(Map.of("status", "ready")), sent);
    }

    @Test
    void directChangesAndNewEmptyEntriesAreNotEqualToThePublishedState() {
        open(Map.of("status", "ready"));
        values.put("extra", "one");
        set(1, "status", "ready");
        tasks.remove().run();
        values.put("extra", "two");
        set(2, "status", "ready");
        tasks.remove().run();
        set(3, "new", "");
        tasks.remove().run();
        assertEquals(List.of(Map.of("status", "ready", "extra", "one"),
            Map.of("status", "ready", "extra", "two"),
            Map.of("status", "ready", "extra", "two", "new", "")), sent);
    }

    @Test
    void aHundredWritesPublishOnlyTheFinalStateWithImmediateReads() {
        for (int i = 1; i <= 100; i++) {
            set(1, "step", Integer.toString(i));
            assertEquals(Integer.toString(i), values.get("step"));
        }
        set(1, "note", "ready");
        assertEquals(1, tasks.size());
        assertTrue(sent.isEmpty());
        tasks.remove().run();
        assertEquals(List.of(Map.of("step", "100", "note", "ready")), sent);
    }

    @Test
    void writesInANewerTickCannotReplaceAnEarlierPendingValue() {
        set(7, "step", "first");
        set(8, "step", "second");
        assertEquals(List.of(Map.of("step", "first")), sent);
        tasks.remove().run();
        set(8, "step", "third");
        assertEquals(1, sent.size());
        tasks.remove().run();
        assertEquals(List.of(Map.of("step", "first"), Map.of("step", "third")), sent);
    }

    @Test
    void interactionFlushesBeforeTheReplyAndInvalidationDropsLateWork() {
        set(10, "step", "before");
        batch.flush();
        set(10, "step", "after");
        batch.flush();
        set(10, "step", "closed");
        batch.discard();
        val other = new GuiVariableBatch(new HashMap<>(), Map.of());
        other.set(10, "step", "new", tasks::add, () -> sent.add(Map.of("step", "new")));
        tasks.forEach(Runnable::run);
        assertEquals(List.of(Map.of("step", "before"), Map.of("step", "after"), Map.of("step", "new")), sent);
    }
}
