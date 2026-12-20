package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public final class WeightAction extends Action {
    private final @NonNull List<WeightedAction> actions = new ArrayList<>();
    private final @NonNull Evaluator<Integer> amount;
    private final boolean order;
    private double totalWeight;

    public WeightAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager);
        amount = EvaluatorFactory.create(manager.runtime(), Integer.class, config.get("amount"));
        order = Boolean.parseBoolean(ActionConfig.string(config, "order", "false"));
        int index = 0;
        for (Object raw : ActionConfig.list(config.get("actions"))) {
            val entry = ActionConfig.map(raw); if (entry == null) continue;
            val weight = ActionConfig.decimal(entry.get("weight"), 1); if (weight <= 0) continue;
            actions.add(new WeightedAction(manager.compile(entry.get("actions")), weight, index++));
            totalWeight += weight;
        }
    }

    @Override public @NonNull ActionType getType() { return ActionType.WEIGHT; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        return manager.executeWeighted(actions, totalWeight, amount.getOrDefault(manager.evaluation(context), 1), order, context);
    }

    @Override public boolean canRunInOtherThread() {
        for (WeightedAction action : actions) if (action.action().canRunInOtherThread()) return true;
        return false;
    }
}
