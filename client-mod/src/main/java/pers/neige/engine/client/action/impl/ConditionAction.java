package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import javax.script.CompiledScript;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

@Getter
public final class ConditionAction extends Action {
    private final @Nullable CompiledScript condition;
    private final @NonNull Action actions;
    private final @NonNull Action async;
    private final @NonNull Action sync;
    private final @NonNull Action deny;

    public ConditionAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager);
        condition = manager.compileCondition(config.get("condition"));
        actions = manager.compile(config.get("actions"));
        async = manager.compile(config.get("async"));
        sync = manager.compile(config.get("sync"));
        deny = manager.compile(config.get("deny"));
    }

    @Override public @NonNull ActionType getType() { return ActionType.CONDITION; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        if (!manager.condition(condition, context)) return deny.evalAsyncSafe(context);
        return async.evalAsyncSafe(context.withSync(false)).thenCompose(asyncResult -> {
            if (asyncResult.isStop()) return java.util.concurrent.CompletableFuture.completedFuture(asyncResult);
            return sync.evalAsyncSafe(context.withSync(true));
        }).thenCompose(syncResult -> syncResult.isStop()
            ? java.util.concurrent.CompletableFuture.completedFuture(syncResult)
            : actions.evalAsyncSafe(context));
    }

    @Override public boolean canRunInOtherThread() {
        return actions.canRunInOtherThread() || deny.canRunInOtherThread();
    }
}
