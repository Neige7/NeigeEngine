package pers.neige.engine.client.evaluator.impl;

import java.util.Map;
import javax.script.CompiledScript;
import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public final class ConditionEvaluator<T> extends Evaluator<T> {
    private final @Nullable CompiledScript condition;
    private final @NonNull Evaluator<T> thenEvaluator;
    private final @NonNull Evaluator<T> elseEvaluator;

    public ConditionEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                              @NonNull Map<String, Object> config) {
        super(runtime, type);
        condition = EvaluatorSupport.compile(runtime, config.get("condition"));
        thenEvaluator = EvaluatorFactory.create(runtime, type, config.get("then"));
        elseEvaluator = EvaluatorFactory.create(runtime, type, config.get("else"));
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        return EvaluatorSupport.condition(condition, context)
            ? thenEvaluator.getOrDefault(context, fallback)
            : elseEvaluator.getOrDefault(context, fallback);
    }
}
