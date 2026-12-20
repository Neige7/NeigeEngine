package pers.neige.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import javax.script.SimpleBindings;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ActionResult;
import pers.neige.engine.client.action.ActionType;
import pers.neige.engine.client.action.PostPromise;

class ClientActionModelTest {
    @Test
    void compilesPostAndTransformActions() {
        ActionManager manager = new ActionManager();
        Action post = manager.compile(Map.of(
            "type", "post",
            "channel", "test_channel",
            "input", Map.of("name", "test"),
            "handler", "client-record: post"));
        Action transform = manager.compile(Map.of(
            "type", "translate", "component", "button", "x", 2, "y", 3));

        assertEquals(ActionType.POST, post.getType());
        assertEquals(ActionType.TRANSFORM, transform.getType());
        assertTrue(!post.canRunInOtherThread());
        assertTrue(!transform.canRunInOtherThread());
    }

    @Test
    void actionResultsAlwaysUseCompletableFuture() {
        ActionManager manager = new ActionManager();
        CompletableFuture<ActionResult> source = CompletableFuture.completedFuture(true)
            .thenApply(ActionResult::from);
        assertInstanceOf(CompletableFuture.class, manager.actionResult(source));
        assertEquals(ActionResult.SUCCESS, manager.actionResult(source).join());
    }

    @Test
    void postCallbackDoesNotOverrideLaterKeyBindings() throws Exception {
        val runtime = new ActionManager().runtime();
        val keys = new SimpleBindings();
        keys.put("client", "keys");
        val readClient = runtime.compile("String(client)");
        assertEquals("keys", readClient.eval(keys));
        val duringCallback = runtime.withGlobal("client", "gui", () -> {
            assertThrows(IllegalStateException.class, () -> runtime.withGlobal("client", "nested", () -> {
                throw new IllegalStateException();
            }));
            return runtime.getEngine().get("client");
        });
        assertEquals("gui", duringCallback);
        assertEquals("keys", readClient.eval(keys));
    }

    @Test
    void postPromiseExposesThenAndFuture() throws Exception {
        CompletableFuture<Map<String, Object>> source = CompletableFuture.completedFuture(Map.of("result", "1"));
        PostPromise promise = new PostPromise(source, null);
        Function<Object, Object> callback = output -> ((Map<?, ?>) output).get("result");
        assertEquals("1", promise.then((Object) callback).join());
        assertEquals("1", promise.callback((Object) callback).join());
        assertEquals(source, promise.future());

        ActionManager manager = new ActionManager();
        SimpleBindings bindings = new SimpleBindings();
        bindings.put("promise", promise);
        Object scriptResult = manager.runtime().eval(
            "promise.callback(function(output) { return String(output.result); });", bindings);
        assertEquals("1", ((CompletableFuture<?>) scriptResult).join());
    }
}
