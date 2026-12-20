package pers.neige.engine.client.action.impl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionConfig;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ActionResult;
import pers.neige.engine.client.action.ActionType;

/** Client Action that calls a named server handler and then runs its response handler. */
@Getter
public final class PostAction extends Action {
    private final @NonNull String channel;
    private final @NonNull Map<String, Object> input;
    private final @NonNull Action handler;

    public PostAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager);
        channel = ActionConfig.string(config, "channel", "");
        val values = ActionConfig.map(config.get("input"));
        input = values == null ? Map.of() : values;
        handler = manager.compile(config.get("handler"));
    }

    @Override public @NonNull ActionType getType() { return ActionType.POST; }

    @Override protected @NonNull CompletableFuture<ActionResult> evalAction(@NonNull ActionContext context) {
        if (channel.isBlank()) return CompletableFuture.completedFuture(ActionResult.STOP);
        val values = new LinkedHashMap<String, Object>();
        input.forEach((key, value) -> values.put(key, resolve(value, context)));
        return NeigeEngineMod.post(context.screen(), manager.parseNode(channel, context), values).thenCompose(output -> {
            if (context.cancelled()) return CompletableFuture.completedFuture(ActionResult.STOP);
            context.global().put("output", output);
            return handler.evalAsyncSafe(context.withSync(true));
        });
    }

    /** Queuing a custom payload reads the live Minecraft connection and is client-thread work. */
    @Override public boolean canRunInOtherThread() { return false; }

    private @Nullable Object resolve(@Nullable Object value, @NonNull ActionContext context) {
        if (value instanceof Map<?, ?> map) {
            val result = new LinkedHashMap<String, Object>();
            map.forEach((key, nested) -> result.put(String.valueOf(key), resolve(nested, context)));
            return result;
        }
        if (value instanceof Iterable<?> iterable) {
            val result = new java.util.ArrayList<Object>();
            for (Object nested : iterable) result.add(resolve(nested, context));
            return result;
        }
        return value instanceof String string ? manager.parseNode(string, context) : value;
    }
}
