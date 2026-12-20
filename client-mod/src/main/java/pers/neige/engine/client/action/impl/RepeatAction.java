package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public final class RepeatAction extends Action {
    private final @NonNull String globalId;
    private final @NonNull Evaluator<Integer> repeat;
    private final @NonNull Action actions;

    public RepeatAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager);
        globalId = ActionConfig.string(config, "global-id", "i");
        repeat = EvaluatorFactory.create(manager.runtime(), Integer.class, config.get("repeat"));
        actions = manager.compile(config.get("actions"));
    }

    @Override public @NonNull ActionType getType() { return ActionType.REPEAT; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        val count = Math.max(0, repeat.getOrDefault(manager.evaluation(context), 0));
        var result =
            java.util.concurrent.CompletableFuture.completedFuture(ActionResult.SUCCESS);
        for (int index = 0; index < count; index++) {
            val current = index;
            context.global().put(globalId, index);
            result = result.thenCompose(previous -> {
                if (previous.isStop()) return java.util.concurrent.CompletableFuture.completedFuture(previous);
                context.global().put(globalId, current);
                return actions.evalAsyncSafe(context);
            });
        }
        return result;
    }

    @Override public boolean canRunInOtherThread() { return actions.canRunInOtherThread(); }
}
