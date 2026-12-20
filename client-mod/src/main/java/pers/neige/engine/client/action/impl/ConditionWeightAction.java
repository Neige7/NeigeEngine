package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.script.CompiledScript;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public final class ConditionWeightAction extends Action {
    private final @NonNull List<Entry> entries = new ArrayList<>();
    private final boolean order;
    private final @NonNull Evaluator<Integer> amount;

    public ConditionWeightAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager);
        order = Boolean.parseBoolean(ActionConfig.string(config, "order", "false"));
        amount = EvaluatorFactory.create(manager.runtime(), Integer.class, config.get("amount"));
        for (Object raw : ActionConfig.list(config.get("actions"))) {
            val entry = ActionConfig.map(raw);
            if (entry == null) continue;
            entries.add(new Entry(manager.compileCondition(entry.get("condition")),
                manager.compile(entry.get("actions")),
                EvaluatorFactory.create(manager.runtime(), Double.class, entry.get("weight"))));
        }
    }

    @Override public @NonNull ActionType getType() { return ActionType.CONDITION_WEIGHT; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        val available = new ArrayList<WeightedAction>();
        double total = 0;
        for (Entry entry : entries) {
            if (!manager.condition(entry.condition, context)) continue;
            double weight = number(entry.weight.get(manager.evaluation(context)), 1);
            if (weight <= 0) continue;
            available.add(new WeightedAction(entry.action, weight, available.size())); total += weight;
        }
        return manager.executeWeighted(available, total, amount.getOrDefault(manager.evaluation(context), 1), order, context);
    }

    @Override public boolean canRunInOtherThread() {
        for (Entry entry : entries) if (entry.action().canRunInOtherThread()) return true;
        return false;
    }

    private static double number(@Nullable Double value, double fallback) { return value == null ? fallback : value; }

    record Entry(@Nullable CompiledScript condition, @NonNull Action action,
                 @NonNull Evaluator<Double> weight) { }
}
