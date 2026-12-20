package pers.neige.engine.client.evaluator.impl;

import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluationContext;

@Getter
public final class RawEvaluator<T> extends Evaluator<T> {
    private final @Nullable T value;

    public RawEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type, @Nullable T value) {
        super(runtime, type);
        this.value = value;
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        return value == null ? fallback : value;
    }
}
