package pers.neige.engine.client.evaluator.impl;

import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.node.NodeResolver;

@Getter
public final class ParseEvaluator<T> extends Evaluator<T> {
    private final @Nullable String formula;
    private final @NonNull EvaluatorFactory.ValueConverter<T> converter;

    public ParseEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type, @Nullable String formula,
                          @NonNull EvaluatorFactory.ValueConverter<T> converter) {
        super(runtime, type);
        this.formula = formula;
        this.converter = converter;
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        if (formula == null) return fallback;
        @Nullable T result = converter.convert(NodeResolver.parse(formula, context));
        return result == null ? fallback : result;
    }
}
