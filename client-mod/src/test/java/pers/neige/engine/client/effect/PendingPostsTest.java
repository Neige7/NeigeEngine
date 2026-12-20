package pers.neige.engine.client.effect;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.input.KeySession;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ActionResult;
import pers.neige.engine.client.action.PostPromise;
import pers.neige.engine.client.gui.PendingPosts;
import static org.junit.jupiter.api.Assertions.*;

class PendingPostsTest {
    @Test
    void closeCancelsOnlyItsOwnRequestsAndStopsBothCallbackKinds() {
        val pending = new PendingPosts(owner -> true);
        val old = new KeySession("same");
        val next = new KeySession("same");
        val first = pending.start("first", old);
        val second = pending.start("second", old);
        val other = pending.start("other", next);
        val manager = new ActionManager();
        manager.register("wait-post", true, (context, content) -> first.thenApply(value -> ActionResult.SUCCESS));
        val chain = manager.execute(manager.compile(List.of("wait-post: now", "client-record: stale")), old, "", "", "");
        val callback = new PostPromise(second).then((Function<Object, Object>) result -> {
            old.recordClientEvent("stale");
            return result;
        });
        assertFalse(chain.isDone());
        pending.cancel(old);
        assertTrue(first.isCancelled() && second.isCancelled());
        assertTrue(chain.isCompletedExceptionally() && callback.isCompletedExceptionally());
        assertEquals("", old.getLastEvent());
        assertNull(pending.take("first"));
        assertFalse(pending.contains("second"));
        assertEquals(1, pending.size());
        assertSame(other, pending.take("other"));
        assertTrue(other.complete(Map.of("result", "saved")));
        assertEquals(0, pending.size());
    }

    @Test
    void staleOwnerAndDisconnectDoNotWaitForTimeout() {
        val active = new AtomicBoolean(true);
        val owner = new KeySession("old");
        val pending = new PendingPosts(session -> active.get());
        val request = pending.start("late", owner);
        active.set(false);
        assertNull(pending.take("late"));
        assertTrue(request.isCancelled());
        assertTrue(pending.start("closed", owner).isCancelled());
        active.set(true);
        val screen = pending.start("screen", owner);
        val overlay = pending.start("overlay", new KeySession("other"));
        pending.cancel(null);
        assertTrue(screen.isCancelled() && overlay.isCancelled());
        assertEquals(0, pending.size());
    }
}
