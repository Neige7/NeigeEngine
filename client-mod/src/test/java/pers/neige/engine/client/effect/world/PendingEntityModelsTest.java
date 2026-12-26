package pers.neige.engine.client.effect.world;

import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PendingEntityModelsTest {
    private final Object world = new Object();
    private final PendingEntityModels queue = new PendingEntityModels();
    private final UUID id = new UUID(2, 7);
    private final ArrayList<String> applied = new ArrayList<>();

    @Test void latestOnlyAndAttachOnce() {
        assertTrue(queue.waitFor(world, id, "old"));
        queue.tick(world, key -> false, (key, model) -> fail());
        assertTrue(queue.waitFor(world, id, "fresh"));
        queue.tick(world, key -> key.equals(id), (key, model) -> applied.add(model));
        queue.tick(world, key -> true, (key, model) -> fail());
        assertEquals(java.util.List.of("fresh"), applied);
        assertEquals(0, queue.size());
    }

    @Test void neverAcrossWorldOrRestore() {
        for (int i = 0; i < 3; i++) {
            assertTrue(queue.waitFor(world, id, "model"));
            if (i == 0) queue.cancel(id);
            if (i == 1) queue.clear();
            queue.tick(i == 2 ? new Object() : world, key -> true, (key, model) -> fail());
            assertEquals(0, queue.size());
        }
    }

    @Test void atDeadlineOrAfter() {
        for (int late = 0; late < 2; late++) {
            assertTrue(queue.waitFor(world, id, "model"));
            for (int i = 1; i < PendingEntityModels.LIFETIME + late; i++)
                queue.tick(world, k -> false, (key, model) -> fail());
            queue.tick(world, k -> true, (k, model) -> applied.add(model));
            assertEquals(1, applied.size());
            assertEquals(0, queue.size());
        }
    }

    @Test void boundedAndSafeWhenClearedByCallback() {
        for (int i = 0; i < PendingEntityModels.LIMIT; i++)
            assertTrue(queue.waitFor(world, new UUID(0, i), "model"));
        assertFalse(queue.waitFor(world, id, "too-many"));
        assertTrue(queue.waitFor(world, new UUID(0, 0), "replacement"));
        queue.tick(world, k -> true, (k, model) -> {
            applied.add(model);
            queue.clear();
        });
        assertEquals(1, applied.size());
        assertEquals(0, queue.size());
    }
}
