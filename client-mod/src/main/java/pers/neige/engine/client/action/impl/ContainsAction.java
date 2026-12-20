package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public final class ContainsAction extends Action {
    private final @NonNull String globalId;
    private final @NonNull Evaluator<String> key;
    private final @NonNull Action defaultAction;
    private final @NonNull Action containsAction;
    private final @NonNull Set<String> elements = new LinkedHashSet<>();

    public ContainsAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager);
        globalId = ActionConfig.string(config, "global-id", "key");
        key = EvaluatorFactory.create(manager.runtime(), String.class, config.get("key"));
        defaultAction = manager.compile(config.get("default-action"));
        containsAction = manager.compile(config.get("contains-action"));
        for (Object value : ActionConfig.list(config.get("elements"))) elements.add(String.valueOf(value));
    }

    @Override public @NonNull ActionType getType() { return ActionType.CONTAINS; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        val value = key.get(manager.evaluation(context));
        context.global().put(globalId, value);
        return (elements.contains(value) ? containsAction : defaultAction).evalAsyncSafe(context);
    }

    @Override public boolean canRunInOtherThread() {
        return containsAction.canRunInOtherThread() || defaultAction.canRunInOtherThread();
    }
}
