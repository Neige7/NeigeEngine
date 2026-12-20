package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.Map;
import javax.script.CompiledScript;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

@Getter
public final class WhileAction extends Action {
    private final @Nullable CompiledScript condition;
    private final @NonNull Action actions;
    private final @NonNull Action finallyAction;

    public WhileAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager);
        condition = manager.compileCondition(config.get("while"));
        actions = manager.compile(config.get("actions"));
        finallyAction = manager.compile(config.get("finally"));
    }

    @Override public @NonNull ActionType getType() { return ActionType.WHILE; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        return loop(context, 0);
    }

    private @NonNull java.util.concurrent.CompletableFuture<ActionResult> loop(@NonNull ActionContext context,
                                                                                int guard) {
        if (!manager.condition(condition, context) || guard >= 10000) return finallyAction.evalAsyncSafe(context);
        return actions.evalAsyncSafe(context).thenCompose(result ->
            result.isStop() ? finallyAction.evalAsyncSafe(context) : loop(context, guard + 1));
    }

    @Override public boolean canRunInOtherThread() {
        return actions.canRunInOtherThread() || finallyAction.canRunInOtherThread();
    }
}
