package pers.neige.engine.client.evaluator.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.script.CompiledScript;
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
public final class ConditionWeightEvaluator<T> extends Evaluator<T> {
    private final @NonNull List<Entry<T>> entries = new ArrayList<>();

    public ConditionWeightEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                                    @NonNull Map<String, Object> config) {
        super(runtime, type);
        for (Object raw : EvaluatorConfig.list(config.get("evaluators"))) {
            val entry = EvaluatorConfig.map(raw);
            if (entry == null) continue;
            entries.add(new Entry<>(EvaluatorSupport.compile(runtime, entry.get("condition")),
                EvaluatorFactory.create(runtime, type, entry.get("evaluator")),
                EvaluatorFactory.create(runtime, Double.class, entry.get("weight"))));
        }
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        val available = new ArrayList<WeightedValue<T>>();
        double total = 0;
        for (Entry<T> entry : entries) {
            if (!EvaluatorSupport.condition(entry.condition(), context)) continue;
            double weight = EvaluatorSupport.number(entry.weight().get(context), 1);
            if (weight <= 0) continue;
            available.add(new WeightedValue<>(entry.evaluator(), weight));
            total += weight;
        }
        return EvaluatorSupport.choose(available, total, context, fallback);
    }

    private record Entry<T>(@Nullable CompiledScript condition, @NonNull Evaluator<T> evaluator,
                            @NonNull Evaluator<Double> weight) {
    }
}
