package pers.neige.engine.client.evaluator.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorConfig;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public final class WeightEvaluator<T> extends Evaluator<T> {
    private final @NonNull List<WeightedValue<T>> evaluators = new ArrayList<>();
    private final double totalWeight;

    public WeightEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                           @NonNull Map<String, Object> config) {
        super(runtime, type);
        double total = 0;
        for (Object raw : EvaluatorConfig.list(config.get("evaluators"))) {
            val entry = EvaluatorConfig.map(raw);
            if (entry == null) continue;
            val weight = EvaluatorConfig.decimal(entry.get("weight"), 1);
            if (weight <= 0) continue;
            evaluators.add(new WeightedValue<>(EvaluatorFactory.create(runtime, type, entry.get("evaluator")), weight));
            total += weight;
        }
        totalWeight = total;
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        return EvaluatorSupport.choose(evaluators, totalWeight, context, fallback);
    }
}
