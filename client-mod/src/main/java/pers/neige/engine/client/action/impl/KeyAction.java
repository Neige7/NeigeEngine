package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public final class KeyAction extends Action {
    private final @NonNull String globalId;
    private final @NonNull Evaluator<String> key;
    private final @NonNull Action defaultAction;
    private final @NonNull Action matchAction;
    private final @NonNull Map<String, Action> actions = new LinkedHashMap<>();

    public KeyAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager);
        globalId = ActionConfig.string(config, "global-id", "key");
        key = EvaluatorFactory.create(manager.runtime(), String.class, config.get("key"));
        defaultAction = manager.compile(config.get("default-action"));
        matchAction = manager.compile(config.get("match-action"));
        val source = ActionConfig.map(config.get("actions"));
        if (source != null) for (val entry : source.entrySet()) {
            actions.put(entry.getKey(), manager.compile(entry.getValue()));
        }
    }

    @Override public @NonNull ActionType getType() { return ActionType.KEY; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        val value = key.get(manager.evaluation(context));
        context.global().put(globalId, value);
        Action target = value == null ? null : actions.get(value);
        if (target == null) return defaultAction.evalAsyncSafe(context);
        return matchAction.evalAsyncSafe(context).thenCompose(result -> result.isStop()
            ? java.util.concurrent.CompletableFuture.completedFuture(result)
            : target.evalAsyncSafe(context));
    }

    @Override public boolean canRunInOtherThread() {
        if (defaultAction.canRunInOtherThread() || matchAction.canRunInOtherThread()) return true;
        for (Action action : actions.values()) if (action.canRunInOtherThread()) return true;
        return false;
    }
}
