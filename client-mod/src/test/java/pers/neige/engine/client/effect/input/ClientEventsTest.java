package pers.neige.engine.client.effect.input;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ActionResult;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class ClientEventsTest {
    private final @NonNull ClientEvents events = new ClientEvents();
    private final @NonNull ActionManager manager = new ActionManager();
    private final @NonNull KeySession session = new KeySession("first");
    private final @NonNull List<String> values = new ArrayList<>();

    ClientEventsTest() {
        manager.registerSync("note", (context, content) -> {
            values.add(context.componentId() + ":" + context.value());
            return ActionResult.SUCCESS;
        });
        manager.registerSync("client-event", (context, content) ->
            events.control(content) ? ActionResult.SUCCESS : ActionResult.STOP);
    }

    private static @NonNull NbtCompound signal() {
        return new NbtCompound().putString("event", "signal").putString("source", "alert").putString("actions", "note: ok");
    }

    @Test
    void timingUsesTheFirstThrottleAndLastDebounceValue() {
        val data = new NbtCompound().putCompound("first", signal().putInt("throttle-ticks", 3))
            .putCompound("last", signal().putInt("debounce-ticks", 2))
            .putCompound("later", signal().putInt("delay-ticks", 1));
        events.load(data, manager, session);
        events.control("emit alert one");
        events.control("emit alert two");
        events.control("emit other never");
        assertEquals(List.of("first:one"), values);
        events.tick();
        assertEquals(List.of("first:one", "later:one"), values);
        events.tick();
        assertEquals(List.of("first:one", "later:one", "last:two"), values);
        events.tick();
        events.control("emit alert three");
        assertEquals("first:three", values.getLast());
    }

    @Test
    void subscriptionIsIdempotentAndSelfCancellationStopsTheChain() {
        val entry = signal().putBoolean("auto-subscribe", false)
            .put("actions", List.of("note: ok", "client-event: unsubscribe x", "note: never"));
        events.load(new NbtCompound().putCompound("x", entry), manager, session);
        events.control("emit alert none");
        assertTrue(events.control("subscribe x"));
        assertTrue(events.control("subscribe x"));
        events.control("emit alert once");
        events.control("emit alert ignored");
        assertEquals(List.of("x:once"), values);
        assertEquals(0, events.state().get("subscriptions").getAsInt());
        assertFalse(events.control("subscribe unknown"));
    }

    @Test
    void explicitCancellationStopsScopedDelayAndAllowsLaterEvents() {
        val data = new NbtCompound().putCompound("x", signal().put("actions", List.of("delay: 2", "note: after")));
        events.load(data, manager, session);
        events.control("emit alert cancelled");
        events.tick();
        assertEquals(1, events.state().get("running").getAsInt());
        events.control("cancel x");
        events.tick();
        assertTrue(values.isEmpty());
        events.control("emit alert again");
        events.tick();
        events.tick();
        assertEquals(List.of("x:again"), values);
    }

    @Test
    void cleanupRunsOncePerSubscriptionAndIgnoresNeverSubscribedEntries() {
        val data = new NbtCompound().putCompound("x", signal().putString("unload-actions", "note: cleanup")
            .put("actions", List.of("delay: 2", "note: stale")))
            .putCompound("never", signal().putBoolean("auto-subscribe", false).putString("unload-actions", "note: never"));
        events.load(data, manager, session);
        events.control("emit alert now");
        events.control("cancel x");
        assertTrue(values.isEmpty());
        events.control("emit alert again");
        events.control("unsubscribe x");
        events.control("unsubscribe x");
        events.control("unsubscribe never");
        events.tick();
        events.tick();
        assertEquals(List.of("x:unsubscribe"), values);
        events.control("subscribe x");
        events.control("subscribe x");
        events.load(data, manager, new KeySession("second"));
        events.clear("disconnect");
        events.clear("disconnect");
        assertEquals(List.of("x:unsubscribe", "x:reload", "x:disconnect"), values);
        val totals = events.state().getAsJsonObject("unloads");
        assertEquals(1, totals.get("unsubscribe").getAsInt());
        assertEquals(1, totals.get("reload").getAsInt());
        assertEquals(1, totals.get("disconnect").getAsInt());
    }

    @Test
    void scriptCompilationFailurePreventsSubscriptionAndCleanupForTheEntireListener() {
        val data = new NbtCompound()
            .putCompound("main", signal().putString("actions", "js: ("))
            .putCompound("nested", signal().put("actions", List.of("note: first", "js: (")))
            .putCompound("condition", signal().put("actions", Map.of("condition", "(", "actions", "note: pass")))
            .putCompound("repeat", signal().put("actions", Map.of("repeat", "js: (", "actions", "note: repeat")));
        for (val id : data.values().keySet()) data.getCompound(id).putString("unload-actions", "note: cleanup");
        data.putCompound("unload", signal().put("unload-actions", List.of("note: first", "js: (")));
        events.load(data, manager, session);
        val state = events.state();
        assertEquals(0, state.get("subscriptions").getAsInt());
        for (val id : data.values().keySet()) {
            assertEquals(1, state.getAsJsonObject("listeners").getAsJsonObject(id).get("failed").getAsInt(), id);
            assertFalse(events.control("subscribe " + id), id);
        }
        events.control("emit alert now");
        events.clear("reload");
        assertTrue(values.isEmpty());
        assertEquals(0, events.state().getAsJsonObject("unloads").size());
        // Normal GUI compilation on the same runtime still uses the original fallbacks.
        assertNotNull(manager.compile("js: ("));
        assertNull(manager.compileCondition("("));
    }

    @Test
    void executionFailureStillAllowsOneCleanupOfTheValidSubscription() {
        manager.registerSync("fail", (context, content) -> { throw new IllegalStateException(); });
        val entry = signal().put("actions", List.of("fail: now", "js: true")).putString("unload-actions", "note: cleanup");
        events.load(new NbtCompound().putCompound("x", entry), manager, session);
        events.control("emit alert now");
        val state = events.state().getAsJsonObject("listeners").getAsJsonObject("x");
        assertTrue(state.get("subscribed").getAsBoolean());
        assertEquals(1, state.get("started").getAsInt());
        assertEquals(1, state.get("failed").getAsInt());
        assertEquals("IllegalStateException", state.get("error").getAsString());
        events.control("unsubscribe x");
        events.clear("disconnect");
        assertEquals(List.of("x:unsubscribe"), values);
    }

    @Test
    void selfUnsubscribeCannotResubscribeFromItsCleanup() {
        val entry = signal().put("actions", List.of("client-event: unsubscribe x", "note: never"))
            .put("unload-actions", List.of("note: ok", "client-event: subscribe x"));
        events.load(new NbtCompound().putCompound("x", entry), manager, session);
        events.control("emit alert once");
        assertEquals(0, events.state().get("subscriptions").getAsInt());
        events.clear("reload");
        assertEquals(List.of("x:unsubscribe"), values);
    }

    @Test
    void cleanupCannotOutliveTheOldSessionOrBlockOtherListeners() {
        val response = new CompletableFuture<ActionResult>();
        manager.register("waiting", true, (context, content) -> response);
        manager.registerSync("fail", (context, content) -> { throw new IllegalArgumentException(); });
        val data = new NbtCompound().putCompound("bad", signal().putString("unload-actions", "fail: test"))
            .putCompound("late", signal().put("unload-actions", List.of("waiting: now", "note: never")))
            .putCompound("delay", signal().put("unload-actions", List.of("delay: 1", "note: never")))
            .putCompound("ok", signal().putString("unload-actions", "note: ok"));
        events.load(data, manager, session);
        events.load(new NbtCompound().putCompound("new", signal()), manager, new KeySession("second"));
        response.complete(ActionResult.SUCCESS);
        events.tick();
        events.control("emit alert now");
        assertEquals(List.of("ok:reload", "new:now"), values);
        assertEquals(3, events.state().getAsJsonObject("unloads").get("failed").getAsInt());
    }

    @Test
    void lateCompletionOfAnOldSessionDoesNotRunItsContinuation() {
        val response = new CompletableFuture<ActionResult>();
        manager.register("waiting", true, (context, content) -> response);
        val data = new NbtCompound().putCompound("x", signal().put("actions", List.of("waiting: test", "note: old")));
        events.load(data, manager, session);
        events.control("emit alert old");
        assertEquals(1, events.state().get("running").getAsInt());
        events.load(new NbtCompound().putCompound("x", signal()), manager, new KeySession("second"));
        response.complete(ActionResult.SUCCESS);
        events.control("emit alert new");
        assertEquals(List.of("x:new"), values);
    }

    @Test
    void aCancelledScriptCannotReuseTheCapturedClientApi() {
        val saved = new java.util.concurrent.atomic.AtomicReference<pers.neige.engine.client.action.ActionApi>();
        val response = new CompletableFuture<ActionResult>();
        manager.register("save", true, (context, content) -> {
            saved.set(context.copy().withValue("old").withSync(true).client());
            return response;
        });
        events.load(new NbtCompound().putCompound("x", signal().putString("actions", "save: test")), manager, session);
        events.control("emit alert first");
        events.control("unsubscribe x");
        assertThrows(java.util.concurrent.CancellationException.class, () -> saved.get().record("stale"));
        assertEquals("", session.getLastEvent());
        response.complete(ActionResult.SUCCESS);
    }

    @Test
    void asynchronousFailureIsLocalToTheFailingListener() {
        val response = new CompletableFuture<ActionResult>();
        manager.register("waiting", true, (context, content) -> response);
        events.load(new NbtCompound().putCompound("x", signal().putString("actions", "waiting: test"))
            .putCompound("normal", signal()), manager, session);
        events.control("emit alert first");
        response.completeExceptionally(new IllegalArgumentException());
        events.tick();
        val state = events.state();
        assertEquals(1, state.getAsJsonObject("listeners").getAsJsonObject("x").get("failed").getAsInt());
        assertEquals(0, state.get("running").getAsInt());
        assertEquals(List.of("normal:first"), values);
    }
}
